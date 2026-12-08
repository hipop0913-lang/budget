package kr.co.chagok

import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** T12: 손상 백업 · 새 판 백업 · 중간 실패 → 원래 DB 유지, 복원 전 자동 백업 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupSafetyTest {
    private val app get() = RuntimeEnvironment.getApplication() as ChagokApp

    private suspend fun seed() {
        app.db.dao().insertEntries(listOf(
            EntryEntity(kind = Kind.EXPENSE, amount = 9_500, category = "식비", note = "점심", date = "2026-12-03", account = "현금"),
            EntryEntity(kind = Kind.INCOME, amount = 3_200_000, category = "급여", note = "월급", date = "2026-11-25", account = "현금"),
        ))
    }
    private suspend fun snapshot() = app.db.dao().allEntries().map { Triple(it.uid, it.note, it.amount) }.toSet()

    @Test fun brokenOrNewerFileChangesNothing() = runBlocking {
        seed()
        val before = snapshot()
        val good = app.backup.export(app.settings)
        val cases = listOf(
            "{\"format\":\"chagok\",\"version\":1,\"tables\":{\"entries\":[{\"kind\":0", // 잘림
            "{\"hello\":1}",                                                           // 다른 파일
            JSONObject(good).put("version", 99).toString(),                            // 더 새 판
            // 내역 한 줄이 깨짐 (date 없음) → 읽다 실패, 지우기 전에 멈춤
            JSONObject(good).apply { getJSONObject("tables").getJSONArray("entries").put(JSONObject().put("kind", 0).put("amount", 1)) }.toString(),
        )
        for (text in cases) {
            try { app.backup.import(text, app.settings); fail("막아야 함") } catch (_: Exception) {}
            assertEquals(before, snapshot())
        }
        // 미리 보기에서도 막음
        try { app.backup.inspect(cases[0]); fail() } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("손상")) }
        try { app.backup.inspect(cases[2]); fail() } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("새로운")) }
    }

    @Test fun restoreMakesVerifiedSafetyCopyFirst() = runBlocking {
        seed()
        val before = snapshot()
        val other = JSONObject().put("format", "chagok").put("version", 1).put("tables", JSONObject().put("entries", org.json.JSONArray().put(
            JSONObject().put("kind", 0).put("amount", 4_800).put("category", "식비").put("note", "커피").put("date", "2026-12-08").put("account", "현금"))))
        val r = app.backup.import(other.toString(), app.settings)
        assertEquals(1, r.entries)
        assertEquals(listOf("커피"), app.db.dao().allEntries().map { it.note })
        // 복원 전 자료가 앱 안에 남아 있고, 그걸로 되돌리면 원래대로
        val copy = app.backup.safetyCopies().first()
        assertEquals(before.size, app.backup.inspect(copy.readText())["entries"])
        app.backup.import(copy.readText(), app.settings, keepSafetyCopy = false)
        assertEquals(before, snapshot())
        // 현재 건수 (복원 전 비교 화면)
        val now = app.backup.currentCounts()
        assertEquals(before.size, now["entries"]); assertFalse(now.containsKey("cvc"))
    }
}
