package kr.co.chagok

import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Periods
import kr.co.chagok.remind.Reminder
import kr.co.chagok.widget.WidgetCalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WidgetReminderTest {
    private fun e(amount: Long, date: String, kind: Int = Kind.EXPENSE) = EntryEntity(kind = kind, amount = amount, category = "식비", date = date)

    @Test fun widgetNumbers() {
        val list = listOf(e(10_000, "2026-12-01"), e(4_300, "2026-12-03"), e(10_000, "2026-12-03"), e(3_000_000, "2026-12-03", Kind.INCOME), e(99_000, "2026-11-30"))
        val budgets = listOf(BudgetEntity("2026-12", "", 100_000), BudgetEntity("2026-12", "식비", 50_000))
        val s = WidgetCalc.snapshot(list, budgets, Periods(), LocalDate.of(2026, 12, 3))
        assertEquals(24_300, s.spent) // 11월 · 수입은 빠짐
        assertEquals(14_300, s.today)
        assertEquals(24, s.percent)
        assertEquals(2_600, s.perDay) // 남은 75,700 ÷ 29일(3~31일) = 2,610 → 백 원 내림
        assertEquals("예산 24% · 하루 2,600원", WidgetCalc.budgetLine(s))
        assertEquals("예산 없음 · 더보기에서 정하기", WidgetCalc.budgetLine(s.copy(budget = 0)))
        assertEquals("예산 5,000원 넘음", WidgetCalc.budgetLine(s.copy(spent = 105_000)))
        assertEquals("앱 잠금 중 · 눌러서 열기", WidgetCalc.budgetLine(s.copy(hidden = true)))
    }

    @Test fun reminderTimes() {
        val thu = LocalDateTime.of(2026, 12, 3, 20, 0) // 목요일 저녁 8시
        assertEquals(LocalDateTime.of(2026, 12, 3, 21, 0), Reminder.nextTime(thu, 21 * 60, 0b1111111))
        assertEquals(LocalDateTime.of(2026, 12, 4, 21, 0), Reminder.nextTime(thu.withHour(21), 21 * 60, 0b1111111)) // 딱 그 시각이면 다음 날
        assertEquals(LocalDateTime.of(2026, 12, 6, 9, 30), Reminder.nextTime(thu, 9 * 60 + 30, 0b0000001)) // 일요일만
        assertEquals(LocalDateTime.of(2026, 12, 4, 21, 0), Reminder.nextTime(thu.withHour(22), 21 * 60, 0b0111110)) // 평일: 목요일 밤 → 금요일
        assertEquals(LocalDateTime.of(2026, 12, 7, 21, 0), Reminder.nextTime(LocalDateTime.of(2026, 12, 4, 22, 0), 21 * 60, 0b0111110)) // 금요일 밤 → 월요일
        assertNull(Reminder.nextTime(thu, 600, 0))
        assertTrue(Reminder.dayOn(0b0000001, LocalDate.of(2026, 12, 6)))
        assertFalse(Reminder.dayOn(0b0000001, LocalDate.of(2026, 12, 7)))
        assertEquals("오후 9:00", Reminder.timeLabel(21 * 60))
        assertEquals("오전 12:05", Reminder.timeLabel(5))
        assertEquals("오후 12:30", Reminder.timeLabel(12 * 60 + 30))
        assertEquals("평일", Reminder.daysLabel(0b0111110))
        assertEquals("매일", Reminder.daysLabel(0b1111111))
        assertEquals("일 · 수", Reminder.daysLabel(0b0001001))
        assertEquals("오늘 기록 아직 없어요", Reminder.text(0, 0).title)
        assertEquals("확인할 거래 알림 2건 · 눌러서 입력", Reminder.text(0, 2).body)
        assertEquals("오늘 3건 남겼어요 · 더 있나요?", Reminder.text(3, 0).title)
    }
}
