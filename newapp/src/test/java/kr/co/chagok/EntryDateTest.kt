package kr.co.chagok

import kr.co.chagok.data.EntryDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class EntryDateTest {
    private val today = LocalDate.parse("2026-12-05")

    @Test fun firstEntryOfTheDayIsToday() {
        assertEquals(today, EntryDate.default(today, null, "", ""))
    }

    @Test fun followsLastEnteredDateThatDay() {
        // 오늘 영수증을 정리하며 12월 2일 것을 넣었으면 다음 입력도 12월 2일
        assertEquals(LocalDate.parse("2026-12-02"), EntryDate.default(today, null, "2026-12-02", "2026-12-05"))
    }

    @Test fun yesterdaysChoiceDoesNotCarryOver() {
        assertEquals(today, EntryDate.default(today, null, "2026-12-02", "2026-12-04"))
    }

    @Test fun calendarDayWins() {
        assertEquals(LocalDate.parse("2026-11-20"), EntryDate.default(today, LocalDate.parse("2026-11-20"), "2026-12-02", "2026-12-05"))
        // 달력에서 오늘을 보고 있으면 마지막 입력 날짜를 따름
        assertEquals(LocalDate.parse("2026-12-02"), EntryDate.default(today, today, "2026-12-02", "2026-12-05"))
    }

    @Test fun brokenValueFallsBackToToday() {
        assertEquals(today, EntryDate.default(today, null, "abc", "2026-12-05"))
    }
}
