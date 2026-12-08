package kr.co.chagok

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kr.co.chagok.ui.lock.LockScreen
import kr.co.chagok.ui.theme.ChagokTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** 잠금 화면 (L-1). 본인 확인 창은 기기에서만 떠서 화면만 그린다 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class LockShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun lock() {
        rule.setContent { ChagokTheme("light") { LockScreen(onUnlock = {}, onLeave = {}, auto = false) } }
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val w = root.resources.displayMetrics.widthPixels; val h = root.resources.displayMetrics.heightPixels
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        val dir = File(System.getProperty("shot.dir")!!).also { it.mkdirs() }
        FileOutputStream(File(dir, "lock.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
