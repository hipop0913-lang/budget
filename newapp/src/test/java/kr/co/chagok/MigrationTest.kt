package kr.co.chagok

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.MIGRATION_1_2
import kr.co.chagok.data.MIGRATION_2_3
import kr.co.chagok.data.MIGRATION_3_4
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
        val room = Room.databaseBuilder(ctx, AppDatabase::class.java, file.absolutePath).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).allowMainThreadQueries().build()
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
}
