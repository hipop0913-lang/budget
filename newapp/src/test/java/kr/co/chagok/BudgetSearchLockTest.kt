package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Periods
import kr.co.chagok.ui.budget.BudgetCalc
import kr.co.chagok.ui.lock.AppLock
import kr.co.chagok.ui.search.SearchCalc
import kr.co.chagok.ui.search.SearchPeriod
import kr.co.chagok.ui.search.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetSearchLockTest {
    private fun e(cat: String, amount: Long, date: String, note: String = "", kind: Int = Kind.EXPENSE, party: String = "", memo: String = "", account: String = "체크카드") =
        EntryEntity(kind = kind, amount = amount, category = cat, note = note, date = date, account = account, counterparty = party, memo = memo)

    @Test fun budgetSpentAndPerDay() {
        val list = listOf(e("식비 › 점심식대", 9_500, "2026-11-03"), e("식비", 20_000, "2026-11-04"), e("식비대", 1_000, "2026-11-04"), e("급여", 100, "2026-11-01", kind = Kind.INCOME))
        assertEquals(29_500, BudgetCalc.spent(list, "식비")) // 하위 분류 포함, 이름만 비슷한 분류는 빠짐
        val p = Periods(monthStart = 1)
        val nov = YearMonth.of(2026, 11)
        assertEquals(28, BudgetCalc.daysLeft(p, nov, LocalDate.of(2026, 11, 3))) // 3일~30일
        assertEquals(0, BudgetCalc.daysLeft(p, nov, LocalDate.of(2026, 12, 1)))
        assertEquals(30, BudgetCalc.daysLeft(p, nov, LocalDate.of(2026, 10, 20)))
        // 25일 시작이면 11월 = 11.25 ~ 12.24
        assertEquals(24, BudgetCalc.daysLeft(Periods(monthStart = 25), nov, LocalDate.of(2026, 12, 1)))
        assertEquals(29_800, BudgetCalc.perDay(715_500, 24))
        assertEquals(0, BudgetCalc.perDay(-5, 10))
    }

    @Test fun pastMonthsAverage() {
        val p = Periods(monthStart = 1)
        val all = listOf(e("식비", 400_000, "2026-11-10"), e("식비 › 점심식대", 33_000, "2026-11-11"), e("교통", 9_000, "2026-10-02"),
            e("식비", 300_000, "2026-09-05"), e("식비", 99_000, "2026-08-05").copy(id = 77), e("식비", 50_000, "2026-12-03"))
        val monthOf = { m: YearMonth -> all.filter { it.date >= p.start(m).toString() && it.date <= p.end(m).toString() } }
        // 12월 기준: 11월 433,000 · 10월 0(교통만) · 9월 300,000 · 8월은 정기지출이 만든 내역이라 0 · 7~6월은 내역이 없어 빠짐
        val h = BudgetCalc.history(monthOf, setOf(77L), "식비", YearMonth.of(2026, 12))
        assertEquals(listOf(YearMonth.of(2026, 11) to 433_000L, YearMonth.of(2026, 10) to 0L, YearMonth.of(2026, 9) to 300_000L, YearMonth.of(2026, 8) to 0L), h)
        assertEquals(183_000, BudgetCalc.average(h)) // 733,000 ÷ 4 = 183,250 → 천 원 단위
        assertEquals(8_500, BudgetCalc.average(listOf(YearMonth.of(2026, 1) to 8_450L)))
        assertEquals(0, BudgetCalc.average(emptyList()))
        // 전체 예산: 정기지출 내역 · 다른 분류까지 그 달 지출 전부
        assertEquals(listOf(YearMonth.of(2026, 11) to 433_000L, YearMonth.of(2026, 10) to 9_000L, YearMonth.of(2026, 9) to 300_000L, YearMonth.of(2026, 8) to 99_000L),
            BudgetCalc.historyAll(monthOf, YearMonth.of(2026, 12)))
    }

    @Test fun unbudgetedRoots() {
        val list = listOf(e("식비 › 점심식대", 9_500, "2026-11-03"), e("쇼핑", 52_000, "2026-11-04"), e("쇼핑 › 옷", 1_000, "2026-11-05"),
            e("문화/여가", 27_000, "2026-11-04"), e("급여", 100, "2026-11-01", kind = Kind.INCOME), e("", 5_000, "2026-11-02"))
        // 예산 정한 식비는 빠지고, 하위 분류는 큰 분류로 묶여 쓴 돈 많은 순
        assertEquals(listOf("쇼핑" to 53_000L, "문화/여가" to 27_000L), BudgetCalc.unbudgeted(list, setOf("식비")))
    }

    @Test fun searchMatchesFieldsAndFilters() {
        val list = listOf(
            e("간식,음료", 5_600, "2026-12-03", note = "스타벅스 강남점"),
            e("간식,음료", 4_800, "2026-12-01", party = "스타벅스 역삼점"),
            e("간식,음료", 12_300, "2026-11-28", note = "커피", memo = "회의 #회의"),
            e("급여", 3_000_000, "2026-11-25", note = "급여", kind = Kind.INCOME, account = "생활비통장"),
            e("교통", 45_000, "2026-08-02", note = "택시"),
        )
        val p = Periods()
        val today = LocalDate.of(2026, 12, 5)
        val r = SearchCalc.search(list, SearchQuery(text = "스타벅스"), p, today = today)
        assertEquals(2, r.hits.size)
        assertEquals("지출처", r.hits[1].field)
        assertEquals(-10_400, r.net)
        // 금액 범위 · 숫자 · 태그
        assertEquals(3, SearchCalc.search(list, SearchQuery(text = "4,000~13000"), p, today = today).hits.size)
        assertEquals(1, SearchCalc.search(list, SearchQuery(text = "45000"), p, today = today).hits.size)
        assertEquals(1, SearchCalc.search(list, SearchQuery(text = "#회의"), p, today = today).hits.size)
        // 여러 말은 모두 맞아야
        assertEquals(1, SearchCalc.search(list, SearchQuery(text = "스타벅스 강남"), p, today = today).hits.size)
        // 자산 표시 이름으로도
        assertEquals(1, SearchCalc.search(list, SearchQuery(text = "농협"), p, { if (it == "생활비통장") "(농협) 생활비통장" else it }, today).hits.size)
        // 칩: 지출만 + 이번 달 + 분류
        assertEquals(2, SearchCalc.search(list, SearchQuery(kind = Kind.EXPENSE, period = SearchPeriod.MONTH), p, today = today).hits.size)
        assertEquals(3, SearchCalc.search(list, SearchQuery(category = "간식,음료"), p, today = today).hits.size)
        assertEquals(4, SearchCalc.search(list, SearchQuery(period = SearchPeriod.MONTHS3), p, today = today).hits.size)
        // 월 평균 · 가장 많이 쓴 달 (8월~12월 = 5달)
        val all = SearchCalc.search(list, SearchQuery(kind = Kind.EXPENSE), p, today = today)
        assertEquals(5, all.months)
        assertEquals(YearMonth.of(2026, 8), all.topMonth)
        assertEquals(67_700 / 5, all.monthlyAverage)
        // 최근 찾은 것
        assertEquals(listOf("택시", "스타벅스"), SearchCalc.remember(listOf("스타벅스", "택시"), " 택시 "))
    }

    @Test fun lockRules() {
        assertTrue(AppLock.lockOnReturn(true, 0, 10))
        assertFalse(AppLock.lockOnReturn(true, 60, 59_000))
        assertTrue(AppLock.lockOnReturn(true, 60, 60_000))
        assertFalse(AppLock.lockOnReturn(true, -1, 99_999_999)) // 앱 끌 때만
        assertFalse(AppLock.lockOnReturn(false, 0, 99_999))
    }
}
