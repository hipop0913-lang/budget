package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.collect.RecurMatch
import kr.co.chagok.collect.RecurMatch.State
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.InboxStatus
import kr.co.chagok.data.Kind
import kr.co.chagok.data.RecurRunner
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.data.ScheduleRunEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 0.40.0 정기지출 ↔ 문자 합치기 (시안 ①). 웹 test/recurmatch.test.ts 와 같은 장면 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecurMatchTest {
    private val today = LocalDate.of(2026, 12, 10)
    private val netflix = ScheduleEntity(id = 1, uid = "s1", name = "넷플릭스", amount = 17_000, category = "문화/여가 › 구독", account = "현대카드",
        freq = Freq.MONTHLY, anchor = 10, startDate = "2026-01-10", nextDate = "2027-01-10")
    private val phone = ScheduleEntity(id = 2, uid = "s2", name = "통신요금", amount = 57_000, category = "고정지출 › 통신료", account = "생활비통장",
        counterparty = "KT", freq = Freq.MONTHLY, anchor = 12, startDate = "2026-01-12", nextDate = "2026-12-12", mode = ScheduleMode.CONFIRM)
    private val posted = EntryEntity(id = 50, uid = "sch_s1_20261210", kind = Kind.EXPENSE, amount = 17_000, category = "문화/여가 › 구독", note = "넷플릭스", date = "2026-12-10", account = "현대카드")
    private val runs = listOf(ScheduleRunEntity(1, "2026-12-10", 50))

    private fun find(amount: Long, date: String, party: String = "", kind: String = "expense", entries: List<EntryEntity> = listOf(posted), r: List<ScheduleRunEntity> = runs) =
        RecurMatch.find(kind, amount, party, date, listOf(netflix, phone), r, entries, today)

    @Test fun sameAmountSameDay_mergesIntoPosted() {
        val m = find(17_000, "2026-12-10", "NETFLIX.COM")!!
        assertEquals(State.POSTED, m.state); assertEquals(50L, m.entry?.id); assertTrue(m.strong)
        assertEquals("12월 10일 자동으로 적힌 17,000원", RecurMatch.describe(m, 17_000))
    }

    @Test fun within10Percent_andThreeDays() {
        val m = find(58_320, "2026-12-11", "KT 통신요금")!!
        assertEquals("통신요금", m.schedule.name); assertEquals(State.EARLY, m.state); assertEquals("2026-12-12", m.date)
        assertTrue(m.strong) // 금액은 다르지만 이름이 맞음
        assertNull(find(63_000, "2026-12-12"))            // 10% 넘음
        assertNull(find(17_000, "2026-12-14", r = emptyList(), entries = emptyList())) // 4일 차이
        assertNotNull(find(17_000, "2026-12-13", r = emptyList(), entries = emptyList()))
        assertNull(find(17_000, "2026-12-10", kind = "income")) // 종류가 다름
    }

    @Test fun similarAmountWithoutName_isWeak() {
        val m = find(16_500, "2026-12-10", "편의점")!!
        assertFalse(m.strong)
        assertEquals("17,000원 → 실제 금액 16,500원으로 고쳐요", RecurMatch.describe(m, 16_500))
    }

    @Test fun skippedOrAlreadyConfirmed_notMatched() {
        assertNull(find(17_000, "2026-12-10", r = listOf(ScheduleRunEntity(1, "2026-12-10", -1))))
        assertNull(find(17_000, "2026-12-10", entries = listOf(posted.copy(time = "12:03")))) // 이미 문자로 확인한 내역
    }

    @Test fun earlySms_beforeDueDate() {
        val m = find(17_000, "2027-01-08", r = emptyList(), entries = emptyList())!!
        assertEquals(State.EARLY, m.state); assertEquals("2027-01-10", m.date)
    }

    @Test fun mergedEntries() {
        val sms = EntryEntity(kind = Kind.EXPENSE, amount = 17_000, category = "식비", date = "2026-12-10", time = "12:03", account = "현대카드 M", counterparty = "NETFLIX")
        val (e, run) = RecurMatch.merged(find(17_000, "2026-12-10")!!, sms)
        assertNull(run); assertEquals(50L, e.id); assertEquals("12:03", e.time); assertEquals("현대카드 M", e.account); assertEquals("문화/여가 › 구독", e.category)
        val (e2, run2) = RecurMatch.merged(find(58_320, "2026-12-11", "KT")!!, sms.copy(amount = 58_320, date = "2026-12-11", time = "09:12", account = "미지정"))
        assertEquals(0L, e2.id); assertEquals("sch_s2_20261212", e2.uid); assertEquals("2026-12-11", e2.date); assertEquals(58_320L, e2.amount)
        assertEquals("생활비통장", e2.account); assertEquals("고정지출 › 통신료", e2.category); assertEquals(ScheduleRunEntity(2, "2026-12-12", 0), run2)
    }

    /** 합친 뒤 정기지출이 그날 다시 적지 않고, 알림은 한 번만 처리됨 */
    @Test fun mergeInDb_thenRunnerDoesNotPostAgain() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.dao()
            val sid = dao.saveSchedule(phone.copy(id = 0, nextDate = "2026-12-12"))
            val s = dao.allSchedules().first { it.id == sid }
            dao.offerInbox(InboxEntity(fingerprint = "f1", pkg = "kt", appName = "KT", title = "", body = "KT 58,320원", postedAt = 0, kind = "expense", amount = 58_320, party = "KT", date = "2026-12-11", time = "09:12"))
            val item = dao.allInbox().first()
            val m = RecurMatch.find("expense", 58_320, "KT", "2026-12-11", listOf(s), dao.allScheduleRuns(), dao.allEntries(), today)!!
            val (entry, run) = RecurMatch.merged(m, EntryEntity(kind = Kind.EXPENSE, amount = 58_320, category = "", date = "2026-12-11", time = "09:12"))
            val id = dao.mergeFromInbox(item.id, entry, run, 1L)
            assertTrue(id > 0)
            assertEquals(-1L, dao.mergeFromInbox(item.id, entry, run, 2L)) // 두 번 눌러도 한 번
            assertEquals(InboxStatus.SAVED, dao.inboxStatus(item.id))
            assertEquals(ScheduleRunEntity(sid, "2026-12-12", id), dao.allScheduleRuns().single())
            RecurRunner(dao).run(LocalDate.of(2026, 12, 13))
            assertEquals(1, dao.allEntries().count { it.uid.startsWith("sch_") })
            assertEquals(58_320L, dao.allEntries().single().amount)
        } finally { db.close() }
    }
}
