package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Insights
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.stats.StatsCalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** T13 · T14: 홈 예산 · 예정 지출, 통계 6개월 평균 비교 (명세 3.2 · 3.3 검산 예시) */
class InsightsTest {
    private val cal = { m: YearMonth -> m.atDay(1) to m.atEndOfMonth() }
    private fun ex(date: String, amount: Long, cat: String) = EntryEntity(kind = Kind.EXPENSE, amount = amount, category = cat, date = date)

    @Test fun homeBudgetMatchesSpecExample() {
        // 12월 8일, 예산 2,500,000 · 지출 1,284,500 · 남은 예정 38,500 + 245,000
        val b = Insights.budget(1_284_500, 2_500_000, 0, 38_500 + 245_000, false, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 8))
        assertEquals("51.4", "%.1f".format(b.usedPct))
        assertEquals(1_215_500L, b.left)
        assertEquals(932_000L, b.usable)
        assertEquals(24, b.daysLeft)
        assertEquals(38_833L, b.perDay)
    }

    @Test fun noBudgetIsNotZeroPercentAndOverBudgetStaysNegative() {
        val s = LocalDate.of(2026, 12, 1); val e = LocalDate.of(2026, 12, 31)
        val none = Insights.budget(100_000, 0, 0, 0, false, s, e, LocalDate.of(2026, 12, 8))
        assertNull(none.budget); assertNull(none.usedPct); assertNull(none.left); assertNull(none.perDay)
        // 분류 예산만 있으면 그 합계
        val cats = Insights.budget(100_000, 0, 400_000, 0, false, s, e, LocalDate.of(2026, 12, 8))
        assertEquals(400_000L, cats.budget); assertTrue(cats.fromCategories)
        // 넘으면 음수 그대로, 하루 예산 없음
        val over = Insights.budget(2_600_000, 2_500_000, 0, 50_000, true, s, e, LocalDate.of(2026, 12, 8))
        assertEquals(-100_000L, over.left); assertEquals(-150_000L, over.usable); assertNull(over.perDay); assertTrue(over.upcomingApprox)
        // 지난 달 · 다음 달은 하루 예산 없음
        assertNull(Insights.budget(0, 2_500_000, 0, 0, false, s, e, LocalDate.of(2027, 1, 3)).perDay)
    }

    @Test fun sixMonthAverageMatchesSpecTotals() {
        // 명세 3.3 검산: 지금 1,284,500 / 평균 1,125,000 → +159,500 (+14.2%)
        val past = mapOf("식비" to 350_000L, "고정지출" to 360_000L, "육아" to 180_000L, "교통/차량" to 130_000L, "기타" to 105_000L)
        val now = mapOf("식비" to 420_000L, "고정지출" to 360_000L, "육아" to 245_000L, "교통/차량" to 105_000L, "기타" to 154_500L)
        val e = ArrayList<EntryEntity>()
        for (k in 1..6) { val m = YearMonth.of(2026, 12).minusMonths(k.toLong()); past.forEach { (cat, v) -> e += ex(m.atDay(10).toString(), v, cat) } }
        now.forEach { (cat, v) -> e += ex("2026-12-05", v, cat) }
        val c = Insights.compare(e, YearMonth.of(2026, 12), cal, StatsCalc::rootOf, LocalDate.of(2026, 12, 8), sameDay = false)
        assertEquals(6, c.months)
        assertEquals(1_284_500L, c.now); assertEquals(1_125_000L, c.avg); assertEquals(159_500L, c.diff)
        assertEquals("+14.2%", Insights.pctLabel(c.pct, false))
        // 고정지출 · 육아는 따로 (서로 합치지 않음)
        val r = c.rows.associateBy { it.name }
        assertEquals(360_000L, r["고정지출"]!!.avg); assertEquals(180_000L, r["육아"]!!.avg)
        assertEquals("-19.2%", Insights.pctLabel(r["교통/차량"]!!.pct, false))
        assertEquals(listOf("식비", "육아", "기타"), Insights.increases(c).map { it.name }) // +70,000 · +65,000 · +49,500
    }

    @Test fun shortHistoryNewCategoryAndSameDay() {
        // 기록이 9월에 시작 → 6~8월은 분모에서 빠짐 (0원으로 치지 않음). 10월은 내역이 없어도 0원으로 셈
        val e = listOf(ex("2026-09-15", 300_000, "식비"), ex("2026-11-03", 90_000, "식비"), ex("2026-11-25", 210_000, "식비"),
            ex("2026-12-02", 50_000, "식비"), ex("2026-12-03", 20_000, "선물"))
        val c = Insights.compare(e, YearMonth.of(2026, 12), cal, StatsCalc::rootOf, LocalDate.of(2026, 12, 8), sameDay = false)
        assertEquals(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11)), c.used)
        assertEquals(3, c.months); assertEquals(200_000L, c.avg) // (300,000 + 0 + 300,000) / 3
        val gift = c.rows.single { it.name == "선물" }
        assertTrue(gift.isNew); assertNull(gift.pct); assertEquals("신규 지출", Insights.pctLabel(gift.pct, gift.isNew))
        // 월 중간: 1~8일끼리만 (11월은 3일 90,000만, 9월 · 10월은 0)
        val s = Insights.compare(e, YearMonth.of(2026, 12), cal, StatsCalc::rootOf, LocalDate.of(2026, 12, 8), sameDay = true)
        assertEquals(8, s.sameDays); assertEquals(30_000L, s.avg); assertEquals(70_000L, s.now)
        // 지난 기록이 전혀 없으면 분모 0 · NaN 없음
        val only = Insights.compare(listOf(ex("2026-12-02", 50_000, "식비")), YearMonth.of(2026, 12), cal, StatsCalc::rootOf, LocalDate.of(2026, 12, 8), false)
        assertEquals(0, only.months); assertEquals(0L, only.avg); assertNull(only.pct)
        assertTrue(only.rows.all { it.pct == null })
    }

    /** 0.50.0 통계 '누가 썼나요': 사람별 합계, 모르는 사람은 한 묶음, 수입 빼고, 많은 순 (웹 byMember 와 같음) */
    @Test fun byMember() {
        fun x(by: String, amount: Long, kind: Int = Kind.EXPENSE) = EntryEntity(kind = kind, amount = amount, category = "식비", date = "2026-12-02", createdBy = by)
        val rows = Insights.byMember(listOf(x("A", 10_000), x("B", 30_000), x("A", 5_000), x("", 2_000), x("Z", 1_000), x("A", 90_000, Kind.INCOME)), listOf("A", "B"))
        assertEquals(listOf("B" to 30_000L, "A" to 15_000L, "" to 3_000L), rows)
    }

    /** 0.50.0 홈 '지출 예정' 줄: 이번 달 일정 · 미리 적은 내역을 날짜 순, 남는 칸에 다음 달 (웹 upcomingRows 와 같음) */
    @Test fun upcomingRows() {
        fun pi(date: String, title: String) = kr.co.chagok.ui.recur.PlanItem(LocalDate.parse(date), title, "", 48_900, Kind.EXPENSE, true, kr.co.chagok.ui.recur.PlanStatus.LATER)
        val e = EntryEntity(id = 7, kind = Kind.EXPENSE, amount = 7_000, category = "식비", date = "2026-12-21", note = "유산균(2/2)")
        val r = kr.co.chagok.ui.home.upcomingRows(listOf(pi("2026-12-14", "정수기")), listOf(e), listOf(pi("2027-01-14", "정수기"), pi("2027-01-20", "보험")), 4)
        assertEquals(listOf("정수기", "E:7", "H", "보험·다음"), r.rows.map {
            when { it.next == kr.co.chagok.ui.home.SoonKind.HEAD -> "H"; it.entry != null -> "E:${it.entry!!.id}"; else -> it.item!!.title + if (it.next != null) "·다음" else "" }
        })
        assertEquals(0, r.more)
        val many = listOf("01", "03", "05", "07", "09").mapIndexed { i, d -> pi("2026-12-$d", "n$i") }
        val r2 = kr.co.chagok.ui.home.upcomingRows(many, emptyList(), listOf(pi("2027-01-02", "x")), 4)
        assertEquals(4, r2.rows.size); assertEquals(1, r2.more); assertTrue(r2.rows.none { it.next != null })
    }
}
