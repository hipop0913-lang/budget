package kr.co.chagok.collect

import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.Kind
import java.time.LocalDate
import kotlin.math.abs

/** 알림 → 저장할 내역 추천 */
data class Suggestion(
    val entry: EntryEntity,
    /** "지난번 '스타벅스'와 같은 분류" 같은 이유 */
    val reason: String,
    /** 바로 저장해도 되는지 (금액·종류·분류가 확실) */
    val quick: Boolean,
    /** 확인이 필요한 이유 (취소·이체·카드대금·금액 없음) */
    val note: String,
)

object Suggest {
    fun of(item: InboxEntity, entries: List<EntryEntity>, categories: List<CategoryEntity>, assets: List<AssetEntity>, appAsset: String): Suggestion {
        val kind = when (item.kind) { "income" -> Kind.INCOME; "transfer", "card_bill" -> Kind.TRANSFER; else -> Kind.EXPENSE }
        val live = assets.filter { !it.archived }.map { it.name }.toSet()
        val party = item.party.trim()
        // 같은 거래처를 예전에 어떻게 적었는지 (entries 는 최근 순)
        val key = party.split(Regex("\\s+")).firstOrNull { it.length >= 2 } ?: party
        val past = if (party.isEmpty()) null else
            entries.firstOrNull { it.kind == kind && (it.counterparty == party || it.note == party) }
                ?: entries.firstOrNull { it.kind == kind && key.length >= 2 && (it.counterparty.contains(key) || it.note.contains(key)) }
        val catOk = { name: String -> categories.any { it.name == name && it.income == (kind == Kind.INCOME) && !it.archived } }
        var category = past?.category?.takeIf { kind != Kind.TRANSFER && catOk(it) } ?: ""
        val matched = past?.let { if (it.counterparty == party || it.note == party) party else it.counterparty.ifBlank { it.note } } ?: party
        var reason = if (category.isNotEmpty()) "지난번 \"$matched\" 기록과 같은 분류" else ""
        if (category.isEmpty() && kind == Kind.INCOME && (item.body + party).contains("급여") && catOk("급여")) { category = "급여"; reason = "\"급여\"라는 말로 짐작" }
        val account = appAsset.takeIf { it in live } ?: past?.account?.takeIf { it in live }
            ?: entries.firstOrNull { it.kind == kind }?.account?.takeIf { it in live } ?: "미지정"
        if (appAsset in live && reason.isEmpty()) reason = "알림 온 앱에 연결한 자산"
        val note = when (item.kind) {
            "cancel" -> "취소·환불 알림이에요. 원래 내역을 찾아 고치거나 수입으로 넣어주세요"
            "transfer" -> "본인 계좌끼리 옮긴 건지, 다른 사람에게 보낸 지출인지 확인해주세요"
            "card_bill" -> "카드대금은 카드로 쓴 내역과 겹칠 수 있어요. 이체로 넣는 걸 권해요"
            "unknown" -> if (item.amount == 0L) "금액을 찾지 못했어요. 고쳐서 저장해주세요" else "입금인지 지출인지 확인해주세요"
            else -> if (!item.dateFromText) "알림에 날짜가 없어 받은 날로 넣어요" else ""
        }
        val entry = EntryEntity(
            kind = kind, amount = item.amount, category = category, note = "", date = item.date, account = account,
            counterparty = if (kind == Kind.TRANSFER) "" else party, time = item.time,
            memo = "", createdAt = System.currentTimeMillis(),
        )
        val quick = item.amount > 0 && item.kind in setOf("expense", "income") && category.isNotEmpty()
        return Suggestion(entry, reason, quick, note)
    }

    /** 같은 날짜(±1일) · 같은 금액 · 같은 종류 내역 (중복 의심) */
    fun duplicate(entry: EntryEntity, entries: List<EntryEntity>): EntryEntity? {
        val d = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return null
        return entries.firstOrNull {
            it.kind == entry.kind && it.amount == entry.amount &&
                runCatching { abs(LocalDate.parse(it.date).toEpochDay() - d.toEpochDay()) <= 1 }.getOrDefault(false)
        }
    }
}
