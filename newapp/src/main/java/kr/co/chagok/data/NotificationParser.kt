package kr.co.chagok.data

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.regex.Pattern

/**
 * 은행·카드 알림 글 → 금액 · 종류 · 거래처 · 날짜 · 시각.
 * 기존 차곡 가계부(FinancialNotificationParser)의 규칙을 그대로 옮김.
 * 고친 점: 기존 앱은 "오후 2:05"처럼 오전/오후가 붙으면 시각을 비워 버렸음 → 24시간제로 바꿔 넣음.
 */
object NotificationParser {
    data class Result(
        /** expense · income · transfer · cancel · card_bill · unknown */
        val kind: String,
        val amount: Long,
        val party: String,
        val date: String,
        val time: String,
        val dateFromText: Boolean,
    )

    private val MONEY = Pattern.compile("(?<![\\d,./-])(\\d{1,3}(?:,\\d{3})+|\\d+)\\s*(?:원|KRW)(?![A-Za-z])|₩\\s*(\\d{1,3}(?:,\\d{3})+|\\d+)(?![\\d,])", Pattern.CASE_INSENSITIVE)
    private val NEGATIVE_FIELD = Pattern.compile("(?:잔액|누적(?:금액|이용액)?|누계|한도|포인트|적립|혜택|결제예정(?:금액)?|청구예정(?:금액)?)\\s*[:：]?\\s*$")
    private val ACTION = Pattern.compile("입금|출금|결제|승인|사용|취소|환불|송금|이체|금액")
    private val PARTY = Pattern.compile("(?:^|[\\s|])(?:이용\\s*가맹점(?:명)?|가맹점(?:명)?|지출처|사용처|이용처|매장|거래처|입금자(?:명)?|보낸\\s*분|송금인|의뢰인|받는\\s*분|수취인|출금처|적요)\\s*[:：]?\\s*([^\\n|]+)")
    private val FULL_DATE = Pattern.compile("(?<!\\d)(20\\d{2})[./-](\\d{1,2})[./-](\\d{1,2})(?!\\d)")
    private val SHORT_DATE = Pattern.compile("(?<![\\d./-])(\\d{1,2})(?:[./-]|월\\s*)(\\d{1,2})(?:일)?(?![\\d./-])")
    private val TIME = Pattern.compile("(?<![\\d:])(?:(오전|오후|AM|PM)\\s*)?([01]?\\d|2[0-3]):([0-5]\\d)(?::[0-5]\\d)?(?:\\s*(AM|PM))?(?![\\d:])", Pattern.CASE_INSENSITIVE)
    private val IGNORE = Regex("(?is).*(인증번호|인증\\s*코드|일회용\\s*비밀번호|\\bOTP\\b|로그인|거절|미승인|승인\\s*거절|결제\\s*거절|잔액\\s*부족|결제\\s*실패|이체\\s*실패|승인\\s*불가|결제\\s*불가).*")
    private val VERB = Pattern.compile("입금(?!자|계좌|통장)|출금(?!처|계좌|통장)|결제|승인|사용|취소|환불|송금|이체")
    private val DEPOSIT = Pattern.compile("입금(?!자|계좌|통장)")
    private val WITHDRAW = Pattern.compile("출금(?!처|계좌|통장)")

    /** 알림(제목 + 내용). 거래 알림이 아니면 null */
    fun parse(title: String?, body: String?, postedAt: Long, zone: ZoneId = ZoneId.systemDefault()): Result? = parse(title, body, postedAt, zone, true)

    /** 붙여넣은 문자 */
    fun parsePasted(text: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): Result? = parse("", text, now, zone, false)

    private fun parse(titleIn: String?, bodyIn: String?, postedAt: Long, zone: ZoneId, needAction: Boolean): Result? {
        val title = titleIn ?: ""
        val body = bodyIn ?: ""
        val all = "$title\n$body"
        if (IGNORE.matches(all)) return null
        if (needAction && !ACTION.matcher(all).find()) return null
        val text = (if (VERB.matcher(body.replace("입출금", "")).find()) body else all).replace("입출금", "")
        val dep = DEPOSIT.matcher(text).find()
        val wd = WITHDRAW.matcher(text).find()
        var kind = when {
            text.contains(Regex("(?s)(취소|환불)")) -> "cancel"
            text.contains(Regex("(?s)(카드\\s*(대금|값)|신용카드\\s*결제대금)")) -> "card_bill"
            text.contains(Regex("(?s)(이체|송금)")) && !(text.contains("자동이체") && wd) -> "transfer"
            dep && !wd -> "income"
            (wd && !dep) || (!dep && text.contains(Regex("(?s)(승인|결제|사용)"))) -> "expense"
            else -> "unknown"
        }
        if (text.contains(Regex("(?s)(입금|출금|결제|이체|송금)\\s*(예정|예고)"))) kind = "unknown"
        val amount = amount(text)
        if (amount == 0L && kind != "cancel" && kind != "card_bill" && kind != "transfer") kind = "unknown"

        var date = Instant.ofEpochMilli(postedAt).atZone(zone).toLocalDate()
        var fromText = true
        try {
            val m = FULL_DATE.matcher(all)
            if (m.find()) date = LocalDate.of(m.group(1).toInt(), m.group(2).toInt(), m.group(3).toInt())
            else {
                val s = SHORT_DATE.matcher(all)
                if (s.find()) {
                    val d = LocalDate.of(date.year, s.group(1).toInt(), s.group(2).toInt())
                    // 1월에 받은 12월 거래는 작년
                    date = if (d.isAfter(date.plusDays(1)) && date.monthValue == 1 && d.monthValue == 12) d.minusYears(1) else d
                } else fromText = false
            }
        } catch (e: NumberFormatException) { fromText = false } catch (e: DateTimeException) { fromText = false }
        return Result(kind, amount, party(body, title), date.toString(), clock(all), fromText)
    }

