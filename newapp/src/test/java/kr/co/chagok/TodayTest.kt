package kr.co.chagok

import androidx.test.core.app.ApplicationProvider
import kr.co.chagok.ui.LedgerViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** 0.57.2 앱을 켜 둔 채 해가 바뀌어도 '오늘'이 새 날짜로 가는지 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TodayTest {
    private fun vm() = LedgerViewModel(ApplicationProvider.getApplicationContext())

    @Test fun todayButtonFollowsClock() {
        val vm = vm()
        var now = LocalDate.of(2026, 12, 31)
        vm.clock = { now }
        vm.goToday()
        assertEquals(YearMonth.of(2026, 12), vm.view.value.month)
        // 자정이 지나 1월 1일: 오늘 버튼은 새해 1월로
        now = LocalDate.of(2027, 1, 1)
        vm.goToday()
        assertEquals(YearMonth.of(2027, 1), vm.view.value.month)
        assertEquals(now, vm.view.value.selected)
    }

    @Test fun rollDayMovesOnlyWhenOnOldToday() {
        val vm = vm()
        var now = LocalDate.of(2026, 12, 31)
        vm.clock = { now }
        vm.goToday()
        now = LocalDate.of(2027, 1, 1)
        vm.rollDay()
        assertEquals(YearMonth.of(2027, 1), vm.view.value.month)
        assertEquals(now, vm.view.value.selected)

        // 다른 날을 보고 있으면 그대로 두고, 오늘로 옮기는 달 이동은 새 오늘 기준
        vm.moveMonth(-2)
        assertEquals(YearMonth.of(2026, 11), vm.view.value.month)
        now = LocalDate.of(2027, 1, 2)
        vm.rollDay()
        assertEquals(YearMonth.of(2026, 11), vm.view.value.month)
        vm.moveMonth(2)
        assertEquals(LocalDate.of(2027, 1, 2), vm.view.value.selected)
    }
}
