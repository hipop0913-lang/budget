package kr.co.chagok

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kr.co.chagok.ui.budget.AmountDialog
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

    private fun v(commas: Boolean, suffix: Boolean, dialog: Boolean) {
        rule.setContent { ChagokTheme("light") {
            val f = @androidx.compose.runtime.Composable {
                androidx.compose.material3.OutlinedTextField("400000", {}, singleLine = true,
                    suffix = if (suffix) ({ androidx.compose.material3.Text("원") }) else null,
                    visualTransformation = if (commas) kr.co.chagok.ui.common.MoneyCommas else androidx.compose.ui.text.input.VisualTransformation.None)
            }
            if (dialog) androidx.compose.material3.AlertDialog({}, confirmButton = {}, text = { f() }) else f()
        } }
        rule.waitForIdle()
    }
    @Test fun a_plainDialog() = v(false, false, true)
    @Test fun b_commasNoDialog() = v(true, false, false)
    @Test fun c_suffixNoDialog() = v(false, true, false)
    @Test fun d_commasSuffix() = v(true, true, false)

    @Test fun amountDialogIdles() {
        rule.setContent { ChagokTheme("light") { AmountDialog("식비 예산", "11월에 쓴 돈", 400_000, {}, {}, {}, autoFocus = false) } }
        rule.waitForIdle()
    }
}
