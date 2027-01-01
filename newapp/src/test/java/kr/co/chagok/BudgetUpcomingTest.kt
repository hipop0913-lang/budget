package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.InstallmentPartEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleRunEntity
import kr.co.chagok.ui.RecurData
import kr.co.chagok.ui.budget.BudgetCalc
import kr.co.chagok.ui.budget.fixedSub
import kr.co.chagok.ui.recur.FixedState
import kr.co.chagok.ui.recur.PlanItem
import kr.co.chagok.ui.recur.PlanStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** 0.58.0 예산 화면: 예정 지출을 정기지출 · 할부 · 그 외 미리 적은 내역으로 나눔, 정기지출 줄 아래 글자 */
class BudgetUpcomingTest {
    private val today = LocalDate.of(2027, 1, 1)
    private val water = ScheduleEntity(id = 1, name = "정수기 구독료", amount = 48_900, startDate = "2026-01-10", nextDate = "2027-01-10")
    private val phone = ScheduleEntity(id = 2, name = "휴대폰 요금", amount = 120_500, startDate = "2026-01-11", nextDate = "2027-01-11")
    private val fridge = InstallmentEntity(id = 7, name = "냉장고", total = 1_000_000, months = 3, startDate = "2026-12-05")

    private fun item(d: Int, amt: Long, s: ScheduleEntity? = null, i: InstallmentEntity? = null, approx: Boolean = false) =
        PlanItem(today.withDayOfMonth(d), s?.name ?: i!!.name, "", amt, Kind.EXPENSE, approx, PlanStatus.LATER, schedule = s, installment = i)

    @Test fun splitsWaitingAndLater() {
        val r = RecurData(schedules = listOf(water, phone), installments = listOf(fridge),
            parts = listOf(InstallmentPartEntity(7, 2, 101, "2027-01-05")), runs = listOf(ScheduleRunEntity(2, "2027-01-11", 102)))
        val waiting = listOf(item(10, 48_900, water, approx = true))
        val later = listOf(
            EntryEntity(id = 101, kind = Kind.EXPENSE, amount = 333_333, category = "생활", note = "냉장고", date = "2027-01-05"), // 할부 회차로 묶임
            EntryEntity(id = 102, kind = Kind.EXPENSE, amount = 120_500, category = "통신", note = "휴대폰 요금", date = "2027-01-11"), // 정기지출 회차
            EntryEntity(id = 103, kind = Kind.EXPENSE, amount = 7_000, category = "건강", note = "유산균(2/2)", date = "2027-01-19"), // 예전 앱이 미리 적은 할부
            EntryEntity(id = 104, kind = Kind.EXPENSE, amount = 30_000, category = "경조사", note = "축의금", date = "2027-01-20"),
            EntryEntity(id = 105, kind = Kind.INCOME, amount = 100_000, category = "급여", note = "용돈", date = "2027-01-21"),
        )
        val u = BudgetCalc.upcoming(waiting, later, r)
        assertEquals(48_900 + 120_500L, u.fixed); assertEquals(2, u.fixedCount)
        assertEquals(333_333 + 7_000L, u.installment); assertEquals(2, u.installmentCount)
        assertEquals(30_000L, u.other); assertEquals(1, u.otherCount)
        assertEquals(48_900 + 120_500 + 333_333 + 7_000 + 30_000L, u.total)
        assertEquals(true, u.approx)
    }

    @Test fun waitingInstallmentCountsAsInstallment() {
        val u = BudgetCalc.upcoming(listOf(item(5, 333_334, i = fridge), item(11, 120_500, phone)), emptyList(), RecurData())
        assertEquals(333_334L, u.installment); assertEquals(120_500L, u.fixed); assertEquals(0L, u.other); assertEquals(false, u.approx)
    }

    @Test fun rowSubtitle() {
        assertEquals("D-9 · 생활 신용카드", fixedSub(FixedState.PLANNED, LocalDate.of(2027, 1, 10), "생활 신용카드", today))
        assertEquals("오늘", fixedSub(FixedState.PLANNED, today, "미지정", today))
        assertEquals("확인 필요 · 체크카드", fixedSub(FixedState.CONFIRM, LocalDate.of(2026, 12, 30), "체크카드", today))
        assertEquals("완료", fixedSub(FixedState.DONE, LocalDate.of(2026, 12, 30), "", today))
    }
}
