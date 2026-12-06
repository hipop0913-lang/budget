package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.stats.StatsCalc
import org.junit.Assert.assertEquals
import org.junit.Test

/** 포인트는 할인으로 봄: 지출 합계는 실제로 낸 돈, 포인트는 따로 기록만 */
class PointsTest {
    private val paid = EntryEntity(kind = Kind.EXPENSE, amount = 25_000, fee = 5_000, category = "식비", date = "2026-12-05")
    private val transfer = EntryEntity(kind = Kind.TRANSFER, amount = 100_000, fee = 500, category = "", account = "통장", toAccount = "카드", date = "2026-12-05")

    @Test fun expenseCountsOnlyWhatWasPaid() {
        assertEquals(25_000L, paid.expenseAmount)
        assertEquals(5_000L, paid.points)
    }

    @Test fun transferFeeIsNotPoints() {
        assertEquals(500L, transfer.expenseAmount)
        assertEquals(0L, transfer.points)
    }

    @Test fun monthPointsAndCategoryTotal() {
        val list = listOf(paid, transfer, paid.copy(fee = 0, amount = 3_000))
        assertEquals(5_000L, StatsCalc.points(list))
        assertEquals(listOf("식비" to 28_000L), StatsCalc.byRoot(list).filter { it.first == "식비" })
    }
}
