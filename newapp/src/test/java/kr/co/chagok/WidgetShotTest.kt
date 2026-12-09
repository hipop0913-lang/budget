package kr.co.chagok

import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import kotlinx.coroutines.runBlocking
import kr.co.chagok.remind.Reminder
import kr.co.chagok.widget.WidgetSnapshot
import kr.co.chagok.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.YearMonth

/** 홈 화면 위젯 그림 · 기록 알림 · 위젯 "바로 입력" */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class WidgetShotTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val dir = File(System.getProperty("shot.dir")!!).also { it.mkdirs() }
    private val app get() = RuntimeEnvironment.getApplication() as ChagokApp

    /** RemoteViews 를 실제 뷰로 펼쳐서 PNG 로 (홈 화면 배경 위) */
    private fun draw(name: String, views: android.widget.RemoteViews, wDp: Int, hDp: Int) {
        val ctx = RuntimeEnvironment.getApplication()
        val d = ctx.resources.displayMetrics.density
        val frame = FrameLayout(ctx)
        val v = views.apply(ctx, frame)
        val pad = (16 * d).toInt()
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF9AA3C8.toInt())
        canvas.translate(pad.toFloat(), pad.toFloat())
        v.draw(canvas)
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val sample = WidgetSnapshot(YearMonth.of(2026, 12), 1_284_500, 2_000_000, 14_300, 29_800)

    @Test fun widgets() {
        val ctx = RuntimeEnvironment.getApplication()
        draw("widget-summary", Widgets.summaryViews(ctx, sample), 340, 120)
        draw("widget-summary-locked", Widgets.summaryViews(ctx, sample.copy(hidden = true)), 340, 120)
        draw("widget-quick", Widgets.quickViews(ctx, sample), 160, 160)
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun widgetsDark() {
        val ctx = RuntimeEnvironment.getApplication()
        draw("widget-summary-dark", Widgets.summaryViews(ctx, sample), 340, 120)
        draw("widget-quick-dark", Widgets.quickViews(ctx, sample), 160, 160)
    }

    @Test fun reminderPosts() {
        Reminder.post(app, Reminder.text(0, 2))
        val nm = app.getSystemService(NotificationManager::class.java)
        val n = shadowOf(nm).allNotifications.single()
        assertEquals("오늘 기록 아직 없어요", n.extras.getString("android.title"))
        assertEquals("확인할 거래 알림 2건 · 눌러서 입력", n.extras.getString("android.text"))
        assertEquals(listOf("입력하기", "오늘은 안 씀"), n.actions.map { it.title.toString() })
        assertEquals(Reminder.CHANNEL, n.channelId)
    }

    /** 위젯 · 알림의 "바로 입력"으로 열면 입력 화면 */
    @Test fun quickAddOpensEditor() {
        runBlocking { app.backup.import(File(dir.parentFile, "legacy-sample.json").readText(), app.settings) }
        app.settings.introSeen = true
        val intent = Intent(app, MainActivity::class.java).setAction(Widgets.ACTION_NEW)
        ActivityScenario.launch<MainActivity>(intent).use {
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(3000)
            rule.waitForIdle()
            rule.onNodeWithContentDescription("입력 닫기").assertExists()
        }
    }
}
