package kr.co.chagok

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 자산 삭제: 옮기고 삭제 / 내역도 함께 삭제가 다른 자산 내역을 건드리지 않는지 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssetDeleteTest {
    private val root = File(System.getProperty("shot.dir")!!).parentFile!!

    @Test fun deleteWithEntriesOnlyRemovesThatAsset() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.backup.import(File(root, "legacy-sample.json").readText(), app.settings)
        val dao = app.db.dao()
        val before = dao.allEntries()
        val mine = before.filter { it.account == "저축통장" || it.toAccount == "저축통장" }
        assertTrue(mine.isNotEmpty())
        assertEquals(mine.size, dao.entriesUsingAsset("저축통장"))
        assertEquals(mine.size, dao.deleteEntriesOfAsset("저축통장"))
        val after = dao.allEntries()
        assertEquals(before.size - mine.size, after.size)
        assertTrue(after.none { it.account == "저축통장" || it.toAccount == "저축통장" })
        assertEquals(before.filter { it !in mine }.map { it.id }.toSet(), after.map { it.id }.toSet())
    }

    @Test fun moveThenDeleteKeepsEveryEntry() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.backup.import(File(root, "legacy-sample.json").readText(), app.settings)
        val dao = app.db.dao()
        val before = dao.allEntries()
        dao.moveAccount("체크카드", "현금"); dao.moveToAccount("체크카드", "현금")
        dao.deleteAsset(dao.allAssets().single { it.name == "체크카드" })
        val after = dao.allEntries()
        assertEquals(before.size, after.size)
        assertEquals(before.sumOf { it.amount }, after.sumOf { it.amount })
        assertTrue(after.none { it.account == "체크카드" })
    }
}
