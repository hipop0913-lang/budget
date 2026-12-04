package kr.co.chagok.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/*
 * 시작 화면 (0.20.0, 시안 ⑤ 더하기 빼기): cal. · pic. 처럼 크림 바탕에 검은 글자, 코랄 마침표.
 *  파란 +(수입)와 코랄 −(지출)가 양쪽에서 와서 부딪치고, 반짝 터진 뒤 남은 코랄 점(남은 돈)이
 *  톡 튀어 마침표 자리에 앉으면 b · u · d 가 차례로 튀어나온다.
 *  2.7초 + 사라지기 0.3초. 누르면 바로 끝 장면으로, 휴대폰 애니메이션 끄기면 건너뜀. 소리 없음.
 *  안드로이드 12+ 시스템 시작 화면은 같은 크림 단색(아이콘 없음)이라 그대로 이어짐.
 *
 * 좌표는 BudLogo 와 같은 글자 단위(Inter Bold, 글자 높이 2048 기준). 기준선 y = 0, 위가 음수.
 */

private const val END = 2700f
private const val TOTAL = 3000f
private val CREAM = Color(0xFFF4F1EA)
private val INK = Color(0xFF1C1C1E)
private val CORAL = Color(0xFFF25B50)
private val BLUE = Color(0xFF3E7BFA)

private val EO = CubicBezierEasing(0.2f, 0.8f, 0.3f, 1f)   // 빠르게 와서 부드럽게 멈춤
private val EI = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)   // 천천히 출발해 빨라짐 (떨어질 때)
private val BK = CubicBezierEasing(0.3f, 1.6f, 0.5f, 1f)   // 살짝 넘쳤다 돌아옴
private val OUT = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val INOUT = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** 키 한 점. easing 은 이 점에서 다음 점까지에 쓰임 (CSS 키프레임과 같음) */
private class K(val t: Float, val v: Float, val e: Easing = LinearEasing)

private fun track(t: Float, vararg k: K): Float {
    if (t <= k[0].t) return k[0].v
    for (i in 0 until k.size - 1) {
        val a = k[i]; val b = k[i + 1]
        if (t < b.t) return a.v + (b.v - a.v) * a.e.transform((t - a.t) / (b.t - a.t))
    }
    return k.last().v
}

// 글자 경로 (BudLogo 와 같은 모양을 글자별로 나눔)
private val B = PathParser().parsePathString("M754 19C1012 19 1209 -185 1209 -557C1209 -939 1004 -1132 756 -1132C566 -1132 478 -1019 437 -930H428V-1490H128V0H423V-179H437C479 -89 571 19 754 19ZM662 -222C509 -222 421 -356 421 -558C421 -761 508 -892 662 -892C819 -892 902 -754 902 -558C902 -361 818 -222 662 -222Z").toPath()
private val U = PathParser().parsePathString("M1763.04 14C1933.04 14 2047.04 -74 2110.04 -232L2114.04 0H2398.04V-1118H2097.04V-471C2097.04 -323 2007.04 -237 1880.04 -237C1754.04 -237 1678.04 -320 1678.04 -459V-1118H1378.04V-407C1378.04 -145 1531.04 14 1763.04 14Z").toPath()
private val D = PathParser().parsePathString("M3021.08 19C3203.08 19 3296.08 -89 3337.08 -179H3352.08V0H3647.08V-1490H3347.08V-930H3337.08C3297.08 -1019 3209.08 -1132 3019.08 -1132C2771.08 -1132 2565.08 -939 2565.08 -557C2565.08 -185 2763.08 19 3021.08 19ZM3113.08 -222C2957.08 -222 2873.08 -361 2873.08 -558C2873.08 -754 2955.08 -892 3113.08 -892C3267.08 -892 3353.08 -761 3353.08 -558C3353.08 -356 3266.08 -222 3113.08 -222Z").toPath()
private val LETTERS = listOf(Triple(B, 668f, 1340f), Triple(U, 1888f, 1440f), Triple(D, 3106f, 1540f)) // 경로 · 가운데 x · 튀어나오는 때(ms)

private const val LEFT = 128f; private const val RIGHT = 4249f; private const val TOP = -1490f; private const val BOTTOM = 19f
private const val XC = (LEFT + RIGHT) / 2f        // 글자 묶음 가운데
private const val DOT_X = 4076f; private const val DOT_Y = -153f; private const val DOT_R = 173f
private const val SYM_Y = -560f                   // +, − 가 지나가는 높이 (소문자 가운데쯤)

