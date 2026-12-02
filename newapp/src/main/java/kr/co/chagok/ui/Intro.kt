package kr.co.chagok.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kr.co.chagok.ui.theme.LocalAppColors

private val Soft = CubicBezierEasing(0.2f, 0f, 0f, 1f) // 부드럽게 멈춤
private val Out = CubicBezierEasing(0.4f, 0f, 1f, 1f)

/**
 * 시작 모션: 시스템 시작 화면(코랄 + 막대 3개, drawable/splash_bars)에서 그대로 이어진다.
 * 막대가 차례로 살짝 출렁 → 작아지며 위로 · 이름이 떠오름 → 화면이 부드럽게 걷힘.
 * 처음엔 약 1.3초, 다음부터는 0.7초. 휴대폰에서 애니메이션을 끄면 건너뜀.
 */
@Composable
fun Intro(full: Boolean, onDone: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val bars = remember { List(3) { Animatable(0f) } } // 0 = 제자리, 1 = 위로 출렁(최고점)
    val drop = remember { List(3) { Animatable(if (Build.VERSION.SDK_INT < 31 && full) 0f else 1f) } } // 안드로이드 11 이하: 떨어지며 등장
    val group = remember { Animatable(0f) } // 0 → 1: 작아지며 위로
    val word = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) } // 1이면 걷힘

    LaunchedEffect(Unit) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) { onDone(); return@LaunchedEffect }
        coroutineScope {
            if (drop.first().value < 1f) {
                // 아래 막대부터 차례로 떨어져 쌓임
                drop.forEachIndexed { i, a -> launch { delay(i * 90L); a.animateTo(1f, tween(380, easing = Soft)) } }
                delay(2 * 90L + 380)
            } else if (full) {
                // 아래부터 차례로 살짝 출렁
                bars.forEachIndexed { i, a ->
                    launch { delay(i * 80L); a.animateTo(1f, tween(170, easing = FastOutSlowInEasing)); a.animateTo(0f, tween(260, easing = Soft)) }
                }
                delay(260)
            }
            launch { group.animateTo(1f, tween(if (full) 520 else 380, easing = Soft)) }
            launch { delay(if (full) 140L else 60L); word.animateTo(1f, tween(if (full) 420 else 300, easing = Soft)) }
        }
        delay(if (full) 300L else 90L)
        reveal.animateTo(1f, tween(if (full) 380 else 300, easing = Out))
        onDone()
    }

    val px = with(density) { 1.dp.toPx() }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - reveal.value; val s = 1f + 0.08f * reveal.value; scaleX = s; scaleY = s }
            .background(c.pri)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .semantics { contentDescription = "차곡" },
        contentAlignment = Alignment.Center,
    ) {
        // 시스템 시작 화면 아이콘과 같은 240dp 칸, 막대 위치도 같게
        Box(Modifier.size(240.dp).graphicsLayer {
            val g = group.value
            val s = 1f - 0.4f * g
            scaleX = s; scaleY = s
            translationY = -64f * px * g
        }) {
            val widths = listOf(112.dp, 92.dp, 72.dp)
            val tops = listOf(138.dp, 109.dp, 80.dp)
            for (i in 0 until 3) {
                Box(
                    Modifier.offset(x = (240.dp - widths[i]) / 2, y = tops[i]).width(widths[i]).height(22.dp)
                        .graphicsLayer {
                            translationY = (-7f * bars[i].value - 70f * (1f - drop[i].value)) * px
                            alpha = drop[i].value
                        }
                        .clip(RoundedCornerShape(11.dp)).background(Color.White),
                )
            }
        }
        Column(
            Modifier.padding(top = 150.dp).graphicsLayer { alpha = word.value; translationY = 18f * px * (1f - word.value) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("차곡", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
            Text("차곡차곡 쌓이는 가계부", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
