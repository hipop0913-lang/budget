package kr.co.chagok

import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Periods
import kr.co.chagok.data.Receipts
import kr.co.chagok.ui.home.WeekCalc
import kr.co.chagok.ui.home.shortWon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** 영수증 사진 (②) · 주간 보기 (⑤) */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PhotoWeekTest {
    private fun e(date: String, amount: Long, kind: Int = Kind.EXPENSE, photo: String = "") =
        EntryEntity(kind = kind, amount = amount, category = if (kind == Kind.TRANSFER) "" else "식비", date = date, account = "현금", photoUri = photo)

    @Test fun weekStats() {
        val p = Periods(1, 0) // 일요일 시작
        val list = listOf(e("2026-11-08", 54_320), e("2026-11-09", 8_000), e("2026-11-09", 12_400), e("2026-11-12", 38_000),
            e("2026-11-10", 3_000_000, Kind.INCOME), e("2026-11-05", 72_000), e("2026-11-01", 9_500), e("2026-11-15", 1_000))
        val s = WeekCalc.stats(list, p, LocalDate.of(2026, 11, 11))
        assertEquals(LocalDate.of(2026, 11, 8), s.start)
        assertEquals(LocalDate.of(2026, 11, 14), s.end)
        assertEquals(112_720L, s.expense)
        assertEquals(3_000_000L, s.income)
        assertEquals(20_400L, s.days[1].expense)
        assertEquals(81_500L, s.lastExpense)
        assertEquals(54_320L, s.max)
        assertEquals("지난주보다 31,220원 더 썼어요", WeekCalc.compare(s))
        assertEquals("11월 2주", WeekCalc.label(s.start))
        assertEquals("11.8 ~ 11.14", WeekCalc.range(s))
        // 하루 평균: 이번 주면 오늘까지, 지난 주면 7일
        assertEquals(112_720L / 4, s.average(LocalDate.of(2026, 11, 11)))
        assertEquals(112_720L / 7, s.average(LocalDate.of(2026, 12, 1)))
        assertEquals(0L, s.average(LocalDate.of(2026, 11, 1)))
        // 월요일 시작이면 주가 달라짐
        val m = WeekCalc.stats(list, Periods(1, 1), LocalDate.of(2026, 11, 8))
        assertEquals(LocalDate.of(2026, 11, 2), m.start)
        // 달이 걸친 주: 가운데 날(목)이 속한 달
        assertEquals("12월 1주", WeekCalc.label(LocalDate.of(2026, 11, 29)))
        assertEquals("11월 4주", WeekCalc.label(LocalDate.of(2026, 11, 22)))
        assertEquals("12월 5주", WeekCalc.label(LocalDate.of(2026, 12, 27)))
        assertEquals("1월 1주", WeekCalc.label(LocalDate.of(2027, 1, 3)))
        assertEquals("지난주보다 1,000원 덜 썼어요", WeekCalc.compare(s.copy(lastExpense = s.expense + 1_000)))
        assertEquals("12.3만", shortWon(123_400)); assertEquals("5만", shortWon(50_000)); assertEquals("9,800", shortWon(9_800))
    }

    @Test fun highDays() {
        val s = LocalDate.of(2026, 11, 1); val en = LocalDate.of(2026, 11, 30)
        // 예산이 있으면 하루 예산 (2,000,000 ÷ 30)
        assertEquals(66_666L, kr.co.chagok.ui.home.HighDays.threshold(300_000, 2_000_000, s, en, LocalDate.of(2026, 11, 10)))
        // 없으면 지금까지 하루 평균의 1.5배: 300,000 ÷ 10일 × 1.5
        assertEquals(45_000L, kr.co.chagok.ui.home.HighDays.threshold(300_000, 0, s, en, LocalDate.of(2026, 11, 10)))
        // 지난 달은 기간 전체 평균
        assertEquals(15_000L, kr.co.chagok.ui.home.HighDays.threshold(300_000, 0, s, en, LocalDate.of(2026, 12, 4)))
        assertEquals(0L, kr.co.chagok.ui.home.HighDays.threshold(0, 0, s, en, LocalDate.of(2026, 11, 10)))
        val list = listOf(e("2026-11-02", 40_000), e("2026-11-02", 30_000), e("2026-11-03", 66_000), e("2026-11-04", 3_000_000, Kind.INCOME))
        assertEquals(mapOf("2026-11-02" to 70_000L), kr.co.chagok.ui.home.HighDays.of(list, 66_666))
        assertEquals(emptyMap<String, Long>(), kr.co.chagok.ui.home.HighDays.of(list, 0))
    }

    @Test fun photoRefs() {
        val a = "receipt:0f8fad5b-d9cb-469f-a165-70867728950e.jpg"
        val legacy = "content://kr.co.pocketledger.receipts/abc.jpg"
        assertEquals(listOf(a, legacy), Receipts.list("$a\n\n $legacy \n"))
        assertEquals("$a\n$legacy", Receipts.join(listOf(a, legacy)))
        assertEquals("0f8fad5b-d9cb-469f-a165-70867728950e.jpg", Receipts.nameOf(a))
        assertNull(Receipts.nameOf(legacy))
        assertNull(Receipts.nameOf("receipt:../../databases/x.jpg")) // 폴더 밖은 안 됨
        assertTrue(Receipts.isLegacy(legacy)); assertFalse(Receipts.isLegacy(a))
        assertEquals(1, Receipts.sample(1500, 1000, 1600))
        assertEquals(2, Receipts.sample(4000, 3000, 1600))
        assertEquals(4, Receipts.sample(8000, 6000, 1600))
    }

    @Test fun cleanupKeepsUsedAndFresh() {
        val ctx = RuntimeEnvironment.getApplication()
        val dir = Receipts.dir(ctx)
        dir.listFiles()?.forEach { it.delete() }
        val used = File(dir, "00000000-0000-0000-0000-000000000001.jpg").apply { writeBytes(byteArrayOf(1)); setLastModified(0) }
        val old = File(dir, "00000000-0000-0000-0000-000000000002.jpg").apply { writeBytes(byteArrayOf(1)); setLastModified(0) }
        val fresh = File(dir, "00000000-0000-0000-0000-000000000003.jpg").apply { writeBytes(byteArrayOf(1)) }
        val refs = Receipts.referenced(listOf(e("2026-11-08", 1, photo = "receipt:${used.name}\ncontent://kr.co.pocketledger.receipts/x.jpg")))
        assertEquals(setOf(used.name), refs)
        assertEquals(1, Receipts.cleanup(ctx, refs))
        assertTrue(used.exists()); assertFalse(old.exists()); assertTrue(fresh.exists())
    }

    @Test fun importShrinksAndRotates() {
        val ctx = RuntimeEnvironment.getApplication()
        val src = File(ctx.cacheDir, "big.jpg")
        val bmp = android.graphics.Bitmap.createBitmap(400, 200, android.graphics.Bitmap.Config.ARGB_8888)
        src.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        android.media.ExifInterface(src.path).apply { setAttribute(android.media.ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
        val ref = Receipts.import(ctx, android.net.Uri.fromFile(src))
        assertTrue(ref.startsWith(Receipts.PREFIX))
        assertTrue(Receipts.file(ctx, ref)!!.exists())
    }

    @Test fun backupCarriesPhotos() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val dao = app.db.dao()
        Receipts.dir(app).listFiles()?.forEach { it.delete() }
        dao.clearEntries() // 다른 시험이 남긴 내역 지움
        val name = "11111111-2222-3333-4444-555555555555.jpg"
        File(Receipts.dir(app), name).writeBytes(byteArrayOf(9, 8, 7, 6))
        File(Receipts.dir(app), "99999999-2222-3333-4444-555555555555.jpg").writeBytes(byteArrayOf(1)) // 안 쓰는 사진은 안 넣음
        dao.insertEntries(listOf(e("2026-11-08", 5_000, photo = "receipt:$name")))
        app.settings.backupPhotos = true
        val json = app.backup.export(app.settings)
        assertEquals(1, org.json.JSONObject(json).getJSONObject("tables").getJSONArray("receipts").length())
        Receipts.dir(app).listFiles()?.forEach { it.delete() }
        app.backup.import(json, app.settings)
        assertTrue(File(Receipts.dir(app), name).readBytes().contentEquals(byteArrayOf(9, 8, 7, 6)))
        assertEquals("receipt:$name", dao.allEntries().single().photoUri)
        app.settings.backupPhotos = false
        assertFalse(org.json.JSONObject(app.backup.export(app.settings)).getJSONObject("tables").has("receipts"))
        app.settings.backupPhotos = true
    }
}
