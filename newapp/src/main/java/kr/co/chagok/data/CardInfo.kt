package kr.co.chagok.data

import java.time.LocalDate

/** 카드 뒷면에 보여 줄 관리용 정보 (카드번호 · 유효기간 · CVC 없음) */
data class CardInfo(val monthUse: Long, val monthCount: Int, val monthLabel: String, val payAccount: String) {
    companion object {
        /**
         * 이번 달(1일~오늘) 이 카드로 쓴 지출 합계.
         * 지출의 amount(실제로 낸 돈)만 더한다. 이체 수수료 · 수입은 넣지 않는다.
         * 카드 대금 출금(통장 → 카드 이체)은 이 카드의 사용액이 아니므로 빠진다.
         */
        fun of(card: AssetEntity, entries: List<EntryEntity>, assets: List<AssetEntity>, today: LocalDate = LocalDate.now()): CardInfo {
            val prefix = today.toString().take(7)
            val mine = entries.filter { it.kind == Kind.EXPENSE && it.account == card.name && it.date.startsWith(prefix) && it.date <= today.toString() }
            val pay = assets.firstOrNull { it.name == card.payAccount }?.display ?: card.payAccount
            return CardInfo(mine.sumOf { it.amount }, mine.size, "${today.monthValue}월 1일~오늘", pay)
        }
    }
}
