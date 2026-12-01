package kr.co.chagok

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** 기기 없이 새 앱 화면을 PNG로 저장 (예시 백업을 불러온 상태) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val dir = File(System.getProperty("shot.dir")!!).also { it.mkdirs() }

    private fun seed() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.backup.import(File(dir.parentFile, "legacy-sample.json").readText(), app.settings)
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val w = root.resources.displayMetrics.widthPixels
        val h = root.resources.displayMetrics.heightPixels
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun flow(prefix: String) {
        seed()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        // 예시 자료가 2026년 11월이라 그 달로 이동
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        shot("$prefix-list")
        rule.runOnIdle { vm.setTab(1); vm.select(java.time.LocalDate.of(2026, 11, 8)) }
        shot("$prefix-calendar")
        rule.runOnIdle { vm.setTab(3) }
        shot("$prefix-settlement")
        rule.onNodeWithContentDescription("내역 추가").performClick()
        shot("$prefix-editor")
        rule.onNodeWithContentDescription("일시").performClick()
        shotDialog("$prefix-datepicker")
    }

    /** 대화상자는 별도 창이라 그 창을 그린다 */
    private fun shotDialog(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        val wmg = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val list = Class.forName("android.view.WindowManagerGlobal").getDeclaredField("mViews").apply { isAccessible = true }.get(wmg) as List<android.view.View>
        val root = list.last()
        val w = rule.activity.resources.displayMetrics.widthPixels
        val h = rule.activity.resources.displayMetrics.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF555555.toInt())
        canvas.save()
        canvas.translate(((w - root.width) / 2).toFloat(), ((h - root.height) / 2).toFloat())
        root.draw(canvas)
        canvas.restore()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun light() = flow("light")

    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun dark() = flow("dark")
}