@Composable
fun Intro(@Suppress("UNUSED_PARAMETER") full: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) { onDone(); return@LaunchedEffect }
        // 눌러서 건너뛰면 이 움직임은 끊기고 새 움직임이 이어받으므로, 끝났는지는 값이 끝까지 갔는지로 본다
        launch { time.animateTo(TOTAL, tween(TOTAL.toInt(), easing = LinearEasing)) }
        snapshotFlow { time.value }.first { it >= TOTAL }
        onDone()
    }

    Canvas(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - ((time.value - END) / (TOTAL - END)).coerceIn(0f, 1f) }
            .background(CREAM)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                        if (e.changes.any { it.pressed } && time.value < END) scope.launch { time.snapTo(END); time.animateTo(TOTAL, tween(300, easing = LinearEasing)) }
                    }
                }
            }
            .semantics { contentDescription = "bud. 시작 화면" },
    ) { drawIntro(time.value) }
}

private fun DrawScope.drawIntro(t: Float) {
    // 글자 높이 64dp (폭 약 175dp), 화면 가운데보다 살짝 위
    val s = 64.dp.toPx() / (BOTTOM - TOP)
    val ox = size.width / 2f - XC * s
    val oy = size.height * 0.46f - (TOP + BOTTOM) / 2f * s
    withTransform({ translate(ox, oy); scale(s, s, Offset.Zero) }) {
        // 1) + (수입) 와 − (지출) 가 양쪽에서 와서 부딪침
        if (t < 800f) {
            val arm = 400f; val w = 250f
            val px = track(t, K(0f, -5440f, EO), K(560f, -576f), K(680f, -128f, EI), K(800f, 0f))
            val rot = track(t, K(0f, -180f, EO), K(560f, 0f))
            val sx = track(t, K(0f, 1f), K(560f, 1f), K(680f, 0.7f, EI), K(800f, 0f))
            val sy = track(t, K(0f, 1f), K(560f, 1f), K(680f, 1.2f, EI), K(800f, 0f))
            withTransform({ translate(XC + px, SYM_Y); scale(sx, sy, Offset.Zero); rotate(rot, Offset.Zero) }) {
                drawLine(BLUE, Offset(-arm, 0f), Offset(arm, 0f), w, StrokeCap.Round)
                drawLine(BLUE, Offset(0f, -arm), Offset(0f, arm), w, StrokeCap.Round)
            }
            withTransform({ translate(XC - px, SYM_Y); scale(sx, sy, Offset.Zero) }) {
                drawLine(CORAL, Offset(-arm, 0f), Offset(arm, 0f), w, StrokeCap.Round)
            }
        }
        // 2) 반짝: 부딪친 자리에서 짧은 선 6개가 퍼짐
        if (t in 760f..1000f) {
            val f = OUT.transform((t - 760f) / 240f)
            val dist = 320f + 768f * f; val len = 320f * (0.3f + 0.7f * f)
            for (i in 0 until 6) {
                val a = Math.toRadians((i * 60 + 30).toDouble())
                val cx = XC + cos(a).toFloat() * dist; val cy = SYM_Y + sin(a).toFloat() * dist
                val dx = cos(a).toFloat() * len / 2f; val dy = sin(a).toFloat() * len / 2f
                drawLine(CORAL.copy(alpha = 1f - f), Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), 96f, StrokeCap.Round)
            }
        }
        // 3) 남은 돈 점: 커졌다가 톡 튀어 마침표 자리에 앉음 (아래쪽을 기준으로 눌렸다 펴짐)
        if (t >= 760f) {
            val x = track(t, K(0f, XC), K(1160f, XC, INOUT), K(1560f, DOT_X))
            val lift = SYM_Y - DOT_Y
            val dy = track(t, K(0f, lift), K(1160f, lift, OUT), K(1360f, lift - 1792f, EI), K(1560f, 0f))
            val grow = track(t, K(0f, 0f), K(760f, 0f, BK), K(1000f, 1.5f), K(1160f, 1.5f, OUT), K(1360f, 1f))
            val sx = grow * track(t, K(0f, 1f), K(1540f, 1f, EO), K(1560f, 1.4f, EO), K(1680f, 0.92f), K(1800f, 1f))
            val sy = grow * track(t, K(0f, 1f), K(1540f, 1f, EO), K(1560f, 0.6f, EO), K(1680f, 1.1f), K(1800f, 1f))
            val bottom = DOT_Y + DOT_R + dy
            withTransform({ scale(sx, sy, Offset(x, bottom)) }) { drawCircle(CORAL, DOT_R, Offset(x, bottom - DOT_R)) }
        }
        // 4) 글자 b · u · d 가 차례로 튀어나옴 (기준선 가운데에서)
        for ((path, cx, t0) in LETTERS) {
            if (t < t0) continue
            val sx = track(t, K(t0, 0f, EO), K(t0 + 140f, 1.18f), K(t0 + 260f, 0.96f), K(t0 + 360f, 1f))
            val sy = track(t, K(t0, 0f, EO), K(t0 + 140f, 0.9f), K(t0 + 260f, 1.04f), K(t0 + 360f, 1f))
            withTransform({ scale(sx, sy, Offset(cx, 0f)) }) { drawPath(path, INK) }
        }
    }
}
