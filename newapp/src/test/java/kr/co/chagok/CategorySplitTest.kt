package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.CategorySplit
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.FavoriteEntity
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.family.FamilySync
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.family.LedgerConfig
import kr.co.chagok.family.Member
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

/** 고정지출 분류 정리 (0.24.0): 분류 · 내역 · 예산 · 정기 · 할부 · 즐겨찾기, 가족 두 폰 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CategorySplitTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dbs = mutableListOf<AppDatabase>()
    private fun phone(): AppDatabase = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).addCallback(SyncTriggers.callback)
        .allowMainThreadQueries().build().also { dbs += it }
    @After fun close() { dbs.forEach { it.close() } }
    private val today = LocalDate.of(2026, 12, 5)

    /** 0.23.0 까지의 기본 분류 일부 + 직접 만든 '고정지출 › 월세' */
    private suspend fun oldLedger(db: AppDatabase) {
        val d = db.dao()
        val old = listOf("관리비", "전기세", "가스비", "수도세", "보험료", "통신료", "구독료", "월세")
        d.insertCategories(listOf(CategoryEntity(income = false, name = "고정지출", icon = "🏠", position = 1)) +
            old.mapIndexed { i, n -> CategoryEntity(income = false, name = "고정지출 › $n", position = i + 1) } +
            listOf(CategoryEntity(income = false, name = "식비", position = 2),
                CategoryEntity(income = false, name = "문화/여가", icon = "🖼️", position = 3), CategoryEntity(income = false, name = "문화/여가 › 영화", position = 1),
                CategoryEntity(income = false, name = "금융", icon = "💵", position = 4), CategoryEntity(income = false, name = "금융 › 저축", position = 1),
                CategoryEntity(income = false, name = "금융 › 보험료", position = 2), // 이미 있는 이름 → 합쳐짐
                CategoryEntity(income = true, name = "급여", position = 1)))
        fun e(cat: String, amount: Long) = EntryEntity(kind = Kind.EXPENSE, amount = amount, category = cat, date = "2026-12-03")
        listOf(e("고정지출 › 관리비", 214_000), e("고정지출 › 보험료", 308_000), e("고정지출 › 구독료", 17_000), e("고정지출", 5_000),
            e("식비", 9_500), e("고정지출대", 1)).forEach { d.saveEntry(it) }
        d.saveSchedule(ScheduleEntity(name = "보험", amount = 308_000, category = "고정지출 › 보험료", startDate = "2026-01-25", nextDate = "2026-12-25", anchor = 25))
        d.saveSchedule(ScheduleEntity(name = "통신비", amount = 55_000, category = "고정지출 › 통신료", startDate = "2026-01-25", nextDate = "2026-12-25", anchor = 25))
        d.saveInstallment(InstallmentEntity(name = "보일러", total = 600_000, months = 6, startDate = "2026-11-10", category = "고정지출 › 관리비"))
        d.saveFavorite(FavoriteEntity(name = "넷플릭스", amount = 17_000, category = "고정지출 › 구독료"))
        d.saveBudgets(listOf(BudgetEntity("2026-12", "고정지출", 600_000), BudgetEntity("2026-12", "고정지출 › 보험료", 300_000),
            BudgetEntity("2026-12", "금융 › 보험료", 50_000), BudgetEntity("2026-12", "식비", 400_000)))
    }

    @Test fun targets() {
        assertEquals("주거/통신", CategorySplit.target("고정지출"))
        assertEquals("주거/통신 › 관리비", CategorySplit.target("고정지출 › 관리비"))
        assertEquals("주거/통신 › 월세", CategorySplit.target("고정지출 › 월세"))
        assertEquals("금융 › 보험료", CategorySplit.target("고정지출 › 보험료"))
        assertEquals("문화/여가 › 구독료", CategorySplit.target("고정지출 › 구독료"))
        assertNull(CategorySplit.target("고정지출대"))
        assertNull(CategorySplit.target("식비"))
    }

    @Test fun movesEverything() = runBlocking {
        val db = phone(); oldLedger(db); val d = db.dao()
        val rootUid = d.allCategories().single { it.name == "고정지출" }.uid
        assertTrue(CategorySplit.run(db))
        val cats = d.allCategories()
        assertTrue(cats.none { it.name.startsWith("고정지출") })
        // 큰 분류는 이름만 바뀌어 uid · 아이콘 · 순서가 그대로
        val home = cats.single { it.name == "주거/통신" }
        assertEquals(rootUid, home.uid); assertEquals("🏠", home.icon); assertEquals(1, home.position)
        assertEquals(listOf("관리비", "전기세", "가스비", "수도세", "통신료", "월세"),
            cats.filter { it.parent == "주거/통신" && !it.isRoot }.sortedBy { it.position }.map { it.leaf })
        assertEquals(1, cats.count { it.name == "금융 › 보험료" })
        assertEquals("구독료", cats.filter { it.parent == "문화/여가" && !it.isRoot }.maxBy { it.position }.leaf)
        // 내역
        val cat = d.allEntries().associate { it.amount to it.category }
        assertEquals("주거/통신 › 관리비", cat[214_000L]); assertEquals("금융 › 보험료", cat[308_000L])
        assertEquals("문화/여가 › 구독료", cat[17_000L]); assertEquals("주거/통신", cat[5_000L])
        assertEquals("식비", cat[9_500L]); assertEquals("고정지출대", cat[1L])
        // 정기 · 할부 · 즐겨찾기
        assertEquals(setOf("금융 › 보험료", "주거/통신 › 통신료"), d.allSchedules().map { it.category }.toSet())
        assertEquals("주거/통신 › 관리비", d.allInstallments().single().category)
        assertEquals("문화/여가 › 구독료", d.allFavorites().single().category)
        // 예산: 같은 분류로 모이면 더함
        val b = d.allBudgets().associate { it.category to it.amount }
        assertEquals(mapOf("주거/통신" to 600_000L, "금융 › 보험료" to 350_000L, "식비" to 400_000L), b)
        // 두 번째는 할 일 없음
        assertFalse(CategorySplit.run(db))
    }

    @Test fun missingParentIsCreated() = runBlocking {
        val db = phone(); val d = db.dao()
        d.insertCategories(listOf(CategoryEntity(income = false, name = "고정지출", position = 1), CategoryEntity(income = false, name = "고정지출 › 보험료", position = 1),
            CategoryEntity(income = false, name = "식비", position = 2)))
        assertTrue(CategorySplit.run(db))
        val fin = d.allCategories().single { it.name == "금융" }
        assertEquals(CategorySplit.uidFor("금융"), fin.uid); assertEquals("💵", fin.icon); assertEquals(3, fin.position)
        assertTrue(d.allCategories().any { it.name == "금융 › 보험료" })
    }

    private class Cfg(override var monthStart: Int = 1, override var weekStart: Int = 0) : LedgerConfig

    /** 엄마(A) · 아빠(B) 가족: 둘 다 옛 분류로 맞춰진 상태에서 시작 */
    private inner class Family2 {
        val server = FakeRemote()
        val a = phone(); val b = phone()
        val sa = FamilySync(a, server.as_("A"), now = { server.clock }, config = Cfg())
        val sb = FamilySync(b, server.as_("B"), now = { server.clock }, config = Cfg())
        val hid: String
        init {
            val h = runBlocking { server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마") }
            server.households[h.id] = h.copy(members = h.members + Member("B", "아빠", "member"))
            hid = h.id
            runBlocking { oldLedger(a); sa.activate(queueAll = true); syncA(); sb.replaceWithFamily(); syncB() }
        }
        suspend fun syncA() = sa.sync(hid, "A", today)
        suspend fun syncB() = sb.sync(hid, "B", today)
    }

    private suspend fun view(db: AppDatabase): Map<String, Any> {
        val d = db.dao()
        return mapOf(
            "categories" to d.allCategories().map { Triple(it.uid, it.name, it.icon) }.toSet(),
            "entries" to d.allEntries().map { it.uid to it.category }.toSet(),
            "schedules" to d.allSchedules().map { it.uid to it.category }.toSet(),
            "installments" to d.allInstallments().map { it.uid to it.category }.toSet(),
            "favorites" to d.allFavorites().map { it.uid to it.category }.toSet(),
            "budgets" to d.allBudgets().toSet(),
        )
    }

    @Test fun onePhoneSplitsOtherFollows() = runBlocking {
        val f = Family2()
        assertTrue(f.b.dao().allCategories().any { it.name == "고정지출" })
        assertTrue(CategorySplit.run(f.a))
        f.syncA(); f.syncB()
        assertEquals(view(f.a), view(f.b))
        assertTrue(f.b.dao().allCategories().none { it.name.startsWith("고정지출") })
        // 아빠 폰은 이미 받은 상태라 정리할 것이 없음
        assertFalse(CategorySplit.run(f.b))
        assertEquals(0, f.a.dao().outboxSize()); assertEquals(0, f.b.dao().outboxSize())
    }

    @Test fun bothPhonesSplitBeforeSyncing() = runBlocking {
        val f = Family2()
        assertTrue(CategorySplit.run(f.a)); assertTrue(CategorySplit.run(f.b))
        repeat(3) { f.syncA(); f.syncB() }
        assertEquals(view(f.a), view(f.b))
        // 서버에 살아 있는 '주거/통신' 문서는 하나, '고정지출' 은 없음
        val alive = f.server.docs["${f.hid}/categories"]!!.values.filter { it.first["deleted"] != true }.map { it.first["name"] }
        assertEquals(1, alive.count { it == "주거/통신" })
        assertTrue(alive.none { (it as String).startsWith("고정지출") })
        assertEquals(0, f.a.dao().outboxSize()); assertEquals(0, f.b.dao().outboxSize())
    }
}
