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

    @Test fun within10Percent_andFiveDays() {
        val m = find(58_320, "2026-12-11", "KT 통신요금")!!
        assertEquals("통신요금", m.schedule.name); assertEquals(State.EARLY, m.state); assertEquals("2026-12-12", m.date)
        assertTrue(m.strong) // 금액은 다르지만 이름이 맞음
        assertNull(find(63_000, "2026-12-12"))            // 10% 넘음
        assertNull(find(17_000, "2026-12-16", r = emptyList(), entries = emptyList())) // 6일 차이
        assertNotNull(find(17_000, "2026-12-15", r = emptyList(), entries = emptyList()))
        assertNull(find(17_000, "2026-12-10", kind = "income")) // 종류가 다름
    }

    // 0.46.0: 자동이체 · 직접 이체, 이름으로 찾기, 알아서 연결 (웹 recurmatch.test.ts 와 같은 장면)
    private val rent = ScheduleEntity(id = 3, uid = "s3", name = "월세", amount = 550_000, account = "생활비통장", freq = Freq.MONTHLY, anchor = 25,
        startDate = "2026-01-25", nextDate = "2026-12-25", mode = ScheduleMode.CONFIRM)
    private fun findR(amount: Long, date: String, party: String, kind: String = "transfer", list: List<ScheduleEntity> = listOf(rent)) =
        RecurMatch.find(kind, amount, party, date, list, emptyList(), emptyList(), LocalDate.of(2026, 12, 30))

    @Test fun transferOut_matchesExpenseSchedule() {
        val m = findR(550_000, "2026-12-25", "홍길동")!!
        assertEquals("월세", m.schedule.name); assertEquals(State.WAITING, m.state); assertTrue(m.strong); assertTrue(m.auto)
        assertNull(findR(550_000, "2026-12-25", "홍길동", kind = "card_bill"))
    }

    @Test fun namedMatch_allowsHalfToDouble() {
        val kt = findR(82_000, "2026-12-12", "KT통신요금", "expense", listOf(phone))!!
        assertEquals("통신요금", kt.schedule.name); assertTrue(kt.strong); assertFalse(kt.auto) // 0.49.0: 금액이 ±10% 넘게 달라 묻기만
        assertNull(findR(82_000, "2026-12-12", "편의점", "expense", listOf(phone)))
        assertNull(findR(120_000, "2026-12-12", "KT", "expense", listOf(phone)))
    }

    @Test fun autoOnlyWhenNamedOrExactWithinADay() {
        assertTrue(findR(550_000, "2026-12-26", "")!!.auto)
        assertFalse(findR(550_000, "2026-12-28", "")!!.auto)
        assertFalse(findR(540_000, "2026-12-25", "")!!.auto)
    }

    @Test fun namedScheduleFirst() {
        val other = ScheduleEntity(id = 4, uid = "s4", name = "관리비", amount = 550_000, freq = Freq.MONTHLY, anchor = 25, startDate = "2026-01-25", nextDate = "2026-12-25")
        assertEquals(3L, findR(550_000, "2026-12-25", "홍길동", list = listOf(other, rent.copy(counterparty = "홍길동", amount = 560_000)))!!.schedule.id)
    }

    @Test fun learnsPartyName_onlyWhenBlank() {
        assertEquals("홍길동", RecurMatch.learn(rent, " 홍길동 ")?.counterparty)
        assertNull(RecurMatch.learn(rent, "월세"))
        assertNull(RecurMatch.learn(phone, "케이티"))
        assertNull(RecurMatch.learn(rent, "김"))
    }

    @Test fun occurrenceCandidates_sevenDaysAnd30PercentOrName() {
        data class A(val id: String, val kind: String, val amount: Long, val party: String, val date: String)
        val list = RecurMatch.candidates(rent, "2026-12-25", listOf(
            A("a", "transfer", 550_000, "", "2026-12-24"), A("b", "expense", 380_000, "", "2026-12-25"),
            A("c", "transfer", 300_000, "월세", "2026-12-31"), A("d", "income", 550_000, "", "2026-12-25"),
            A("e", "transfer", 550_000, "", "2027-01-02"), A("f", "expense", 600_000, "", "2026-12-25"),
        ), { it.kind }, { it.amount }, { it.party }, { it.date })
        assertEquals(listOf("c", "a", "f"), list.map { it.item.id })
        assertEquals(listOf("이름이 맞아요 · 250,000원 차이 · 6일 늦게", "금액이 같아요 · 1일 먼저", "50,000원 차이 · 같은 날"), list.map { it.why })
    }

    @Test fun occurrenceForLinking() {
        val t = LocalDate.of(2026, 12, 30)
        assertEquals(State.WAITING, RecurMatch.occurrence(rent, "2026-12-25", emptyList(), emptyList(), t)!!.state)
        assertEquals(State.EARLY, RecurMatch.occurrence(rent, "2027-01-25", emptyList(), emptyList(), t)!!.state)
        // 0.48.0: 건너뛴 회차도 회차 창에서 직접 고르면 연결
        assertEquals(State.WAITING, RecurMatch.occurrence(rent, "2026-12-25", listOf(ScheduleRunEntity(3, "2026-12-25", -1)), emptyList(), t)!!.state)
        assertEquals(State.POSTED, RecurMatch.occurrence(netflix, "2026-12-10", runs, listOf(posted), today)!!.state)
        assertNull(RecurMatch.occurrence(netflix, "2026-12-10", runs, listOf(posted.copy(time = "12:03")), today))
    }

    @Test fun otherMembersSchedule_notMatchedWithMyAlert() {
        val members = setOf("A", "W")
        val wife = rent.copy(id = 7, name = "보험료", amount = 89_000, owner = "W")
        val mom = rent.copy(id = 8, name = "보험료", amount = 89_000, owner = "A")
        assertFalse(RecurMatch.forMe(wife, "A", members)); assertTrue(RecurMatch.forMe(mom, "A", members)); assertTrue(RecurMatch.forMe(rent, "A", members))
        assertTrue(RecurMatch.forMe(wife.copy(owner = "gone"), "A", members)) // 나간 사람 것은 공통
        assertTrue(RecurMatch.forMe(wife, "", members))
        val mine = listOf(wife, mom).filter { RecurMatch.forMe(it, "A", members) }
        assertEquals(8L, RecurMatch.find("expense", 89_000, "삼성화재", "2026-12-25", mine, emptyList(), emptyList(), LocalDate.of(2026, 12, 30))!!.schedule.id)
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

    // ---------- 0.48.0 이미 적은 내역 ↔ 정기지출 회차 (웹 recurmatch.test.ts 와 같은 장면) ----------
    private val water = ScheduleEntity(id = 7, uid = "wt", name = "정수기 구독료", amount = 48_900, freq = Freq.MONTHLY, anchor = 10,
        startDate = "2026-01-10", nextDate = "2027-01-10", mode = ScheduleMode.CONFIRM)
    private fun ent(id: Long, amount: Long, note: String = "", date: String = "2026-12-10", counterparty: String = "", kind: Int = Kind.EXPENSE, uid: String = "", createdBy: String = "") =
        EntryEntity(id = id, uid = uid, kind = kind, amount = amount, category = "", note = note, date = date, counterparty = counterparty, createdBy = createdBy)
    private val lg = ent(101, 48_900, "LG전자구독료")
    private fun links(entries: List<EntryEntity>, runs: List<ScheduleRunEntity> = emptyList(), members: Set<String> = emptySet(),
                      skip: Set<Long> = emptySet(), schedules: List<ScheduleEntity> = listOf(water)) =
        RecurMatch.entryLinks(schedules, runs, emptyList(), entries, LocalDate.of(2026, 12, 16), members, skip)

    @Test fun writtenEntry_exactAmountWithinADay_autoLinks() {
        assertEquals(listOf(Triple(7L, "2026-12-10", 101L)), links(listOf(lg)).map { Triple(it.schedule.id, it.date, it.entry.id) })
        assertNull(links(listOf(lg)).single().prev)
        val pending = ScheduleRunEntity(7, "2026-12-10", 0)
        assertEquals(pending, links(listOf(lg), listOf(pending)).single().prev)
        assertEquals(1, links(listOf(lg.copy(date = "2026-12-11"))).size)
        assertEquals(0, links(listOf(lg.copy(date = "2026-12-12"))).size)
        assertEquals(0, links(listOf(lg.copy(amount = 49_000))).size)
    }

    @Test fun writtenEntry_skippedDoneUndoneOrUsed_notLinked() {
        assertEquals(0, links(listOf(lg), listOf(ScheduleRunEntity(7, "2026-12-10", -1))).size)
        assertEquals(0, links(listOf(lg), listOf(ScheduleRunEntity(7, "2026-12-10", 999))).size)
        assertEquals(0, links(listOf(lg), skip = setOf(101L)).size)
        assertEquals(0, links(listOf(lg), listOf(ScheduleRunEntity(1, "2026-11-10", 101))).size)
        val free = RecurMatch.freeEntries(listOf(lg, ent(2, 1, uid = "sch_s1_20261210"), ent(3, 1, uid = "ins_i_1"), ent(4, 5, kind = Kind.TRANSFER), ent(5, 3)),
            emptyList(), listOf(kr.co.chagok.data.InstallmentPartEntity(1, 1, 5, "2026-12-01")))
        assertEquals(listOf(101L), free.map { it.id })
    }

    @Test fun writtenEntry_namedWithinFiveDays_namedFirst_oneEach() {
        val named = ent(102, 52_000, "정수기 렌탈", "2026-12-13", counterparty = "LG전자")
        assertEquals(0, links(listOf(named)).size)
        val learned = water.copy(counterparty = "LG전자")
        assertEquals(listOf(102L), links(listOf(named), schedules = listOf(learned)).map { it.entry.id })
        assertEquals(listOf(102L), links(listOf(lg.copy(note = "가전 구독"), named), schedules = listOf(learned)).map { it.entry.id })
        val twin = water.copy(id = 8, uid = "wt2", name = "공기청정기")
        assertEquals(1, links(listOf(lg), schedules = listOf(water, twin)).size)
    }

    @Test fun writtenEntry_otherMembersSchedule_onlyTheirEntries() {
        val wife = water.copy(owner = "W")
        assertEquals(0, links(listOf(lg.copy(createdBy = "A")), members = setOf("A", "W"), schedules = listOf(wife)).size)
        assertEquals(1, links(listOf(lg.copy(createdBy = "W")), members = setOf("A", "W"), schedules = listOf(wife)).size)
        assertEquals(1, links(listOf(lg.copy(createdBy = "A")), members = setOf("A"), schedules = listOf(wife)).size)
    }

    @Test fun occurrenceSheet_writtenCandidates() {
        val free = RecurMatch.freeEntries(listOf(lg, ent(103, 30_000, "마트"), ent(106, 47_000, "통닭"), ent(105, 50_000, "정수기 구독료 12월", "2026-12-15")), emptyList(), emptyList())
        assertEquals(listOf(105L to "이름이 맞아요 · 1,100원 차이 · 5일 늦게", 101L to "금액이 같아요 · 같은 날"),
            RecurMatch.entryCandidates(water, "2026-12-10", free).map { it.item.id to it.why })
    }

    // ---------- 0.49.0 흔한 말 빼기 · 이름만 맞으면 묻기만 · 이유 한 줄 (웹과 같은 장면) ----------
    @Test fun cleanName_dropsPaymentWordsCardsBanksAndNumbers() {
        assertEquals("SKT", RecurMatch.cleanName("SKT(자동납부)(0000089123)"))
        assertEquals("SKT", RecurMatch.cleanName("SKT(자동납부)(0000089"))
        assertEquals("한국전력", RecurMatch.cleanName("한국전력(자동납부)"))
        assertEquals("", RecurMatch.cleanName("우리카드 자동납부"))
        assertEquals("", RecurMatch.cleanName("KB국민카드 CMS출금"))
        assertEquals("LG전자구독료", RecurMatch.cleanName("LG전자구독료"))
        assertEquals("NETFLIX.COM", RecurMatch.cleanName("NETFLIX.COM"))
    }

    @Test fun genericLearnedName_isNotAName_andIsReplacedNextTime() {
        val elec = ScheduleEntity(id = 9, uid = "el", name = "전기세", amount = 65_160, counterparty = "자동납부", freq = Freq.MONTHLY, anchor = 15,
            startDate = "2026-01-15", nextDate = "2027-01-15")
        val t = LocalDate.of(2026, 12, 16)
        assertNull(RecurMatch.find("expense", 95_470, "SKT(자동납부)(0000089", "2026-12-14", listOf(elec), emptyList(), emptyList(), t))
        assertEquals("한국전력", RecurMatch.learn(elec, "한국전력(자동납부)")?.counterparty)
        assertNull(RecurMatch.learn(elec.copy(counterparty = "한국전력"), "한전"))
        val kepco = elec.copy(counterparty = "한국전력")
        val m = RecurMatch.find("expense", 95_470, "한국전력(자동납부)", "2026-12-14", listOf(kepco), emptyList(), emptyList(), t)!!
        assertEquals(9L, m.schedule.id); assertTrue(m.strong); assertFalse(m.auto)
        assertTrue(RecurMatch.find("expense", 66_000, "한국전력(자동납부)", "2026-12-14", listOf(kepco), emptyList(), emptyList(), t)!!.auto)
        assertEquals("이름이 맞아요(한국전력) · 30,310원 차이 · 1일 먼저", RecurMatch.why(m, 95_470, "한국전력(자동납부)", "2026-12-14"))
    }
}
