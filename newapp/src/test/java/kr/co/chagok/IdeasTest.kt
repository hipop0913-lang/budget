package kr.co.chagok

import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleRunEntity
import kr.co.chagok.ui.common.fallbackIcon
import kr.co.chagok.ui.home.budgetWarnings
import kr.co.chagok.ui.home.monthReview
import kr.co.chagok.ui.recur.pastAmounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** 0.51.0 개선 ②⑤⑥⑦: 기본 그림 · 분류 예산 경고 · 지난 달 결산 · 지난 회차 금액 */
class IdeasTest {
    private fun ex(d: String, amt: Long, cat: String, id: Long = 0) =
        EntryEntity(id = id, kind = Kind.EXPENSE, amount = amt, category = cat, note = "", date = d, account = "통장")

    @Test fun fallbackIcons() {
        assertEquals("📦", fallbackIcon("기타", false))
        assertEquals("❔", fallbackIcon("", false))
        assertEquals("❔", fallbackIcon("미분류", false))
        assertEquals("💸", fallbackIcon("부수입", true))
        assertEquals("🐶", fallbackIcon("반려동물", false))
        assertEquals("📦", fallbackIcon("모임", false))
    }

    @Test fun warnings() {
        val list = listOf(ex("2026-12-02", 324_000, "식비 › 외식"), ex("2026-12-03", 172_000, "생활비"), ex("2026-12-04", 50_000, "교통"))
        val w = budgetWarnings(listOf("식비" to 300_000L, "생활비" to 200_000L, "교통" to 100_000L, "육아" to 0L), list)
        assertEquals(listOf("식비", "생활비"), w.map { it.category }) // 교통 50% 는 빠짐, 초과가 먼저
        assertEquals(true, w[0].over)
        assertEquals(172_000L, w[1].spent)
    }

    @Test fun review() {
        val range = { m: YearMonth -> m.atDay(1) to m.atEndOfMonth() }
        val entries = listOf(
            ex("2026-11-03", 305_000, "식비 › 식료품"), ex("2026-11-12", 50_000, "문화/여가"),
            ex("2026-10-03", 228_000, "식비"), ex("2026-10-09", 115_000, "문화/여가"),
            ex("2026-09-03", 250_000, "식비"), ex("2026-12-01", 999_000, "식비"),
        )
        val r = monthReview(entries, listOf(BudgetEntity("2026-11", "", 600_000)), YearMonth.of(2026, 11), range)!!
        assertEquals(355_000L, r.spent)
        assertEquals(600_000L, r.budget)
        assertEquals("식비" to 77_000L, r.up)
        assertEquals("문화/여가" to -65_000L, r.down)
        assertEquals(listOf(250_000L, 343_000L, 355_000L), r.bars.map { it.second })
        assertNull(monthReview(entries, emptyList(), YearMonth.of(2026, 8), range)) // 기록 없는 달은 안 띄움
    }

    @Test fun past() {
        val s = ScheduleEntity(id = 7, name = "관리비", amount = 218_000, category = "주거/통신 › 관리비", account = "통장", freq = "monthly", anchor = 17, startDate = "2026-06-17", nextDate = "2026-12-17")
        val entries = listOf(ex("2026-08-17", 170_000, "", 1), ex("2026-09-17", 177_000, "", 2), ex("2026-10-17", 181_000, "", 3), ex("2026-11-17", 179_000, "", 4))
        val runs = listOf(
            ScheduleRunEntity(scheduleId = 7, date = "2026-08-17", entryId = 1), ScheduleRunEntity(scheduleId = 7, date = "2026-09-17", entryId = 2),
            ScheduleRunEntity(scheduleId = 7, date = "2026-10-17", entryId = 3), ScheduleRunEntity(scheduleId = 7, date = "2026-11-17", entryId = 4),
            ScheduleRunEntity(scheduleId = 8, date = "2026-11-20", entryId = 1), ScheduleRunEntity(scheduleId = 7, date = "2026-07-17", entryId = -1),
        )
        val p = pastAmounts(s, LocalDate.of(2026, 12, 17), runs, entries)
        assertEquals(listOf(177_000L, 181_000L, 179_000L), p.map { it.second })
        assertEquals(9, p.first().first.monthValue)
    }
}
