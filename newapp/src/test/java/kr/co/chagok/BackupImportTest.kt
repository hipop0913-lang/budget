package kr.co.chagok

import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 기존 앱이 실제로 만든 백업(:app LegacyBackupSampleTest)을 새 앱이 그대로 읽는지 확인 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupImportTest {
    private val root = File(System.getProperty("shot.dir")!!).parentFile!!

    @Test
    fun importsLegacyBackupWithSameTotals() = runBlocking {
        val sample = File(root, "legacy-sample.json")
        val (count, expense, income) = File(root, "legacy-sample-totals.txt").readText().split(",").map { it.trim().toLong() }
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val r = app.backup.import(sample.readText(), app.settings)
        val entries = app.db.dao().allEntries()
        assertEquals(count.toInt(), r.entries)
        assertEquals(count.toInt(), entries.size)
        assertEquals(expense, entries.sumOf { it.expenseAmount })
        assertEquals(income, entries.sumOf { it.incomeAmount })
        val transfer = entries.single { it.kind == Kind.TRANSFER }
        assertEquals("저축통장", transfer.toAccount)
        assertEquals(500L, transfer.fee)
        assertEquals("", transfer.category)
        assertEquals("12:30", entries.single { it.note == "장보기" }.time)
        assertEquals("메모 예시", entries.single { it.note == "장보기" }.memo)
        assertEquals(2, app.db.dao().allBudgets().size)
        assertTrue(app.db.dao().allCategories().any { it.name == "식비 › 점심식대" && !it.income })
        assertTrue(app.backup.legacyFile().exists())

        // 새 앱 백업 → 다시 불러와도 똑같은지
        val exported = app.backup.export(app.settings)
        app.backup.import(exported, app.settings)
        val again = app.db.dao().allEntries()
        assertEquals(entries.size, again.size)
        assertEquals(entries.sumOf { it.expenseAmount }, again.sumOf { it.expenseAmount })
        assertEquals(entries.map { it.copy(id = 0, createdAt = 0) }.toSet(), again.map { it.copy(id = 0, createdAt = 0) }.toSet())
        assertTrue(app.backup.legacyFile().exists())
    }
}
