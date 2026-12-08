package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.Backup
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.RecurRunner
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.family.Family
import kr.co.chagok.family.FamilySync
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.family.Member
import kr.co.chagok.family.RemoteOffline
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 가족 가계부 4단계: 인터넷 끊김 · 두 폰이 같은 것을 고침 · 올리다 끊김 · 빠짐 · 빈 가계부로 시작 · 백업 (docs/family-sync.md 5절) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyConflictTest {
    private val app get() = RuntimeEnvironment.getApplication() as ChagokApp
    private val dbs = mutableListOf<AppDatabase>()
    private fun phone(): AppDatabase = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).addCallback(SyncTriggers.callback)
        .allowMainThreadQueries().build().also { dbs += it }
    private val today = LocalDate.of(2026, 12, 4)
    @After fun close() { dbs.forEach { it.close() } }

    private fun ex(note: String, amount: Long, date: String = "2026-12-03") =
        EntryEntity(kind = Kind.EXPENSE, amount = amount, category = "식비", note = note, date = date, account = "현금")

    /** 엄마(A, 관리자) · 아빠(B). 엄마 폰의 가계부로 시작해 아빠 폰까지 맞춘 상태 */
    private inner class Two {
        val server = FakeRemote()
        val hid: String
        val a = phone(); val b = phone()
        val sa = FamilySync(a, server.as_("A"))
        val sb = FamilySync(b, server.as_("B"))
        init {
            val h = runBlocking { server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마") }
            server.households[h.id] = h.copy(members = h.members + Member("B", "아빠", "member"))
            hid = h.id
            runBlocking {
                a.dao().insertEntries(listOf(ex("점심", 9_500), ex("장보기", 54_320), ex("택시", 12_000)))
                sa.activate(queueAll = true); syncA()
                sb.replaceWithFamily(); syncB()
            }
        }
        suspend fun syncA() = sa.sync(hid, "A", today)
        suspend fun syncB() = sb.sync(hid, "B", today)
        suspend fun entry(db: AppDatabase, note: String) = db.dao().allEntries().first { it.note == note }
        suspend fun notes(db: AppDatabase) = db.dao().allEntries().map { it.note to it.amount }.toSet()
    }

    @Test fun offlineChangesGoUpWhenBack() = runBlocking {
        val t = Two()
        t.server.offline = true
        t.a.dao().saveEntry(ex("커피", 4_800))
        t.a.dao().saveEntry(t.entry(t.a, "점심").copy(amount = 10_000))
        t.a.dao().deleteEntry(t.entry(t.a, "택시"))
        try { t.syncA(); fail("인터넷이 없으면 실패해야 함") } catch (_: RemoteOffline) {}
        assertEquals(3, t.sa.pendingCount()) // 못 올린 것은 그대로 남음
        assertEquals(setOf("점심" to 9_500L, "장보기" to 54_320L, "택시" to 12_000L), t.notes(t.b))

        t.server.offline = false
        t.syncA(); t.syncB()
        assertEquals(0, t.sa.pendingCount())
        assertEquals(setOf("점심" to 10_000L, "장보기" to 54_320L, "커피" to 4_800L), t.notes(t.b))
        assertEquals(t.notes(t.a), t.notes(t.b))
    }

    @Test fun sameEntryOnTwoPhonesLastSaveWins() = runBlocking {
        val t = Two()
        // 둘 다 인터넷 없이 같은 내역을 고침 → 나중에 올라간 아빠 것이 남음 (문서 단위)
        t.a.dao().saveEntry(t.entry(t.a, "장보기").copy(amount = 60_000))
        t.b.dao().saveEntry(t.entry(t.b, "장보기").copy(memo = "마트"))
        t.syncA(); t.syncB(); t.syncA()
        val a = t.entry(t.a, "장보기"); val b = t.entry(t.b, "장보기")
        assertEquals(54_320L, a.amount); assertEquals("마트", a.memo)
        assertEquals(a.copy(id = 0), b.copy(id = 0))
        assertEquals("B", a.updatedBy)
    }

    @Test fun deleteWinsOverOfflineEditAndEditIsKept() = runBlocking {
        val t = Two()
        // 0.30.0: 엄마가 지운 뒤 (아직 못 받은) 아빠가 고쳐도 되살아나지 않음 (지운 게 이김, T10)
        t.a.dao().deleteEntry(t.entry(t.a, "택시"))
        t.syncA()
        t.b.dao().saveEntry(t.entry(t.b, "택시").copy(amount = 13_000))
        val r = t.syncB(); t.syncA()
        assertTrue(t.a.dao().allEntries().none { it.note == "택시" })
        assertTrue(t.b.dao().allEntries().none { it.note == "택시" })
        assertEquals(t.notes(t.a), t.notes(t.b))
        assertEquals(0, t.sb.pendingCount())
        // 아빠가 고친 내용은 조용히 사라지지 않고 돌려받음 (화면에서 알리고 되살리기)
        assertEquals(listOf("택시" to 13_000L), r.dropped.map { it.note to it.amount })
        assertEquals(true, t.server.docs["${t.hid}/entries"]!!.values.single { it.first["note"] == "택시" }.first["deleted"])

        // 아빠가 고친 뒤 엄마가 지우면: 지운 게 나중 → 둘 다 없음
        t.b.dao().saveEntry(t.entry(t.b, "점심").copy(amount = 11_000))
        t.syncB()
        t.a.dao().deleteEntry(t.entry(t.a, "점심"))
        t.syncA(); t.syncB()
        assertTrue(t.a.dao().allEntries().none { it.note == "점심" })
        assertTrue(t.b.dao().allEntries().none { it.note == "점심" })
    }

    @Test fun samePaymentDayOnTwoPhonesMakesOneEntry() = runBlocking {
        val t = Two()
        t.a.dao().saveSchedule(ScheduleEntity(name = "관리비", amount = 210_000, category = "주거", account = "현금",
            anchor = 4, startDate = "2026-12-04", nextDate = "2026-12-04"))
        t.syncA(); t.syncB()
        // 둘 다 인터넷 없이 앱을 열어 그날 정기지출이 각자 입력됨
        assertEquals(1, RecurRunner(t.a.dao()).run(today))
        assertEquals(1, RecurRunner(t.b.dao()).run(today))
        t.syncA(); t.syncB(); t.syncA()
        for (db in listOf(t.a, t.b)) {
            assertEquals(1, db.dao().allEntries().count { it.note == "관리비" })
            assertEquals(1, db.dao().allScheduleRuns().size)
            assertEquals("2027-01-04", db.dao().allSchedules().single().nextDate)
        }
        assertEquals(1, t.server.docs["${t.hid}/entries"]!!.values.count { it.first["note"] == "관리비" })
        assertEquals(0, t.sa.pendingCount()); assertEquals(0, t.sb.pendingCount())
    }

    @Test fun pushCutOffIsSentAgain() = runBlocking {
        val t = Two()
        t.a.dao().saveEntry(ex("커피", 4_800))
        t.server.failAfterWrite = true // 서버에는 적혔지만 폰은 실패로 앎
        try { t.syncA(); fail() } catch (_: RemoteOffline) {}
        assertEquals(1, t.sa.pendingCount())
        t.syncA(); t.syncB()
        assertEquals(0, t.sa.pendingCount())
        assertEquals(1, t.b.dao().allEntries().count { it.note == "커피" })
        assertEquals(1, t.server.docs["${t.hid}/entries"]!!.values.count { it.first["note"] == "커피" })
    }

    @Test fun editWhileUploadingIsNotLost() = runBlocking {
        val t = Two()
        t.a.dao().saveEntry(t.entry(t.a, "점심").copy(amount = 10_000))
        Thread.sleep(5)
        // 올리는 사이에 화면에서 한 번 더 고침
        t.server.beforePush = { col -> if (col == "entries") { t.server.beforePush = null; t.a.dao().saveEntry(t.entry(t.a, "점심").copy(amount = 11_000)) } }
        t.syncA()
        assertEquals(1, t.sa.pendingCount()) // 나중에 고친 것은 아직 올릴 목록에
        assertEquals(11_000L, t.entry(t.a, "점심").amount) // 받기가 덮지 않음
        t.syncA(); t.syncB()
        assertEquals(11_000L, t.entry(t.b, "점심").amount)
    }

    @Test fun progressCountsUp() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        val a = phone()
        a.dao().insertEntries((1..450).map { ex("n$it", it.toLong()) })
        val s = FamilySync(a, server.as_("A"))
        s.activate(queueAll = true)
        val seen = mutableListOf<Pair<Int, Int>>()
        s.sync(h.id, "A", today) { sent, total -> seen += sent to total }
        val total = seen.first().second
        assertTrue(total >= 450)
        assertEquals(0, seen.first().first)
        assertEquals(total to total, seen.last())
        assertTrue(seen.zipWithNext().all { (x, y) -> y.first >= x.first })
        assertTrue(seen.any { it.first in 1 until total }) // 중간 건수도 보임
    }

    // ───── Family (화면 쪽 동작) ─────

    private fun family(db: AppDatabase, server: FakeRemote, user: FamilyUser): Family =
        Family(app, db, app.settings, Backup(app, db), server.as_(user.uid), FakeAuth(user))

    private fun clearFamilyFiles() {
        app.getSharedPreferences("family", 0).edit().clear().commit()
        java.io.File(app.filesDir, "family-backups").deleteRecursively()
    }

    @Test fun removedWhileOfflineKeepsData() = runBlocking {
        clearFamilyFiles()
        val t = Two()
        app.getSharedPreferences("family", 0).edit().putString("hid", t.hid).putString("name", "우리집").putString("owner", "A")
            .putString("members", "[{\"uid\":\"A\",\"name\":\"엄마\",\"role\":\"owner\",\"joinedAt\":1},{\"uid\":\"B\",\"name\":\"아빠\",\"role\":\"member\",\"joinedAt\":2}]").commit()
        val dad = family(t.b, t.server, FamilyUser("B", "아빠", ""))
        t.b.dao().saveEntry(ex("주유", 60_000)) // 인터넷 없을 때 적음
        t.server.removeMember(t.hid, "B") // 그사이 엄마가 내보냄
        assertFalse(dad.syncNow())
        assertFalse(dad.ui.value.inFamily); assertTrue(dad.ui.value.removed)
        assertEquals(4, t.b.dao().allEntries().size) // 이 폰 자료는 그대로
        assertEquals(0, t.sb.pendingCount())
        assertNull(t.server.docs["${t.hid}/entries"]!!.values.firstOrNull { it.first["note"] == "주유" })
    }

    @Test fun createFreshKeepsBackupAndLists() = runBlocking {
        clearFamilyFiles()
        val server = FakeRemote()
        val db = phone()
        db.dao().saveCategory(CategoryEntity(income = false, name = "식비"))
        db.dao().insertEntries(listOf(ex("점심", 9_500), ex("장보기", 54_320)))
        db.dao().saveSchedule(ScheduleEntity(name = "통신비", amount = 55_000, category = "통신", account = "현금", startDate = "2026-12-01", nextDate = "2026-12-25"))
        db.dao().saveBudgets(listOf(BudgetEntity("2026-12", "", 1_000_000)))
        val mom = family(db, server, FamilyUser("A", "엄마", ""))
        assertEquals(2, mom.entryCount())
        val h = mom.create("우리집", "엄마", fresh = true).getOrThrow()
        mom.syncNow()

        assertEquals(0, db.dao().allEntries().size)
        assertEquals(0, db.dao().allSchedules().size)
        assertEquals(0, db.dao().allBudgets().size)
        assertEquals(listOf("식비"), db.dao().allCategories().map { it.name }.filter { it == "식비" })
        assertNull(server.docs["${h.id}/entries"])
        assertNotNull(server.docs["${h.id}/categories"])
        // 백업 파일에 지운 내역이 남아 있고, 가족 가계부 안에서는 되돌리기 안 됨
        val b = mom.backups().single()
        assertEquals(Family.TAG_FRESH, b.kind); assertEquals("빈 가계부로 시작하기 전", b.label)
        assertEquals(2, Backup(app, db).inspect(b.file.readText())["entries"])
        assertFalse(mom.canRestore())
        // 나간 뒤(삭제)에는 되돌릴 수 있고, 되돌리면 내역이 돌아옴
        mom.deleteFamily().getOrThrow()
        assertTrue(mom.canRestore())
        Backup(app, db).import(b.file.readText(), app.settings)
        assertEquals(setOf("점심", "장보기"), db.dao().allEntries().map { it.note }.toSet())
        mom.deleteBackup(b)
        assertTrue(mom.backups().isEmpty())
    }

    @Test fun createKeepUploadsEverything() = runBlocking {
        clearFamilyFiles()
        val server = FakeRemote()
        val db = phone()
        db.dao().insertEntries(listOf(ex("점심", 9_500), ex("장보기", 54_320)))
        val mom = family(db, server, FamilyUser("A", "엄마", ""))
        val h = mom.create("우리집", "엄마").getOrThrow()
        mom.syncNow()
        assertEquals(2, server.docs["${h.id}/entries"]!!.size)
        assertTrue(mom.backups().isEmpty()) // 그대로 가져가면 백업은 만들지 않음
    }
}
