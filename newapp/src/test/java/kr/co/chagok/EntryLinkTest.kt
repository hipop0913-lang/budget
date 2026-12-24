package kr.co.chagok

import kr.co.chagok.collect.EntryMerge
import kr.co.chagok.collect.RecurMatch
import kr.co.chagok.collect.RecurMatch.Past
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.Kind
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleRunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 0.57.0 내역 합치기 · 내역 ↔ 정기지출 연결 · 지난 내역. 웹 test/link.test.ts 와 같은 장면 */
class EntryLinkTest {
    private val gas = ScheduleEntity(id = 1, uid = "g", name = "도시가스", amount = 48_000, freq = Freq.MONTHLY, anchor = 20, startDate = "2026-01-20",
        nextDate = "2027-01-20", counterparty = "서울도시가스")
    private val net = ScheduleEntity(id = 2, uid = "n", name = "넷플릭스", amount = 17_000, freq = Freq.MONTHLY, anchor = 10, startDate = "2026-01-10", nextDate = "2027-01-10")
    private fun ent(id: Long, amount: Long, date: String, kind: Int = Kind.EXPENSE, time: String = "", category: String = "식비", account: String = "미지정",
                    note: String = "", party: String = "", memo: String = "", fee: Long = 0, uid: String = "u$id") =
        EntryEntity(id = id, uid = uid, kind = kind, amount = amount, category = category, note = note, date = date, account = account, counterparty = party,
            memo = memo, fee = fee, time = time, createdAt = id)

    private val a = ent(1, 12_000, "2026-12-10", time = "12:30", category = "식비 › 외식", account = "삼성카드", note = "점심", memo = "나")
    private val b = ent(2, 8_500, "2026-12-10", time = "12:41", category = "식비 › 카페", account = "현대카드", party = "카페")
    private val c = ent(3, 3_000, "2026-12-09", account = "농협카드", memo = "디저트", fee = 100)

    @Test fun mergeSumsOntoEarliest() {
        val p = EntryMerge.plan(listOf(a, b, c), emptyList(), emptyList()) as EntryMerge.Plan
        assertEquals(listOf(3L, 23_500L, 100L), listOf(p.base.id, p.merged.amount, p.merged.fee))
        assertEquals(listOf("식비", "농협카드", "디저트 / 나", "점심"), listOf(p.merged.category, p.merged.account, p.merged.memo, p.merged.note))
        assertEquals(listOf(1L, 2L), p.rest.map { it.id })
    }

    @Test fun mergeRules() {
        assertTrue((EntryMerge.plan(listOf(a, ent(9, 1, "2026-12-10", kind = Kind.INCOME)), emptyList(), emptyList()) as String).contains("섞여"))
        assertTrue((EntryMerge.plan(listOf(a), emptyList(), emptyList()) as String).contains("두 건"))
        val runs = listOf(ScheduleRunEntity(1, "2026-12-20", 2))
        val p = EntryMerge.plan(listOf(a, b, c), runs, emptyList()) as EntryMerge.Plan
        assertEquals(listOf(1L, 15_000L), listOf(p.left.toLong(), p.merged.amount))
        assertTrue((EntryMerge.plan(listOf(a, b), runs, emptyList()) as String).contains("정기지출"))
        assertTrue((EntryMerge.plan(listOf(a, ent(8, 1, "2026-12-10", uid = "sch_g_20261220")), emptyList(), emptyList()) as String).contains("정기지출"))
    }

    private val e = ent(10, 48_000, "2026-12-19", party = "서울도시가스")

    @Test fun slotsRecommendNamed() {
        val l = RecurMatch.slotsFor(e, listOf(net, gas), emptyList(), emptyList())
        assertEquals(listOf("2026-12-20", "이름 같음", "true"), listOf(l[0].date, l[0].why, l[0].best.toString()))
        assertEquals(1L, l[0].schedule.id)
        assertTrue(l.any { it.schedule.id == 2L })
    }

    @Test fun slotsSkipDoneAndLinked() {
        val runs = listOf(ScheduleRunEntity(1, "2026-12-20", 99))
        assertEquals(emptyList<String>(), RecurMatch.slotsFor(e, listOf(gas), runs, emptyList()).map { it.date })
        val mine = listOf(ScheduleRunEntity(1, "2026-12-20", 10))
        assertEquals(0, RecurMatch.slotsFor(e, listOf(gas), mine, emptyList()).size)
        assertEquals("2026-12-20", RecurMatch.linkOf(10, listOf(gas), mine)?.second)
        // 건너뛴 회차도 고를 수 있음
        assertEquals("2026-12-20", RecurMatch.slotsFor(e, listOf(gas), listOf(ScheduleRunEntity(1, "2026-12-20", -1)), emptyList())[0].date)
    }

    @Test fun slotsNoBestOtherKindPaused() {
        assertTrue(RecurMatch.slotsFor(ent(11, 999, "2026-12-15"), listOf(gas), emptyList(), emptyList()).none { it.best })
        assertEquals(0, RecurMatch.slotsFor(ent(12, 48_000, "2026-12-19", kind = Kind.INCOME), listOf(gas), emptyList(), emptyList()).size)
        assertEquals(0, RecurMatch.slotsFor(e, listOf(gas.copy(enabled = false)), emptyList(), emptyList()).size)
    }

    @Test fun historyRows() {
        val entries = listOf(ent(20, 55_300, "2026-12-21"), ent(21, 40_700, "2026-10-20"))
        val runs = listOf(ScheduleRunEntity(1, "2026-12-20", 20), ScheduleRunEntity(1, "2026-11-20", -1), ScheduleRunEntity(1, "2026-10-20", 21), ScheduleRunEntity(1, "2026-09-20", 777))
        val h = RecurMatch.history(gas, runs, entries, LocalDate.of(2026, 12, 24))
        assertEquals(listOf("12:DONE", "11:SKIPPED", "10:DONE", "09:NONE", "08:NONE", "07:NONE"), h.map { "${it.date.substring(5, 7)}:${it.state}" })
        assertEquals(48_000L, RecurMatch.historyAverage(h))
        assertEquals("2026-11-20", RecurMatch.history(gas, emptyList(), emptyList(), LocalDate.of(2026, 12, 19))[0].date)
        assertEquals(listOf("2026-12-20", "2026-11-20"), RecurMatch.history(gas.copy(startDate = "2026-11-20"), emptyList(), emptyList(), LocalDate.of(2026, 12, 24)).map { it.date })
        assertEquals(Past.NONE, h[3].state)
    }
}
