package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.RecurRunner
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.family.Family
import kr.co.chagok.family.FamilySync
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.family.Remote
import kr.co.chagok.family.ScheduleDocs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** 가족 가계부 2단계: 트리거 · 정기지출 문서 규격 · 두 폰 동기화 · 만들기/참여/나가기 (docs/family-sync.md) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilySyncTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dbs = mutableListOf<AppDatabase>()
    private fun phone(): AppDatabase = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).addCallback(SyncTriggers.callback)
        .allowMainThreadQueries().build().also { dbs += it }
    private val today = LocalDate.of(2026, 12, 4) // 금요일

    private fun sched(name: String, amount: Long, anchor: Int = 25, freq: String = Freq.MONTHLY, start: String = "2026-01-01", next: String = "2026-12-25") =
        ScheduleEntity(name = name, amount = amount, category = "고정지출 › 통신비", account = "생활비통장", freq = freq, anchor = anchor, startDate = start, nextDate = next)

    @After fun close() { dbs.forEach { it.close() } }

    @Test fun triggersFillUidAndQueue() = runBlocking {
        val db = phone(); val dao = db.dao()
        val id = dao.saveSchedule(sched("통신비", 55_000))
        val s = dao.allSchedules().single()
        assertTrue(s.uid.matches(Regex("[0-9a-f]{32}")))
        assertEquals(0, dao.outboxSize()) // 동기화 꺼져 있으면 모으지 않음
        FamilySync(db, FakeRemote()).activate(queueAll = false)
        dao.saveSchedule(s.copy(amount = 56_000, uid = "")) // 화면 코드가 uid 를 비워 넘겨도
        assertEquals(s.uid, dao.allSchedules().single().uid) // 원래 uid 유지
        assertEquals(listOf(s.uid), dao.pendingIds("schedules"))
        dao.deleteSchedule(dao.allSchedules().single())
        assertTrue(dao.outbox("schedules").single().deleted)
        // 다른 표도 uid 가 채워짐
        dao.saveEntry(EntryEntity(kind = Kind.EXPENSE, amount = 1, category = "식비", date = "2026-12-04"))
        assertTrue(dao.allEntries().single().uid.length == 32)
        assertEquals(1, id)
    }

    @Test fun scheduleDocMatchesCalContract() {
        val s = sched("통신비", 55_000, anchor = 4).copy(uid = "u1", mode = ScheduleMode.CONFIRM, kind = Kind.EXPENSE)
        val d = ScheduleDocs.toDoc(s, today)
        // cal. 규격: 이름 · 형식 그대로
        assertEquals("통신비", d["name"]); assertEquals(0L, d["kind"]); assertEquals(55_000L, d["amount"])
        assertEquals("고정지출 › 통신비", d["category"]); assertEquals("생활비통장", d["account"])
        assertEquals("monthly", d["freq"]); assertEquals(4L, d["anchor"]); assertEquals("confirm", d["mode"])
        assertEquals(true, d["enabled"]); assertEquals(false, d["deleted"])
        // nextDate = 오늘 포함 다음 날 (오늘이 4일이면 오늘)
        assertEquals("2026-12-04", d["nextDate"])
        assertEquals("2027-01-03", ScheduleDocs.toDoc(s.copy(anchor = 3), today)["nextDate"])
        assertEquals("2026-12-31", ScheduleDocs.toDoc(s.copy(anchor = 31), today)["nextDate"])
        assertEquals("2027-02-28", ScheduleDocs.toDoc(s.copy(anchor = 31, startDate = "2027-02-01"), today)["nextDate"]) // 시작 전이면 시작일부터, 없는 날은 말일
        assertEquals("2026-12-04", ScheduleDocs.toDoc(s.copy(freq = Freq.WEEKLY, anchor = 5), today)["nextDate"]) // 매주 금
        assertEquals("2026-12-07", ScheduleDocs.toDoc(s.copy(freq = Freq.WEEKLY, anchor = 1), today)["nextDate"]) // 매주 월
        assertEquals("2027-03-01", ScheduleDocs.toDoc(s.copy(freq = Freq.YEARLY, anchor = 301), today)["nextDate"])
        assertEquals("2026-12-04", ScheduleDocs.toDoc(s.copy(freq = Freq.DAILY), today)["nextDate"])
        // 숫자는 모두 Long (Firestore number), 문자열 날짜
        listOf("kind", "amount", "anchor").forEach { assertTrue(it, d[it] is Long) }
    }

    @Test fun twoPhonesStayInSync() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        server.households[h.id] = h.copy(members = h.members + kr.co.chagok.family.Member("B", "아빠", "member"))
        val a = phone(); val b = phone()
        val sa = FamilySync(a, server.as_("A"), now = { server.clock }); val sb = FamilySync(b, server.as_("B"), now = { server.clock })
        a.dao().saveSchedule(sched("통신비", 55_000)); a.dao().saveSchedule(sched("보험", 120_000, anchor = 10))
        b.dao().saveSchedule(sched("아빠 폰에만 있던 것", 1))
        sa.activate(queueAll = true)
        assertEquals(2, sa.sync(h.id, "A", today).pushed)
        assertEquals(0, a.dao().outboxSize())
        val tel = a.dao().allSchedules().first { it.name == "통신비" }
        assertEquals("A", server.doc(h.id, "schedules", tel.uid)!!["updatedBy"])

        // 아빠 폰: 들어가면 자기 정기지출은 비우고 가족 것을 받음, 받은 것은 되올리지 않음
        sb.replaceWithFamily()
        sb.sync(h.id, "B", today)
        assertEquals(setOf("통신비", "보험"), b.dao().allSchedules().map { it.name }.toSet())
        assertEquals(tel.uid, b.dao().allSchedules().first { it.name == "통신비" }.uid)
        assertEquals(0, b.dao().outboxSize())
        assertEquals("2026-12-25", b.dao().allSchedules().first { it.name == "통신비" }.nextDate)

        // 아빠가 금액을 바꾸면 엄마 폰에도
        val bt = b.dao().allSchedules().first { it.name == "통신비" }
        b.dao().saveSchedule(bt.copy(amount = 60_000))
        sb.sync(h.id, "B", today); sa.sync(h.id, "A", today)
        assertEquals(60_000L, a.dao().scheduleByUid(tel.uid)!!.amount)
        assertEquals("2026-12-25", a.dao().scheduleByUid(tel.uid)!!.nextDate) // 반복이 그대로면 이 폰의 다음 날 유지

        // 엄마가 지우면: 서버는 deleted: true(다른 칸은 남김), 아빠 폰에서도 사라짐
        a.dao().deleteSchedule(a.dao().scheduleByUid(tel.uid)!!)
        sa.sync(h.id, "A", today)
        val gone = server.doc(h.id, "schedules", tel.uid)!!
        assertEquals(true, gone["deleted"]); assertEquals("통신비", gone["name"])
        sb.sync(h.id, "B", today)
        assertNull(b.dao().scheduleByUid(tel.uid))
        assertEquals(listOf("보험"), b.dao().allSchedules().map { it.name })
    }

    @Test fun unsentLocalEditWins() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        server.households[h.id] = h.copy(members = h.members + kr.co.chagok.family.Member("B", "아빠", "member"))
        val a = phone(); val b = phone()
        val sa = FamilySync(a, server.as_("A")); val sb = FamilySync(b, server.as_("B"))
        a.dao().saveSchedule(sched("통신비", 55_000)); sa.activate(true); sa.sync(h.id, "A", today)
        sb.replaceWithFamily(); sb.sync(h.id, "B", today)
        val uid = a.dao().allSchedules().single().uid
        // 엄마는 오프라인에서 고침(아직 안 올라감), 아빠는 고쳐서 올림
        a.dao().saveSchedule(a.dao().scheduleByUid(uid)!!.copy(amount = 1))
        b.dao().saveSchedule(b.dao().scheduleByUid(uid)!!.copy(amount = 2)); sb.sync(h.id, "B", today)
        sa.pull(h.id, "A", today)
        assertEquals(1L, a.dao().scheduleByUid(uid)!!.amount) // 안 올라간 내 것은 덮지 않음
        sa.sync(h.id, "A", today) // 올리면 엄마 것이 마지막
        assertEquals(1L, server.doc(h.id, "schedules", uid)!!["amount"])
        sb.sync(h.id, "B", today)
        assertEquals(1L, b.dao().scheduleByUid(uid)!!.amount)
    }

    @Test fun dailyRefreshMovesCalNextDate() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        val a = phone(); val sa = FamilySync(a, server.as_("A"))
        a.dao().saveSchedule(sched("월세", 500_000, anchor = 4, next = "2027-01-04"))
        sa.activate(true); sa.refreshDaily(today); sa.sync(h.id, "A", today)
        val uid = a.dao().allSchedules().single().uid
        assertEquals("2026-12-04", server.doc(h.id, "schedules", uid)!!["nextDate"]) // 오늘 빠져나가는 날 → cal. 브리핑에 "오늘"
        sa.refreshDaily(today); assertEquals(0, a.dao().outboxSize()) // 같은 날은 다시 안 올림
        val tomorrow = today.plusDays(1)
        sa.refreshDaily(tomorrow); sa.sync(h.id, "A", tomorrow)
        assertEquals("2027-01-04", server.doc(h.id, "schedules", uid)!!["nextDate"])
    }

    @Test fun recurEntriesHaveFixedIds() = runBlocking {
        val db = phone(); val dao = db.dao()
        dao.saveSchedule(sched("통신비", 55_000, anchor = 1, start = "2026-11-01", next = "2026-11-01").copy(uid = "s1"))
        // 가족 가계부에서 같은 내역(같은 id)을 이미 받아 둔 경우
        dao.saveEntry(Recur.entryOf(dao.allSchedules().single(), LocalDate.of(2026, 11, 1)))
        assertEquals(1, RecurRunner(dao).run(LocalDate.of(2026, 12, 4)))
        val uids = dao.allEntries().map { it.uid }.sorted()
        assertEquals(listOf("sch_s1_20261101", "sch_s1_20261201"), uids) // 11월은 새로 안 만들고 연결만
        assertEquals(2, dao.allScheduleRuns().size)
    }

    @Test fun createJoinLeaveFlow() = runBlocking {
        val server = FakeRemote()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val momDb = phone(); val dadDb = phone()
        val mom = Family(ctx, momDb, app.settings, kr.co.chagok.data.Backup(ctx, momDb), server.as_("mom"), FakeAuth(FamilyUser("mom", "엄마", "")))
        val dad = Family(ctx, dadDb, app.settings, kr.co.chagok.data.Backup(ctx, dadDb), server.as_("dad"), FakeAuth(FamilyUser("dad", "아빠", "")))
        dad.ui.value.let { if (it.inFamily) error("prefs leak") }
        momDb.dao().saveSchedule(sched("통신비", 55_000))
        dadDb.dao().saveSchedule(sched("아빠 것", 1))
        val h = mom.create("우리집", "엄마").getOrThrow()
        mom.syncNow()
        assertEquals(h.id, server.meta["mom"])
        assertEquals(1, server.docs["${h.id}/schedules"]!!.size)
        val inv = mom.makeInvite().getOrThrow()
        assertTrue(inv.code.matches(Regex("^[A-HJ-NP-Z2-9]{8}$")))
        assertEquals(inv, dad.previewInvite(Remote.showCode(inv.code).lowercase()).getOrThrow()) // 소문자 · 하이픈도 됨
        assertFalse(dad.join(inv.copy(expiresAt = 1), "아빠").isSuccess) // 만료
        val backups = File(ctx.filesDir, "family-backups").also { it.deleteRecursively() }
        dad.join(inv, "아빠").getOrThrow()
        dad.syncNow()
        assertEquals(listOf("통신비"), dadDb.dao().allSchedules().map { it.name }) // 바로 들어감: 가족 것으로 바뀜
        assertEquals(1, backups.listFiles()!!.size) // 들어가기 전 자료는 백업 파일로
        assertEquals(h.id, server.meta["dad"])
        assertEquals(listOf("엄마", "아빠"), dad.ui.value.members.map { it.name })
        // 엄마가 아빠를 내보내면 아빠 폰은 다음 맞추기에서 '빠짐' 상태, 자료는 남음
        mom.removeMember("dad").getOrThrow()
        assertFalse(dad.syncNow())
        assertTrue(dad.ui.value.removed); assertFalse(dad.ui.value.inFamily)
        assertEquals(listOf("통신비"), dadDb.dao().allSchedules().map { it.name })
        assertEquals(0L, dadDb.dao().syncValue(FamilySync.KEY_ACTIVE))
        assertNull(server.meta["dad"])
        // 엄마가 가족 삭제
        mom.deleteFamily().getOrThrow()
        assertTrue(server.households.isEmpty()); assertNull(server.meta["mom"]); assertFalse(mom.ui.value.inFamily)
        Unit
    }

    @Test fun reinstallReconnectsWithoutInvite() = runBlocking {
        val server = FakeRemote()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val oldDb = phone()
        val mom = Family(ctx, oldDb, app.settings, kr.co.chagok.data.Backup(ctx, oldDb), server.as_("mom"), FakeAuth(FamilyUser("mom", "엄마", "")))
        oldDb.dao().saveSchedule(sched("통신비", 55_000))
        val h = mom.create("우리집", "엄마").getOrThrow()
        assertTrue(mom.syncNow())
        // 앱을 지우고 다시 깖: 빈 폰, 같은 계정
        val newDb = phone()
        ctx.getSharedPreferences("family", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val again = Family(ctx, newDb, app.settings, kr.co.chagok.data.Backup(ctx, newDb), server.as_("mom"), FakeAuth(FamilyUser("mom", "엄마", "")))
        assertFalse(again.ui.value.inFamily)
        val prev = again.findPrevious()
        assertEquals(h.id, prev?.id)
        // 다른 계정은 못 찾음
        val other = Family(ctx, phone(), app.settings, kr.co.chagok.data.Backup(ctx, newDb), server.as_("x"), FakeAuth(FamilyUser("x", "남", "")))
        server.meta["x"] = h.id
        assertNull(other.findPrevious())
        again.reconnect(prev!!).getOrThrow()
        assertTrue(again.syncNow())
        assertTrue(again.ui.value.inFamily)
        assertEquals("mom", again.ui.value.ownerUid) // 관리자 그대로
        assertEquals(listOf("통신비"), newDb.dao().allSchedules().map { it.name }) // 가족 것을 다시 받음
        Unit
    }

    @Test fun offlineKeepsQueue() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        val a = phone(); val sa = FamilySync(a, server.as_("A"))
        a.dao().saveSchedule(sched("통신비", 55_000)); sa.activate(true)
        server.offline = true
        assertTrue(runCatching { sa.sync(h.id, "A", today) }.isFailure)
        assertEquals(1, a.dao().outboxSize()) // 못 올린 것은 남음
        server.offline = false
        sa.sync(h.id, "A", today)
        assertEquals(0, a.dao().outboxSize())
        assertNotNull(server.doc(h.id, "schedules", a.dao().allSchedules().single().uid))
    }
}
