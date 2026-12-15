package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.Kind
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.family.FamilySync
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.family.Member
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 아이폰 웹(web/src/model.ts entryToDoc)이 쓴 문서를 안드로이드가 그대로 받는지 (docs/family-sync.md 12절) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebDocCompatTest {
    private val app get() = RuntimeEnvironment.getApplication() as ChagokApp
    private val db: AppDatabase = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).addCallback(SyncTriggers.callback)
        .allowMainThreadQueries().build()
    @After fun close() = db.close()

    /** 웹이 쓰는 칸 그대로 (Firestore JS 는 정수를 정수로 저장 → 안드로이드에선 Long) */
    private fun webDoc(kind: Long, amount: Long, category: String, note: String, account: String, toAccount: String = "", counterparty: String = "") = mapOf(
        "kind" to kind, "amount" to amount, "category" to category, "note" to note, "date" to "2026-12-04",
        "account" to account, "toAccount" to toAccount, "counterparty" to counterparty, "fee" to 0L, "memo" to "웹에서", "remark" to "",
        "time" to "12:31", "tags" to "", "autoDebit" to false, "createdAt" to 1_796_000_000_000L, "createdBy" to "W", "deleted" to false,
    )

    @Test fun webEntriesArriveOnAndroid() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        server.households[h.id] = h.copy(members = h.members + Member("W", "아내", "member"))
        val sync = FamilySync(db, server.as_("A"))
        sync.activate(queueAll = true)
        val today = LocalDate.of(2026, 12, 4)
        val id1 = "0123456789abcdef0123456789abcdef"; val id2 = "fedcba9876543210fedcba9876543210"
        server.push(h.id, "W", "entries", listOf(
            id1 to webDoc(0, 12_000, "식비", "", "생활 신용카드", counterparty = "스타벅스강남점"),
            id2 to webDoc(2, 300_000, "", "적금", "생활비통장", toAccount = "적금통장"),
        ))
        sync.sync(h.id, "A", today)

        val e = db.dao().allEntries().first { it.uid == id1 }
        assertEquals(Kind.EXPENSE, e.kind); assertEquals(12_000L, e.amount); assertEquals("식비", e.category)
        assertEquals("스타벅스강남점", e.counterparty); assertEquals("생활 신용카드", e.account); assertEquals("12:31", e.time)
        assertEquals("웹에서", e.memo); assertEquals("W", e.createdBy); assertEquals("W", e.updatedBy); assertEquals(1_796_000_000_000L, e.createdAt)
        val t = db.dao().allEntries().first { it.uid == id2 }
        assertEquals(Kind.TRANSFER, t.kind); assertEquals("적금통장", t.toAccount)
        assertEquals(0, sync.pendingCount()) // 받은 것은 다시 올리지 않음

        // 웹에서 고침 → 금액만 바뀌고 쓴 사람은 그대로
        server.push(h.id, "W", "entries", listOf(id1 to webDoc(0, 13_500, "식비", "", "생활 신용카드", counterparty = "스타벅스강남점")))
        sync.sync(h.id, "A", today)
        assertEquals(13_500L, db.dao().allEntries().first { it.uid == id1 }.amount)

        // 웹에서 지움 (set merge {deleted:true})
        server.push(h.id, "W", "entries", listOf(id2 to mapOf("deleted" to true)))
        sync.sync(h.id, "A", today)
        assertNull(db.dao().allEntries().firstOrNull { it.uid == id2 })
        assertEquals(1, db.dao().allEntries().size)
    }

    /** 지출수단 누구 것(owner): 웹이 쓴 "나만" 자산이 안드로이드로, 안드로이드 자산의 owner 가 서버로 */
    @Test fun assetOwnerRoundTrip() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        server.households[h.id] = h.copy(members = h.members + Member("W", "아내", "member"))
        val sync = FamilySync(db, server.as_("A"))
        sync.activate(queueAll = true)
        val today = LocalDate.of(2026, 12, 4)
        val wid = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        server.push(h.id, "W", "assets", listOf(wid to mapOf(
            "name" to "아내 신한카드", "groupName" to "카드", "openingBalance" to 0L, "memo" to "", "position" to 9L, "hidden" to false, "archived" to false,
            "kind" to "card", "bankName" to "신한", "color" to 4L, "border" to 0L, "last4" to "4321", "payDay" to 15L, "payAccount" to "", "owner" to "W", "deleted" to false,
        )))
        sync.sync(h.id, "A", today)
        val a = db.dao().allAssets().first { it.uid == wid }
        assertEquals("W", a.owner)
        val own = kr.co.chagok.data.Ownership("A", mapOf("A" to "엄마", "W" to "아내"))
        assertEquals(false, own.mine(a)); assertEquals("아내", own.ownerName(a))
        assertEquals("아내의 '아내 신한카드'와 이름이 같아요. '엄마 아내 신한카드'처럼 다르게 지어 주세요", own.clashText(a))

        // 안드로이드에서 "나만" 으로 만든 자산 → 서버 문서에 owner
        db.dao().saveAsset(kr.co.chagok.data.AssetEntity(name = "엄마 국민카드", groupName = "카드", kind = "card", owner = "A"))
        sync.sync(h.id, "A", today)
        val mine = db.dao().allAssets().first { it.name == "엄마 국민카드" }
        assertEquals("A", server.doc(h.id, "assets", mine.uid)!!["owner"])
        // 옛 문서(owner 칸 없음)는 가족 공통
        val oid = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        server.push(h.id, "W", "assets", listOf(oid to mapOf("name" to "생활비통장", "groupName" to "은행", "kind" to "bank", "deleted" to false)))
        sync.sync(h.id, "A", today)
        val old = db.dao().allAssets().first { it.uid == oid }
        assertEquals("", old.owner); assertEquals(true, own.mine(old))
    }

    /** 정기지출 누구 것(owner, 0.47.0): 웹 문서 ↔ 안드로이드, 옛 문서는 가족 공통. 그 정기지출이 만든 내역은 그 사람이 쓴 것으로 */
    @Test fun scheduleOwnerRoundTrip() = runBlocking {
        val server = FakeRemote()
        val h = server.createHousehold(FamilyUser("A", "", ""), "우리집", "엄마")
        server.households[h.id] = h.copy(members = h.members + Member("W", "아내", "member"))
        val sync = FamilySync(db, server.as_("A"))
        sync.activate(queueAll = true)
        val today = LocalDate.of(2026, 12, 4)
        val wid = "cccccccccccccccccccccccccccccccc"
        server.push(h.id, "W", "schedules", listOf(wid to mapOf(
            "name" to "아내 보험료", "kind" to 0L, "amount" to 89_000L, "category" to "고정지출 › 보험", "account" to "아내 신한카드", "freq" to "monthly",
            "anchor" to 25L, "nextDate" to "2026-12-25", "mode" to "auto", "enabled" to true, "deleted" to false, "toAccount" to "", "note" to "아내 보험료",
            "counterparty" to "", "fee" to 0L, "startDate" to "2026-01-25", "position" to 1L, "owner" to "W",
        )))
        sync.sync(h.id, "A", today)
        val s = db.dao().allSchedules().first { it.uid == wid }
        assertEquals("W", s.owner)
        assertEquals("W", kr.co.chagok.data.Recur.entryOf(s, LocalDate.of(2026, 12, 25)).createdBy)
        db.dao().saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "엄마 보험료", amount = 70_000, startDate = "2026-01-20", nextDate = "2026-12-20", owner = "A"))
        sync.sync(h.id, "A", today)
        val mine = db.dao().allSchedules().first { it.name == "엄마 보험료" }
        assertEquals("A", server.doc(h.id, "schedules", mine.uid)!!["owner"])
        val oid = "dddddddddddddddddddddddddddddddd"
        server.push(h.id, "W", "schedules", listOf(oid to mapOf("name" to "관리비", "amount" to 180_000L, "freq" to "monthly", "anchor" to 10L, "startDate" to "2026-01-10", "deleted" to false)))
        sync.sync(h.id, "A", today)
        assertEquals("", db.dao().allSchedules().first { it.uid == oid }.owner)
    }
}
