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
    private val ACTION = Pattern.compile("입금|출금|결제|승인|사용|취소|환불|송금|이체|금액|납부|CMS|펌뱅킹", Pattern.CASE_INSENSITIVE)
    /** 통장에서 밖으로 빠지는 자동 출금 (0.46.0): '출금'이라는 말이 없어도 지출 */
    private val AUTO_DEBIT = Regex("(?is)(자동\\s*이체|자동\\s*납부|자동\\s*출금|CMS|펌\\s*뱅킹|출금\\s*이체|정기\\s*출금|납부)")
    private val PARTY = Pattern.compile("(?:^|[\\s|])(?:이용\\s*가맹점(?:명)?|가맹점(?:명)?|지출처|사용처|이용처|매장|거래처|입금자(?:명)?|보낸\\s*분|송금인|의뢰인|받는\\s*분|수취인|출금처|적요)\\s*[:：]?\\s*([^\\n|]+)")
    private val FULL_DATE = Pattern.compile("(?<!\\d)(20\\d{2})[./-](\\d{1,2})[./-](\\d{1,2})(?!\\d)")
    private val SHORT_DATE = Pattern.compile("(?<![\\d./-])(\\d{1,2})(?:[./-]|월\\s*)(\\d{1,2})(?:일)?(?![\\d./-])")
    private val TIME = Pattern.compile("(?<![\\d:])(?:(오전|오후|AM|PM)\\s*)?([01]?\\d|2[0-3]):([0-5]\\d)(?::[0-5]\\d)?(?:\\s*(AM|PM)(?![A-Za-z]))?(?![\\d:])", Pattern.CASE_INSENSITIVE)
    private val IGNORE = Regex("(?is).*(인증번호|인증\\s*코드|일회용\\s*비밀번호|\\bOTP\\b|로그인|거절|미승인|승인\\s*거절|결제\\s*거절|잔액\\s*부족|결제\\s*실패|이체\\s*실패|승인\\s*불가|결제\\s*불가).*")
    private val VERB = Pattern.compile("입금(?!자|계좌|통장)|출금(?!처|계좌|통장)|결제|승인|사용|취소|환불|송금|이체")
    private val DEPOSIT = Pattern.compile("입금(?!자|계좌|통장)")
    private val WITHDRAW = Pattern.compile("출금(?!처|계좌|통장)")
    // 토스 · 카카오페이식 문장: "홍길동님이 50,000원을 보냈어요"(받음) · "홍길동님에게 50,000원을 보냈어요"(보냄)
    private val PERSON_IN = Pattern.compile("([^\\s,.:]{1,20}?)님이\\s*(?:\\d{1,3}(?:,\\d{3})+|\\d+)\\s*원을?\\s*(?:보냈|입금)")
    private val PERSON_OUT = Pattern.compile("([^\\s,.:]{1,20}?)님(?:에게|께)\\s*(?:\\d{1,3}(?:,\\d{3})+|\\d+)\\s*원을?\\s*보냈")
    // "원" 없이 쓴 금액: "입금 500,000" · "입금\n500,000"
    private val BARE = Pattern.compile("(?:입금|출금|승인|결제|이체|송금)\\s*[:：]?\\s*(\\d{1,3}(?:,\\d{3})+)(?![\\d,]|\\s*원)")
    // 은행 이름만 있는 줄 ("신한", "[KB]", "농협은행")
    private val BANK = Regex("^\\[?(?:KB|국민|신한|농협|NH|하나|우리|IBK|기업|SC|제일|씨티|카카오뱅크|케이뱅크|토스뱅크|토스|새마을|신협|우체국|수협|부산|경남|대구|광주|전북|제주|산업|KDB)(?:은행|뱅크)?\\]?$")
    private val ACCOUNT_HEAD = Regex("^(?:[0-9*●•-]{5,}\\s+)+")
    /** 금액 바로 뒤에 결제·승인·사용이 붙은 자리 (이름이 금액 앞에 오는 문자) */
    private val HEAD_MONEY = Regex("(?<![\\d,./-])(?:\\d{1,3}(?:,\\d{3})+|\\d+)\\s*원\\s*(?:결제|승인|사용)")
    /** 맨 앞 [탐나는전] · [Web발신] 같은 꼬리표 */
    private val TAGS = Regex("^(?:\\s*\\[[^\\]]{1,20}\\])+")
    // 카드 이름 줄 ("현대카드 ZERO", "신한체크") · 끝에 붙은 가린 이름 ("홍*동") · 상태 말 ("결제 완료")
    private val CARD_LINE = Regex("(?:카드|체크)(?:\\s|$|\\()")
    private val MASKED_TAIL = Regex("\\s+\\S*[*●•]\\S*$")
    /** 카드사 짧은 이름 + 상품명 + 승인 한 줄 ("현대 네이버 승인", 현대카드 카톡 알림). 가게 이름이 아님 */
    private val ISSUER_LINE = Regex("^(?:현대|신한|삼성|국민|KB|롯데|하나|우리|비씨|BC|NH|농협|씨티|IBK|기업)\\s+[^\\n]{1,20}?\\s*(?:승인|결제)$")
    private val STATUS = Regex("(완료|정상\\s*처리|되었습니다|됐어요)")
    private val LINES = Regex("\\n|\\|")
    private val NUMBERS_ONLY = Regex("^[\\d\\s:/.*(),-]+$")
    private val BAD_WORDS = Regex("(?s).*(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|거래일시|거래시간|고객|발신|수신|이용안내|내역|확인해|감사합니다|[*●•]).*")
    private val BAD_TAIL = Regex("(?s).*(입금|출금|승인|결제|취소|환불|송금|이체|잔액|누적|누계|한도|포인트|일시불|할부|계좌|[*●•]).*")

    /** 알림(제목 + 내용). 거래 알림이 아니면 null */
    fun parse(title: String?, body: String?, postedAt: Long, zone: ZoneId = ZoneId.systemDefault()): Result? = parse(title, body, postedAt, zone, true)

    /** 붙여넣은 문자 */
    fun parsePasted(text: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): Result? = parse("", text, now, zone, false)

    private fun parse(titleIn: String?, bodyIn: String?, postedAt: Long, zone: ZoneId, needAction: Boolean): Result? {
        val title = titleIn ?: ""
        val body = bodyIn ?: ""
        val all = "$title\n$body"
        if (IGNORE.matches(all)) return null
        val pin = PERSON_IN.matcher(all).let { if (it.find()) it.group(1) else null }
        val pout = if (pin != null) null else PERSON_OUT.matcher(all).let { if (it.find()) it.group(1) else null }
        if (needAction && !ACTION.matcher(all).find() && pin == null && pout == null) return null
        val text = (if (VERB.matcher(body.replace("입출금", "")).find()) body else all).replace("입출금", "")
        val dep = DEPOSIT.matcher(text).find()
        val wd = WITHDRAW.matcher(text).find()
        var kind = when {
            text.contains(Regex("(?s)(취소|환불)")) -> "cancel"
            text.contains(Regex("(?s)(카드\\s*(대금|값)|신용카드\\s*결제대금)")) -> "card_bill"
            AUTO_DEBIT.containsMatchIn(text) && !dep -> "expense"
            text.contains(Regex("(?s)(이체|송금)")) -> "transfer"
            dep && !wd -> "income"
            (wd && !dep) || (!dep && text.contains(Regex("(?s)(승인|결제|사용)"))) -> "expense"
            else -> "unknown"
        }
        if (pin != null) kind = "income" else if (pout != null) kind = "transfer"
        if (text.contains(Regex("(?s)(입금|출금|결제|이체|송금)\\s*(예정|예고)"))) kind = "unknown"
        val amount = amount(if (pin != null || pout != null) all else text)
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
        return Result(kind, amount, pin ?: pout ?: party(body, title), date.toString(), clock(all), fromText)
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
        if (best < 0) { val b = BARE.matcher(s); while (b.find()) found += b.group(1).replace(",", "").toLong() }
        return if (found.size == 1) found.first() else 0
    }

    private fun cleanParty(s: String): String {
        val t = s.split(Regex("\\s+(?:잔액|금액|거래일시|거래시간|누적|누계|계좌|카드번호|일시불|할부)\\s*[:：]?"), 2)[0].trim()
        var end = t.length
        for (p in listOf(MONEY, FULL_DATE, SHORT_DATE, TIME)) { val m = p.matcher(t); if (m.find()) end = minOf(end, m.start()) }
        val r = oneSpace(t.substring(0, end))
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
        for (raw in body.split(LINES)) {
            val line = raw.trim()
            if (line.isEmpty() || line == title) continue
            // "홍길동 → 내 입출금통장(1234)": 내 통장이 아닌 쪽
            val arrow = line.split(Regex("\\s*(?:→|->|▶)\\s*"))
            if (arrow.size == 2) {
                val other = arrow.filter { it.isNotEmpty() && !it.contains(Regex("(^내(\\s|$)|통장|계좌|\\(\\d{3,4}\\)|[*●•])")) }
                if (other.size == 1) { val c = cleanParty(other[0]); if (c.isNotEmpty() && !BANK.matches(c)) found += c }
                continue
            }
            val hasMoney = MONEY.matcher(line).find() || TIME.matcher(line).find()
            var r = MONEY.matcher(TIME.matcher(SHORT_DATE.matcher(FULL_DATE.matcher(line).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")).replaceAll(" ")
            if (hasMoney) {
                r = r.trim().replace(Regex("^(?:승인|결제|사용|출금|입금)\\s*[:：]?\\s*"), "")
                    .replace(Regex("\\s*(?:일시불|할부\\s*\\d+\\s*개월|\\d+\\s*개월\\s*할부)\\s*$"), "").trim()
            }
            if (!hasMoney && ISSUER_LINE.matches(r.trim())) continue
            r = r.trim().replace(Regex("\\s+(?:승인|결제|사용)$"), "") // "6,500원 이마트성수 사용" · "올리브영 승인"
            if (r.contains(Regex("\\(\\d{4}\\)")) || CARD_LINE.containsMatchIn(r)) continue // "KB국민체크(5678)" · "현대카드 ZERO" 같은 카드 이름 줄
            r = r.replace(MASKED_TAIL, "")
            r = r.trim().replaceFirst(Regex("^[0-9*●•-]{5,}\\s+"), "")
            if (r.isNotEmpty() && r.length <= 80 && !STATUS.containsMatchIn(r) && !BAD_WORDS.matches(r) &&
                !r.contains(Regex("(?:카드|은행)(?:알림)?$")) && !r.matches(Regex("^\\[.*\\]$")) && !NUMBERS_ONLY.matches(r) && !BANK.matches(r)
            ) {
                val c = cleanParty(r)
                if (c.length >= 2) found += c // 가림 뒤 남은 '총' 같은 한 글자 조각은 이름 아님
            }
        }
        if (found.size == 1) return found.first()
        // 한 줄 문자: "신한카드(1234)승인 12,000원(일시불)12/09 22:15 스타벅스" → 금액·시각 바로 뒤에 오는 이름
        val tails = LinkedHashSet<String>()
        for (raw in body.split(LINES)) for (p in listOf(MONEY, TIME)) {
            val mm = p.matcher(raw)
            while (mm.find()) {
                val t = cleanParty(raw.substring(mm.end()).replace(Regex("^\\s*\\((?:일시불|할부[^)]*|\\d+개월)\\)"), "").trim()
                    .replace(ACCOUNT_HEAD, "").replace(Regex("\\s+(?:승인|결제|사용)$"), "").replace(MASKED_TAIL, "").trim())
                if (t.isNotEmpty() && t.length <= 40 && !BAD_TAIL.matches(t) && !NUMBERS_ONLY.matches(t) && !BANK.matches(t) && t.length >= 2) tails += t
            }
        }
        if (tails.isNotEmpty()) return if (tails.size == 1) tails.first() else ""
        // 이름이 금액 앞에 오는 한 줄 문자: "[탐나는전] 카페오르덴 4,000원 결제 되었습니다."
        val heads = LinkedHashSet<String>()
        for (raw in body.split(LINES)) {
            val hm = HEAD_MONEY.find(raw) ?: continue
            val h = cleanParty(raw.substring(0, hm.range.first).replace(TAGS, "").replace(ACCOUNT_HEAD, "").replace(MASKED_TAIL, "").trim())
            if (h.isNotEmpty() && h.length <= 40 && !Regex("\\(\\d{4}\\)").containsMatchIn(h) && !CARD_LINE.containsMatchIn(h) &&
                !BAD_TAIL.matches(h) && !NUMBERS_ONLY.matches(h) && !BANK.matches(h)) heads += h
        }
        if (heads.isNotEmpty()) return if (heads.size == 1) heads.first() else ""
        // 한 줄 앱 알림: "자동납부 승인 홍*님 한국전력공사 12월-전기료 65,160원" → 승인 말과 금액 사이 (가린 이름 · 'N월-' 빼고)
        val mids = LinkedHashSet<String>()
        for (raw in body.split(LINES)) {
            val mm = MONEY.matcher(raw)
            if (!mm.find()) continue
            val pre = raw.substring(0, mm.start())
            val v = Regex("승인|결제|사용|납부").findAll(pre).lastOrNull() ?: continue
            val t = cleanParty(pre.substring(v.range.last + 1).replace(Regex("\\S*[*●•]\\S*"), " ").replace(Regex("(?<!\\d)\\d{1,2}월\\s*-?\\s*"), " ").replace(Regex("\\s+"), " ").trim())
            if (t.length in 2..40 && !BAD_TAIL.matches(t) && !NUMBERS_ONLY.matches(t) && !BANK.matches(t) && !CARD_LINE.containsMatchIn(t)) mids += t
        }
        return if (mids.size == 1) mids.first() else ""
    }

    /** 종류 이름 */
    fun label(kind: String): String = when (kind) {
        "income" -> "입금"; "expense" -> "출금·결제"; "cancel" -> "취소"; "transfer" -> "이체 확인"; "card_bill" -> "카드대금 확인"; else -> "확인 필요"
    }
}

/** 띄어쓰기 하나로: 두 칸 · 탭 · 전각 공백(U+3000) · 줄 안 바꿈 공백 · 폭 없는 공백 → 보통 공백 한 칸, 앞뒤 공백 없앰 (웹 model.ts oneSpace 와 같음) */
fun oneSpace(s: String): String = s.replace(Regex("[\\s\\u00A0\\u2000-\\u200B\\u202F\\u205F\\u3000\\uFEFF]+"), " ").trim()
