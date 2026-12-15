package kr.co.chagok

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.MIGRATION_1_2
import kr.co.chagok.data.MIGRATION_2_3
import kr.co.chagok.data.MIGRATION_3_4
import kr.co.chagok.data.MIGRATIONS
import kr.co.chagok.data.SyncTriggers
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 0.1.x(DB 1판)를 쓰던 폰이 업데이트해도 자료가 그대로이고 자산 종류가 채워지는지 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    @Test fun v1ToV2KeepsDataAndGuessesKinds() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val file = ctx.getDatabasePath("mig-test.db").also { it.parentFile!!.mkdirs(); it.delete() }
        val schema = JSONObject(File("schemas/kr.co.chagok.data.AppDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val ents = schema.getJSONArray("entities")
            for (i in 0 until ents.length()) {
                val e = ents.getJSONObject(i)
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
                val idx = e.optJSONArray("indices")
                if (idx != null) for (j in 0 until idx.length()) db.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO asset_groups(name, isCard, position, archived) VALUES ('현금', 0, 1, 0), ('카드', 1, 2, 0)")
            db.execSQL("INSERT INTO assets(name, groupName, openingBalance, memo, position, hidden, archived) VALUES ('현금','현금',1000,'',1,0,0), ('체크카드','카드',0,'',2,0,0), ('저축통장','현금',50000,'',3,0,0), ('미지정','현금',0,'',4,0,0)")
            db.version = 1
        }
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).addMigrations(*MIGRATIONS).addCallback(SyncTriggers.callback).allowMainThreadQueries().build()
        val assets = room.dao().allAssets().associateBy { it.name }
        assertEquals(AssetKind.CASH, assets.getValue("현금").kind)
        assertEquals(AssetKind.CARD, assets.getValue("체크카드").kind)
        assertEquals(AssetKind.BANK, assets.getValue("저축통장").kind)
        assertEquals(AssetKind.CASH, assets.getValue("미지정").kind)
        assertEquals(50000L, assets.getValue("저축통장").openingBalance)
        assertEquals("", assets.getValue("저축통장").bankName)
        // 2 → 3: 알림 보관함 표가 생기고 비어 있음
        assertEquals(0, room.dao().allInbox().size)
        // 3 → 4: 정기 · 할부 · 즐겨찾기 표
        assertEquals(0, room.dao().allSchedules().size + room.dao().allInstallments().size + room.dao().allFavorites().size)
        room.close()
    }

    /** 0.12.x(DB 4판) → 5판: 자료 그대로, 모든 행에 서로 다른 전역 id, 쓴 사람 칸은 비어 있음, 새 행도 id 가 채워짐 */
    @Test fun v4ToV5AddsGlobalIds() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val file = ctx.getDatabasePath("mig-test-4.db").also { it.parentFile!!.mkdirs(); it.delete() }
        val schema = JSONObject(File("schemas/kr.co.chagok.data.AppDatabase/4.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val ents = schema.getJSONArray("entities")
            for (i in 0 until ents.length()) {
                val e = ents.getJSONObject(i)
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
                val idx = e.optJSONArray("indices")
                if (idx != null) for (j in 0 until idx.length()) db.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO entries(kind, amount, category, note, date, account, toAccount, counterparty, fee, memo, remark, photoUri, time, tags, autoDebit, createdAt) VALUES " +
                "(0, 9800, '식비', '점심', '2026-12-04', '현금', '', '', 0, '', '', '', '', '', 0, 1), (0, 4500, '식비', '커피', '2026-12-04', '현금', '', '', 0, '', '', '', '', '', 0, 2)")
            db.execSQL("INSERT INTO schedules(name, kind, amount, category, account, toAccount, note, counterparty, fee, freq, anchor, startDate, nextDate, mode, enabled, position) VALUES " +
                "('통신비', 0, 55000, '고정지출', '생활비통장', '', '', '', 0, 'monthly', 25, '2026-01-25', '2026-12-25', 'auto', 1, 1)")
            db.execSQL("INSERT INTO notes(month, body) VALUES ('2026-12', '메모')")
            db.version = 4
        }
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).addMigrations(*MIGRATIONS).addCallback(SyncTriggers.callback).allowMainThreadQueries().build()
        val dao = room.dao()
        val entries = dao.allEntries()
        assertEquals(listOf("점심", "커피"), entries.sortedBy { it.createdAt }.map { it.note })
        assertEquals(2, entries.map { it.uid }.toSet().size)
        entries.forEach { assertEquals(32, it.uid.length); assertEquals("", it.createdBy) }
        assertEquals(55000L, dao.allSchedules().single().amount)
        assertEquals(32, dao.allSchedules().single().uid.length)
        assertEquals(32, dao.allNotes().single().uid.length)
        assertEquals(0, dao.outboxSize())
        dao.saveSchedule(dao.allSchedules().single().copy(id = 0, uid = "", name = "보험"))
        assertEquals(2, dao.allSchedules().map { it.uid }.filter { it.length == 32 }.toSet().size)
        room.close()
    }

    /** 5 → 6: 자산에 owner 칸. 기존 자산은 모두 가족 공통("") */
    @Test fun v5ToV6AddsAssetOwner() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val file = ctx.getDatabasePath("mig-test-5.db").also { it.parentFile!!.mkdirs(); it.delete() }
        val schema = JSONObject(File("schemas/kr.co.chagok.data.AppDatabase/5.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val ents = schema.getJSONArray("entities")
            for (i in 0 until ents.length()) {
                val e = ents.getJSONObject(i)
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
                val idx = e.optJSONArray("indices")
                if (idx != null) for (j in 0 until idx.length()) db.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO assets(uid, name, groupName, openingBalance, memo, position, hidden, archived, kind, bankName, color, border, last4, payDay, payAccount) VALUES " +
                "('0123456789abcdef0123456789abcdef', '생활 신용카드', '카드', 0, '', 1, 0, 0, 'card', '현대', 1, 0, '1234', 14, '생활비통장')")
            db.version = 5
        }
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).addMigrations(*MIGRATIONS).addCallback(SyncTriggers.callback).allowMainThreadQueries().build()
        val a = room.dao().allAssets().single()
        assertEquals("생활 신용카드", a.name); assertEquals("1234", a.last4); assertEquals(14, a.payDay); assertEquals("", a.owner)
        room.dao().saveAsset(a.copy(owner = "A"))
        assertEquals("A", room.dao().allAssets().single().owner)
        room.close()
    }

    /** 6 → 7: 정기지출에 owner 칸. 기존 정기지출은 모두 가족 공통("") */
    @Test fun v6ToV7AddsScheduleOwner() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val file = ctx.getDatabasePath("mig-test-6.db").also { it.parentFile!!.mkdirs(); it.delete() }
        val schema = JSONObject(File("schemas/kr.co.chagok.data.AppDatabase/6.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val ents = schema.getJSONArray("entities")
            for (i in 0 until ents.length()) {
                val e = ents.getJSONObject(i)
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
                val idx = e.optJSONArray("indices")
                if (idx != null) for (j in 0 until idx.length()) db.execSQL(idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO schedules(uid, name, kind, amount, category, account, toAccount, note, counterparty, fee, freq, anchor, startDate, nextDate, mode, enabled, position) VALUES " +
                "('0123456789abcdef0123456789abcdef', '보험료', 0, 89000, '고정지출 › 보험', '생활비통장', '', '보험료', '', 0, 'monthly', 25, '2026-01-25', '2026-12-25', 'auto', 1, 1)")
            db.version = 6
        }
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).addMigrations(*MIGRATIONS).addCallback(SyncTriggers.callback).allowMainThreadQueries().build()
        val s = room.dao().allSchedules().single()
        assertEquals("보험료", s.name); assertEquals(89_000L, s.amount); assertEquals(25, s.anchor); assertEquals("", s.owner)
        room.dao().saveSchedule(s.copy(owner = "A"))
        assertEquals("A", room.dao().allSchedules().single().owner)
        room.close()
    }
}
