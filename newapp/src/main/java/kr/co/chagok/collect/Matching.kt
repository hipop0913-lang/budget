package kr.co.chagok.collect

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.Kind
import java.time.LocalDate
import kotlin.math.abs

/**
 * 알림 ↔ 내역 맞추기 (0.30.0, 명세 2.4).
 * - 금액 · 날짜만 같다고 같은 거래로 확정하지 않는다. 판단 근거를 함께 돌려주고, 저장 · 삭제는 사람이 고른다.
 * - 같은 거래가 카드사 · 은행 · 간편결제 앱에서 따로 와도(여러 채널) 확인 대기에서 묶어 보여 준다.
 * - 취소 · 환불은 원래 내역을 찾아 금액을 줄이거나(부분) 지운다(전액). 남은 금액보다 큰 취소, 같은 취소의 반복은 막는다.
 */
object Matching {
    private val APPROVAL = Regex("승인\\s*(?:번호|No\\.?)\\s*[:：]?\\s*(\\d{4,12})")

    /** 알림 글의 승인번호 (없으면 "") */
    fun approvalNo(text: String): String = APPROVAL.find(text)?.groupValues?.get(1) ?: ""

    /** 같은 거래로 보이는 기존 내역. strong = 금액 · 날짜 말고도 맞는 근거가 있음 */
    data class Dup(val entry: EntryEntity, val strong: Boolean, val why: String)

    private fun days(a: String, b: String): Long? = runCatching { abs(LocalDate.parse(a).toEpochDay() - LocalDate.parse(b).toEpochDay()) }.getOrNull()
    private fun minutes(t: String): Int? = runCatching { val (h, m) = t.split(":"); h.toInt() * 60 + m.toInt() }.getOrNull()
    private fun near(a: String, b: String, limit: Int): Boolean { val x = minutes(a) ?: return false; val y = minutes(b) ?: return false; return abs(x - y) <= limit }
    private fun sameParty(party: String, e: EntryEntity): Boolean {
        val p = party.replace(" ", ""); if (p.length < 2) return false
        return listOf(e.counterparty, e.note).map { it.replace(" ", "") }.any { it.isNotEmpty() && (it.contains(p) || p.contains(it)) }
    }

    /** 같은 종류 · 금액 · 날짜(±1일) 내역 중 가장 그럴듯한 것. 없으면 null */
    fun duplicate(entry: EntryEntity, entries: List<EntryEntity>): Dup? {
        val same = entries.filter { it.id != entry.id && it.kind == entry.kind && it.amount == entry.amount && (days(it.date, entry.date) ?: 9) <= 1 }
        if (same.isEmpty()) return null
        val scored = same.map { e ->
            val why = buildList {
                if (sameParty(entry.counterparty.ifBlank { entry.note }, e)) add("거래처")
                if (entry.time.isNotEmpty() && e.time.isNotEmpty() && near(entry.time, e.time, 10)) add("시각")
                if (entry.account != "미지정" && e.account == entry.account) add("결제수단")
            }
            e to why
        }.sortedByDescending { it.second.size }
        val (e, why) = scored.first()
        return Dup(e, why.isNotEmpty(), if (why.isEmpty()) "금액 · 날짜만 같아요" else "금액 · 날짜 · " + why.joinToString(" · ") + " 같아요")
    }

    /**
     * 확인 대기 알림끼리 같은 거래로 보이는 것: 알림 id → 먼저 온 알림.
     * 승인번호가 같으면 확실, 아니면 다른 앱에서 같은 금액 · 날짜 · 3분 안 시각일 때.
     */
    fun sameInInbox(items: List<InboxEntity>): Map<Long, InboxEntity> {
        val out = HashMap<Long, InboxEntity>()
        val sorted = items.filter { it.amount > 0 }.sortedBy { it.postedAt }
        for ((i, b) in sorted.withIndex()) {
            val nb = approvalNo(b.body)
            val a = sorted.take(i).firstOrNull { a ->
                a.amount == b.amount && a.kind == b.kind && run {
                    val na = approvalNo(a.body)
                    if (na.isNotEmpty() && nb.isNotEmpty()) na == nb
                    else a.pkg != b.pkg && a.date == b.date && abs(a.postedAt - b.postedAt) <= 3 * 60_000
                }
            }
            if (a != null) out[b.id] = a
        }
        return out
    }

    // ---------- 취소 · 환불 ----------

    /** 원래 내역 후보: 지출, 취소 금액 이상, 취소일 90일 전 ~ 취소일. 거래처 · 결제수단이 맞는 것 먼저 */
    fun cancelCandidates(item: InboxEntity, entries: List<EntryEntity>, account: String = ""): List<EntryEntity> {
        val d = runCatching { LocalDate.parse(item.date) }.getOrNull() ?: return emptyList()
        return entries.filter { e ->
            e.kind == Kind.EXPENSE && e.amount >= item.amount && item.amount > 0 &&
                runCatching { val x = LocalDate.parse(e.date); !x.isAfter(d) && !x.isBefore(d.minusDays(90)) }.getOrDefault(false)
        }.sortedWith(compareByDescending<EntryEntity> { sameParty(item.party, it) }.thenByDescending { account.isNotEmpty() && it.account == account }
            .thenByDescending { it.amount == item.amount }.thenByDescending { it.date })
            .take(20)
    }

    sealed class Cancel {
        /** 전액 취소: 원래 내역을 지움 */
        data class Remove(val original: EntryEntity) : Cancel()
        /** 부분 취소: 금액을 줄이고 메모에 표시 */
        data class Reduce(val updated: EntryEntity) : Cancel()
        /** 남은 금액보다 큰 취소 */
        data class TooMuch(val remaining: Long) : Cancel()
        /** 같은 날 같은 금액 취소가 이미 반영됨 (다른 앱 알림일 수 있음) */
        object Already : Cancel()
    }

    fun marker(amount: Long, date: String): String = "[취소 %,d원 %s]".format(amount, date.takeLast(5).replace("-", "/"))

    /** 취소를 원래 내역에 반영한 결과. force 면 Already 를 건너뜀 */
    fun applyCancel(original: EntryEntity, amount: Long, date: String, force: Boolean = false): Cancel {
        val mark = marker(amount, date)
        if (!force && original.remark.contains(mark)) return Cancel.Already
        if (amount > original.amount) return Cancel.TooMuch(original.amount)
        if (amount == original.amount) return Cancel.Remove(original)
        return Cancel.Reduce(original.copy(amount = original.amount - amount, remark = (original.remark + " " + mark).trim()))
    }

    // ---------- 원문 가리기 ----------

    private val LONG_DIGITS = Regex("(?<![\\d,])\\d[\\d*\\-]{6,}\\d(?![\\d,])")
    private val MASKED = Regex("\\d*[*●•]{2,}[\\d*●•\\-]*")

    /** 카드 · 계좌번호처럼 긴 숫자와 이미 가려진 번호를 가림 (금액 · 날짜 · 시각은 그대로) */
    fun mask(text: String): String = text.replace(MASKED) { "••••" }.replace(LONG_DIGITS) { m ->
        val v = m.value
        val digits = v.count { it.isDigit() }
        if (digits < 8 || v.matches(Regex("20\\d{2}-\\d{1,2}-\\d{1,2}"))) v else "••••"
    }
}