    /** 원 단위 금액 하나. 잔액·누적·한도 같은 금액은 빼고, 입금/출금/승인 옆 금액을 우선. 애매하면 0 */
    fun amount(s: String): Long {
        val m = MONEY.matcher(s)
        val found = LinkedHashSet<Long>()
        var best = -1
        while (m.find()) {
            val lineStart = maxOf(s.lastIndexOf('\n', m.start()), s.lastIndexOf('|', m.start())) + 1
            val before = s.substring(maxOf(lineStart, m.start() - 32), m.start())
            if (NEGATIVE_FIELD.matcher(before).find() || before.matches(Regex("(?s).*(?:[억만천조]|[-−])\\s*$"))) continue
            val v = (m.group(1) ?: m.group(2)).replace(",", "").toLongOrNull() ?: continue
            if (v <= 0 || v > 999_999_999_999L) continue
            var score = if (ACTION.matcher(before).find()) 3 else 1
            if (s.substring(m.end(), minOf(s.length, m.end() + 10)).matches(Regex("(?s)^\\s*(입금|출금|승인|결제|취소).*$"))) score = maxOf(score, 3)
            if (score > best) { found.clear(); best = score }
            if (score == best) found += v
        }
        return if (found.size == 1) found.first() else 0
    }

    private fun cleanParty(s: String): String {
        val t = s.split(Regex("\\s+(?:잔액|금액|거래일시|거래시간|누적|누계|계좌|카드번호|일시불|할부)\\s*[:：]?"), 2)[0].trim()
        var end = t.length
        for (p in listOf(MONEY, FULL_DATE, SHORT_DATE, TIME)) { val m = p.matcher(t); if (m.find()) end = minOf(end, m.start()) }
        val r = t.substring(0, end).trim()
        return if (r.isEmpty() || r.contains('\n') || r.contains('\r') || r.matches(Regex("[:：\\s]+"))) "" else r.take(80)
    }

    /** "오후 2:05" → "14:05", "13:20" → "13:20" */
    fun clock(s: String): String {
        val m = TIME.matcher(s)
        if (!m.find()) return ""
        var h = m.group(2).toInt()
        val ampm = m.group(1) ?: m.group(4)
        if (ampm != null) {
            if (h !in 1..12) return ""
            val pm = ampm == "오후" || ampm.equals("PM", ignoreCase = true)
            h = h % 12 + if (pm) 12 else 0
        }
        return String.format(Locale.US, "%02d:%02d", h, m.group(3).toInt())
    }

    private fun party(body: String, title: String): String {
        val m = PARTY.matcher(body)
        while (m.find()) { val p = cleanParty(m.group(1)); if (p.isNotEmpty()) return p }
        val found = LinkedHashSet<String>()
        for (raw in body.split("\n")) {
            val line = raw.trim()
            if (line.isEmpty() || line == title) continue
            val hasMoney = MONEY.matcher(line).find() || TIME.matcher(line).find()
            var r = MONEY.matcher(TIME.matcher(SHORT_DATE.matcher(FULL_DATE.matcher(line).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")
            if (hasMoney) {
                r = r.trim().replace(Regex("^(?:승인|결제|사용|출금|입금)\\s*[:：]?\\s*"), "")
                    .replace(Regex("\\s*(?:일시불|할부\\s*\\d+\\s*개월|\\d+\\s*개월\\s*할부)\\s*$"), "").trim()
            }
            r = r.trim().replaceFirst(Regex("^[0-9*●•-]{5,}\\s+"), "")
            if (r.isNotEmpty() && r.length <= 80 &&
                !r.matches(Regex("(?s).*(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|거래일시|거래시간|고객|발신|수신|이용안내|내역|확인해|감사합니다|[*●•]).*")) &&
                !r.matches(Regex(".*(?:카드|은행)(?:알림)?$")) && !r.matches(Regex("\\[.*\\]")) && !r.matches(Regex("[\\d\\s:/.*()-]+"))
            ) {
                val c = cleanParty(r)
                if (c.isNotEmpty()) found += c
            }
        }
        return if (found.size == 1) found.first() else ""
    }

    /** 종류 이름 */
    fun label(kind: String): String = when (kind) {
        "income" -> "입금"; "expense" -> "출금·결제"; "cancel" -> "취소"; "transfer" -> "이체 확인"; "card_bill" -> "카드대금 확인"; else -> "확인 필요"
    }
}
