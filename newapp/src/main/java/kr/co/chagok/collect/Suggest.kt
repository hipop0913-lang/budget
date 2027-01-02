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
    /** 글에 적힌 카드 끝 4자리와 같은 자산 (웹 suggest.ts assetByLast4) */
    fun assetByLast4(body: String, assets: List<AssetEntity>): AssetEntity? = assets.firstOrNull {
        !it.archived && Regex("^\\d{4}$").matches(it.last4) && Regex("(?:[(\\[*]|카드\\s?)${it.last4}(?:[)\\]]|(?!\\d))").containsMatchIn(body)
    }

    private val issuers = listOf(
        Regex("KB\\s?국민|국민|\\[KB]|^KB\\s", RegexOption.MULTILINE) to "국민", Regex("신한") to "신한", Regex("삼성") to "삼성", Regex("현대") to "현대",
        Regex("롯데") to "롯데", Regex("우리") to "우리", Regex("하나") to "하나", Regex("비씨|BC카드|\\[BC]|^BC\\s", RegexOption.MULTILINE) to "BC",
        Regex("NH|농협") to "농협", Regex("카카오뱅크") to "카카오뱅크", Regex("토스") to "토스", Regex("씨티") to "씨티", Regex("IBK|기업") to "기업",
    )

    /**
     * 글의 카드사와 같은 카드(카드 알림이 아니면 같은 은행 자산)가 하나뿐이면 그 자산 (웹 assetByIssuer).
     * 지역화폐 '탐나는전'은 이름에 탐나는전이 든 자산. 여럿이면 공통 · 내 것으로 좁힘
     */
    fun assetByIssuer(body: String, assets: List<AssetEntity>, me: String = ""): AssetEntity? {
        if (body.contains("탐나는전")) return onlyOne(assets.filter { !it.archived && (it.name + it.bankName).contains("탐나는전") }, me)
        val names = issuers.filter { it.first.containsMatchIn(body) }.map { it.second }.toSet()
        if (names.size != 1) return null
        val n = names.first()
        val card = Regex("카드|체크|승인|일시불|할부").containsMatchIn(body)
        val live = assets.filter { !it.archived && it.name != "미지정" && (it.bankName == n || (it.bankName.isBlank() && it.name.contains(n))) }
        return onlyOne(live.filter { it.kind == (if (card) kr.co.chagok.data.AssetKind.CARD else kr.co.chagok.data.AssetKind.BANK) }, me)
    }

    private fun onlyOne(list: List<AssetEntity>, me: String): AssetEntity? {
        var pick = list
        fun narrow(f: (AssetEntity) -> Boolean) { if (pick.size > 1 && me.isNotEmpty()) pick.filter(f).takeIf { it.isNotEmpty() }?.let { pick = it } }
        narrow { it.owner.isEmpty() || it.owner == me }
        narrow { it.owner == me }
        return pick.singleOrNull()
    }

    fun of(item: InboxEntity, entries: List<EntryEntity>, categories: List<CategoryEntity>, assets: List<AssetEntity>, appAsset: String, me: String = ""): Suggestion {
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
        // 0.58.1: 앱에 연결한 자산 → 글의 카드 끝자리 · 카드사 · 탐나는전 → 같은 거래처의 지난 결제수단 → 미지정.
        // 예전엔 마지막으로 쓴 결제수단을 넣어서 탐나는전 결제에 엉뚱한 카드가 들어감
        val text = item.title + "\n" + item.body
        val byLast4 = assetByLast4(text, assets)
        val byText = byLast4 ?: assetByIssuer(text, assets, me)
        val account = appAsset.takeIf { it in live } ?: byText?.name ?: past?.account?.takeIf { it in live } ?: "미지정"
        if (appAsset in live && reason.isEmpty()) reason = "알림 온 앱에 연결한 자산"
        else if (byText != null && reason.isEmpty()) reason = if (byLast4 != null) "알림의 카드 끝자리 ${byLast4.last4}" else "알림의 카드사 (${byText.bankName.ifBlank { byText.name }})"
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
