package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetGroupEntity
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.FavoriteEntity
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.InstallmentPartEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.NoteEntity
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleRunEntity
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.family.FamilySync
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.family.LedgerConfig
import kr.co.chagok.family.Member
import kr.co.chagok.family.hexOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 가족 가계부 3단계: 모든 표 동기화 · 같은 이름 합치기 · 서로 가리키는 칸 · 설정 (docs/family-sync.md) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyLedgerSyncTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dbs = mutableListOf<AppDatabase>()
    private fun phone(): AppDatabase = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).addCallback(SyncTriggers.callback)
        .allowMainThreadQueries().build().also { dbs += it }
    private val today = LocalDate.of(2026, 12, 4)
    @After fun close() { dbs.forEach { it.close() } }

    private class Cfg(override var monthStart: Int = 1, override var weekStart: Int = 0) : LedgerConfig

    /** 엄마(A, 관리자) · 아빠(B) 가족 */
    private inner class Family2 {
        val server = FakeRemote()
        val hid: String
        val a = phone(); val b = phone()
        val ca = Cfg(); val cb = Cfg()
        val sa = FamilySync(a, server.as_("A"), now = { server.clock }, config = ca)
        val sb = FamilySync(b, server.as_("B"), now = { server.clock }, config = cb)
        init {
            val h = runBlocking { server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마") }
            server.households[h.id] = h.copy(members = h.members + Member("B", "아빠", "member"))
            hid = h.id
        }
        suspend fun syncA() = sa.sync(hid, "A", today)
        suspend fun syncB() = sb.sync(hid, "B", today)
    }

    /** 비교용: 기기마다 다른 번호(id) · 기기에만 있는 사진은 빼고 */
    private suspend fun snapshot(db: AppDatabase): Map<String, Any> {
        val d = db.dao()
        val entryUid = d.allEntries().associate { it.id to it.uid }
        val schedUid = d.allSchedules().associate { it.id to it.uid }
        val instUid = d.allInstallments().associate { it.id to it.uid }
        return mapOf(
            "entries" to d.allEntries().map { it.copy(id = 0, photoUri = "") }.toSet(),
            "categories" to d.allCategories().map { it.copy(id = 0) }.toSet(),
            "groups" to d.allAssetGroups().map { it.copy(id = 0) }.toSet(),
            "assets" to d.allAssets().map { it.copy(id = 0) }.toSet(),
            "schedules" to d.allSchedules().map { it.copy(id = 0) }.toSet(),
            "runs" to d.allScheduleRuns().map { Triple(schedUid[it.scheduleId], it.date, if (it.entryId > 0) entryUid[it.entryId] else it.entryId.toString()) }.toSet(),
            "installments" to d.allInstallments().map { it.copy(id = 0) }.toSet(),
            "parts" to d.allInstallmentParts().map { Triple(instUid[it.installmentId], it.number, entryUid[it.entryId] to it.date) }.toSet(),
            "budgets" to d.allBudgets().toSet(),
            "favorites" to d.allFavorites().map { it.copy(id = 0) }.toSet(),
            "notes" to d.allNotes().map { it.copy(id = 0) }.toSet(),
        )
    }

    /** 엄마 폰에 모든 표를 조금씩 */
    private suspend fun fill(db: AppDatabase) {
        val d = db.dao()
        d.insertCategories(listOf(CategoryEntity(income = false, name = "식비", icon = "🍚"), CategoryEntity(income = false, name = "교통/차량"),
            CategoryEntity(income = true, name = "급여", position = 1)))
        d.insertAssetGroups(listOf(AssetGroupEntity(name = "통장"), AssetGroupEntity(name = "카드", isCard = true)))
        d.insertAssets(listOf(AssetEntity(name = "생활비통장", groupName = "통장", kind = "bank", bankName = "농협", openingBalance = 100_000),
            AssetEntity(name = "생활카드", groupName = "카드", kind = "card", last4 = "1234", payDay = 25, payAccount = "생활비통장")))
        val lunch = d.saveEntry(EntryEntity(kind = Kind.EXPENSE, amount = 9_500, category = "식비", date = "2026-12-03", account = "생활카드",
            counterparty = "회사 앞 식당", photoUri = "receipt_1.jpg", memo = "메모", createdAt = 111))
        d.saveEntry(EntryEntity(kind = Kind.INCOME, amount = 3_200_000, category = "급여", date = "2026-11-25", account = "생활비통장", createdAt = 222))
        val sid = d.saveSchedule(ScheduleEntity(name = "통신비", amount = 55_000, category = "식비", startDate = "2026-01-01", nextDate = "2026-12-25", anchor = 25))
        d.saveRun(ScheduleRunEntity(sid, "2026-11-25", lunch)); d.saveRun(ScheduleRunEntity(sid, "2026-10-25", -1)); d.saveRun(ScheduleRunEntity(sid, "2026-12-25", 0))
        val iid = d.saveInstallment(InstallmentEntity(name = "냉장고", total = 1_200_000, months = 12, startDate = "2026-11-10", account = "생활카드"))
        d.addPart(InstallmentPartEntity(iid, 1, lunch, "2026-11-10"))
        d.saveBudgets(listOf(BudgetEntity("2026-12", "", 2_000_000), BudgetEntity("2026-12", "교통/차량", 150_000)))
        d.saveFavorite(FavoriteEntity(name = "커피", amount = 4_500, category = "식비"))
        d.saveNote(NoteEntity(month = "2026-12", body = "이번 달은 아껴 쓰기"))
    }

    @Test fun hexMatchesSqlite() = runBlocking {
        val db = phone()
        db.dao().saveBudgets(listOf(BudgetEntity("2026-12", "교통/차량 › 주유", 1)))
        val c = db.openHelper.readableDatabase.query("SELECT hex(category) FROM budgets").use { it.moveToFirst(); it.getString(0) }
        assertEquals(c, hexOf("교통/차량 › 주유"))
    }

    @Test fun everyTableReachesTheOtherPhone() = runBlocking {
        val f = Family2()
        fill(f.a)
        f.ca.monthStart = 25
        f.sa.activate(queueAll = true)
        f.syncA()
        assertEquals(0, f.a.dao().outboxSize())

        // 사진은 올리지 않음, 쓴 사람은 올린 사람
        val lunch = f.a.dao().allEntries().first { it.amount == 9_500L }
        val doc = f.server.doc(f.hid, "entries", lunch.uid)!!
        assertFalse(doc.containsKey("photoUri"))
        assertEquals("A", doc["createdBy"])
        assertEquals("A", f.a.dao().allEntries().first { it.amount == 9_500L }.createdBy) // 이 폰에도 적힘
        // 예산 id 는 '/' 없이
        assertTrue(f.server.docs["${f.hid}/budgets"]!!.keys.all { !it.contains('/') })

        // 아빠 폰: 자기 자료는 비우고 가족 것을 받음
        f.b.dao().insertCategories(listOf(CategoryEntity(income = false, name = "아빠 분류")))
        f.sb.replaceWithFamily()
        val r = f.syncB()
        assertEquals(snapshot(f.a), snapshot(f.b))
        assertEquals(0, f.b.dao().outboxSize()) // 받은 것은 되올리지 않음
        assertEquals(25, f.cb.monthStart); assertTrue(r.configChanged)
        assertEquals("", f.b.dao().allEntries().first { it.amount == 9_500L }.photoUri)
    }

    @Test fun editsDeletesAndPhotoStayLocal() = runBlocking {
        val f = Family2()
        fill(f.a); f.sa.activate(queueAll = true); f.syncA()
        f.sb.replaceWithFamily(); f.syncB()

        // 아빠가 내역을 고치면 엄마 폰에도, 엄마 폰의 영수증 사진은 그대로
        val bl = f.b.dao().allEntries().first { it.amount == 9_500L }
        f.b.dao().saveEntry(bl.copy(note = "점심", amount = 10_000))
        f.syncB(); f.syncA()
        val al = f.a.dao().allEntries().first { it.uid == bl.uid }
        assertEquals(10_000L, al.amount); assertEquals("점심", al.note)
        assertEquals("receipt_1.jpg", al.photoUri)
        assertEquals("A", al.createdBy); assertEquals("B", al.updatedBy)

        // 엄마가 지우면 아빠 폰에서도
        f.a.dao().deleteEntry(al)
        f.syncA(); f.syncB()
        assertNull(f.b.dao().entryIdByUid(bl.uid))

        // 분류 이름을 바꾸면 그 분류 예산 문서가 옮겨 감 (옛 문서는 지움)
        f.a.dao().moveBudgetCategory("교통/차량", "교통")
        f.syncA(); f.syncB()
        assertEquals(setOf("", "교통"), f.b.dao().allBudgets().map { it.category }.toSet())
        assertEquals(true, f.server.doc(f.hid, "budgets", "2026-12_" + hexOf("교통/차량"))!!["deleted"])
        assertEquals(snapshot(f.a).minus("entries"), snapshot(f.b).minus("entries"))
    }

    @Test fun sameNameFromTwoPhonesBecomesOne() = runBlocking {
        val f = Family2()
        f.sa.activate(queueAll = true); f.sb.replaceWithFamily()
        // 두 폰이 따로 '간식' 분류와 '현금' 자산을 만듦
        f.a.dao().insertCategories(listOf(CategoryEntity(income = false, name = "간식")))
        f.b.dao().insertCategories(listOf(CategoryEntity(income = false, name = "간식")))
        f.a.dao().insertAssets(listOf(AssetEntity(name = "현금", groupName = "현금")))
        f.b.dao().insertAssets(listOf(AssetEntity(name = "현금", groupName = "현금", memo = "아빠 지갑")))
        // 합친 뒤 진 쪽 문서를 '지움'으로 올리는 데 한 번 더 걸림 → 그 뒤로는 조용해야 함 (계속 주고받지 않음)
        repeat(3) { f.syncA(); f.syncB() }
        val ua = f.a.dao().allCategories().single { it.name == "간식" }.uid
        val ub = f.b.dao().allCategories().single { it.name == "간식" }.uid
        assertEquals(ua, ub)
        assertEquals(f.a.dao().allAssets().single().uid, f.b.dao().allAssets().single().uid)
        // 서버에는 살아 있는 '간식' 문서가 하나
        val alive = f.server.docs["${f.hid}/categories"]!!.values.count { it.first["name"] == "간식" && it.first["deleted"] != true }
        assertEquals(1, alive)
        assertEquals(0, f.a.dao().outboxSize()); assertEquals(0, f.b.dao().outboxSize())
    }

    @Test fun handledRunIsNotUndone() = runBlocking {
        val f = Family2()
        val sid = f.a.dao().saveSchedule(ScheduleEntity(name = "관리비", amount = 1, startDate = "2026-01-01", nextDate = "2026-12-20", anchor = 20))
        f.sa.activate(queueAll = true); f.syncA()
        f.sb.replaceWithFamily(); f.syncB()
        val bs = f.b.dao().allSchedules().single()
        // 엄마 폰: 확인 대기, 아빠 폰: 같은 날을 이미 입력 → 아빠 것이 남음
        f.a.dao().saveRun(ScheduleRunEntity(sid, "2026-12-20", 0))
        val e = f.b.dao().saveEntry(EntryEntity(uid = "sch_${bs.uid}_20261220", kind = Kind.EXPENSE, amount = 1, category = "", date = "2026-12-20"))
        f.b.dao().saveRun(ScheduleRunEntity(bs.id, "2026-12-20", e))
        repeat(3) { f.syncB(); f.syncA() }
        val ae = f.a.dao().entryIdByUid("sch_${bs.uid}_20261220")!!
        assertEquals(ae, f.a.dao().allScheduleRuns().single().entryId)
        assertEquals(e, f.b.dao().allScheduleRuns().single().entryId)
    }

    @Test fun ownerUpgradeFromSchedulesOnly() = runBlocking {
        val f = Family2()
        fill(f.a)
        f.sa.activate(queueAll = false)
        f.a.dao().setSyncValue(FamilySync.KEY_TABLES, 0) // 0.13.0 에서 만든 가족
        assertTrue(f.sa.upgradeNeeded())
        f.sa.upgradeAsOwner(); f.syncA()
        assertFalse(f.sa.upgradeNeeded())
        assertEquals(2, f.server.docs["${f.hid}/entries"]!!.size)
        assertEquals(3, f.server.docs["${f.hid}/categories"]!!.size)
    }

    @Test fun localConfigChangeWinsUntilSent() = runBlocking {
        val f = Family2()
        f.sa.activate(queueAll = true); f.syncA()
        f.sb.replaceWithFamily(); f.syncB()
        f.ca.monthStart = 10; f.syncA()
        f.cb.monthStart = 15 // 아빠가 따로 바꾸고 아직 안 올림 → 받아도 덮지 않음, 올리면 아빠 것이 마지막
        f.sb.pull(f.hid, "B", today)
        assertEquals(15, f.cb.monthStart)
        f.syncB(); f.syncA()
        assertEquals(15, f.ca.monthStart)
    }
}
