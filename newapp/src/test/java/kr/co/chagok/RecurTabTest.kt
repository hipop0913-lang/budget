package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.Kind
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.data.ScheduleRunEntity
import kr.co.chagok.ui.RecurData
import kr.co.chagok.ui.recur.PlanCalc
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** 정기·할부 탭 (0.58.2): 합계는 지출만 · 입력한 회차는 실제 금액 · 지난달 것 따로 · 줄 글 (웹 recur.test.ts 와 같은 값) */
class RecurTabTest {
    private fun sch(id: Long, name: String, amount: Long, anchor: Int, start: String, kind: Int = Kind.EXPENSE, mode: String = ScheduleMode.AUTO, account: String = "미지정", to: String = "") =
        ScheduleEntity(id = id, name = name, kind = kind, amount = amount, freq = Freq.MONTHLY, anchor = anchor, startDate = start, nextDate = start, mode = mode, account = account, toAccount = to)

    private val r = RecurData(
        listOf(
            sch(1, "수도요금", 30_000, 5, "2026-11-05", mode = ScheduleMode.CONFIRM, account = "생활비통장"),
            sch(2, "적금", 500_000, 1, "2026-11-01", kind = Kind.TRANSFER, account = "생활비통장", to = "저축"),
            sch(3, "관리비", 180_000, 31, "2026-11-30", mode = ScheduleMode.CONFIRM, account = "생활 신용카드"),
        ),
        listOf(ScheduleRunEntity(1, "2027-01-05", 11), ScheduleRunEntity(2, "2027-01-01", 12), ScheduleRunEntity(3, "2026-12-31", 0)),
    )
    private val entries = listOf(
        EntryEntity(id = 11, kind = Kind.EXPENSE, amount = 28_400, category = "", note = "", date = "2027-01-05", account = "생활비통장"),
        EntryEntity(id = 12, kind = Kind.TRANSFER, amount = 500_000, category = "", note = "", date = "2027-01-01", account = "생활비통장"),
    )
    private val p = PlanCalc.plan(r, LocalDate.parse("2027-01-01"), LocalDate.parse("2027-01-31"), LocalDate.parse("2027-01-06"), entries)

    @Test fun totalsExpenseOnly() {
        assertEquals(28_400L + 180_000L, p.total)
        assertEquals(28_400L, p.paid)
        assertEquals(500_000L, p.transfer)
        assertEquals(true, p.approx)
    }

    @Test fun doneShowsRealAmount() {
        val w = p.items.first { it.title == "수도요금" }
        assertEquals(28_400L, w.amount); assertEquals(false, w.approx)
    }

    @Test fun overdueSeparate() {
        assertEquals(listOf(LocalDate.parse("2026-12-31")), p.items.filter { it.overdue }.map { it.date })
    }

    @Test fun lines() {
        fun by(t: String, late: Boolean = false) = PlanCalc.line(p.items.first { it.title == t && it.overdue == late })
        assertEquals("완료" to "완료 · 생활비통장", by("수도요금"))
        assertEquals("완료 · 생활비통장 → 저축", by("적금").second)
        assertEquals("D-25" to "D-25 · 생활 신용카드", by("관리비"))
        assertEquals("확인 필요", by("관리비", true).first)
    }
}
