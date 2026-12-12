package kr.co.chagok.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kr.co.chagok.ui.common.MoaLogo
import kr.co.chagok.ui.theme.Pretendard
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// 장부 저금통 · 웹과 같은 경로와 시간, 그림은 640,1065를 발바닥 중심으로 사용한다.
private const val END = 1970f
private const val TOTAL = 2270f
private val PAPER = Color(0xFFFFFAF3)
private val CORAL = Color(0xFFF25B50)
private val GOLD = Color(0xFFFFC32E)
private val NIGHT_BG = Color(0xFF141416)
private const val S = 0.36f
private const val CXU = 191f; private const val CYU = 50f      // 로고 가운데 (글자 단위)
private fun ux(u: Float) = (u - CXU) * S
private fun uy(v: Float) = (v - CYU) * S
private val DX = ux(MoaLogo.DOT_X); private val DY = uy(MoaLogo.DOT_Y); private val DR = MoaLogo.DOT_R * S

/* 로고를 획 순서대로 그리기 위한 한 줄짜리 선들 (MoaLogo 와 같은 모양) */
private val STROKES = listOf(
    "M0 87V35A22 22 0 0 1 44 35V87", "M44 35A22 22 0 0 1 88 35V87",
    "M173 13A37 37 0 1 0 173 87A37 37 0 1 0 173 13", "M295 13A37 37 0 1 0 295 87A37 37 0 1 0 295 13", "M332 13V87",
).map { PathParser().parsePathString(it).toPath() }
private val STROKE_T = arrayOf(floatArrayOf(0f, 200f), floatArrayOf(110f, 300f), floatArrayOf(80f, 360f), floatArrayOf(160f, 420f), floatArrayOf(320f, 460f))
private val WORD_STROKE = Stroke(MoaLogo.STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)


private val BODY = PathParser().parsePathString("M223 627 Q237 571 273 521 V479 Q273 451 302 451 C430 451 525 490 606 565 Q636 591 665 565 C750 484 847 451 964 451 Q993 451 993 479 V521 C1097 659 1052 852 914 942 L912 1024 Q912 1065 871 1065 H779 Q738 1065 737 1025 L735 980 Q623 998 509 980 L506 1024 Q504 1065 465 1065 H376 Q336 1065 336 1024 L335 942 Q262 894 230 815 H154 Q111 815 111 772 V670 Q111 627 154 627 Z").toPath()
private val TAIL = PathParser().parsePathString("M1015 671 C1152 716 1197 557 1109 574 C1065 583 1100 646 1134 649").toPath()
private val PAGE = PathParser().parsePathString("M0 0 C0 -130 152 -184 309 -175 C352 -173 354 -115 309 -117 Q111 -125 0 0Z").toPath()
private val MEASURE = PathMeasure()
private val SEG = Path()
private fun k(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun eOC(x: Float) = 1f - (1f - x).pow(3)
private fun spring(x: Float) = 1f + 2.25f * (x - 1f).pow(3) + 1.25f * (x - 1f).pow(2)
private fun arc(x: Float) = sin(PI.toFloat() * x)

@Composable
fun Intro(@Suppress("UNUSED_PARAMETER") full: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val dark = kr.co.chagok.ui.theme.LocalAppColors.current.bg.luminance() < 0.5f
    val tag = remember(measurer) {
        measurer.measure("우리 집 가계부", TextStyle(color = PAPER, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard, letterSpacing = 1.sp))
    }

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
            .background(if (dark) NIGHT_BG else CORAL)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                        if (e.changes.any { it.pressed } && time.value < END) scope.launch { time.snapTo(END); time.animateTo(TOTAL, tween(300, easing = LinearEasing)) }
                    }
                }
            }
            .semantics { contentDescription = "moa. 시작 화면" },
    ) { drawIntro(min(time.value, END), tag, if (dark) NIGHT_BG else CORAL) }
}

private fun DrawScope.drawIntro(t: Float, tag: TextLayoutResult, bg: Color) {
    val dp = minOf(density, size.width / 290f, size.height / 350f)
    val cy = size.height * .48f + dp * (64f - 39f * eOC(k(t, 745f, 1040f)))
    withTransform({ translate(size.width / 2f, cy); scale(dp, dp, Offset.Zero) }) {
        val appear = spring(k(t, 0f, 340f))
        val impact = k(t, 825f, 1185f)
        val press = arc(2f * impact) * (1f - impact).pow(2)
        val zoom = .16f * (.76f + .24f * appear)
        withTransform({
            translate(0f, 15f * (1f - appear))
            scale(zoom * (1f + press * .1f), zoom * (1f - press * .18f), Offset.Zero)
            translate(-640f, -1065f)
        }) {
            val paper = PAPER.copy(alpha = eOC(k(t, 0f, 155f)))
            if (t > 145f && t < 890f) {
                val q = k(t, 145f, 445f)
                val y = 420f - 165f * eOC(q) - 48f * arc(q) + 470f * k(t, 590f, 890f).pow(2)
                drawCircle(GOLD, 124f * eOC(q), Offset(640f, y))
            }
            withTransform({ rotate(17f * press - 14f * arc(k(t, 942f, 1130f)), Offset(1020f, 668f)) }) {
                drawPath(TAIL, paper, style = Stroke(43f, cap = StrokeCap.Round))
            }
            drawPath(BODY, paper)
            for (side in -1..1 step 2) {
                val open = spring(k(t, if (side < 0) 55f else 90f, 440f))
                if (open > 0f) withTransform({
                    translate(636f + side * 14f, 530f)
                    scale(side * open, open, Offset.Zero)
                    rotate((open - 1f) * 49f, Offset.Zero)
                }) { drawPath(PAGE, paper) }
            }
            drawLine(bg, Offset(163f, 697f), Offset(163f, 732f), 25f, cap = StrokeCap.Round)
            val wink = k(t, 810f, 865f) - k(t, 1040f, 1110f)
            if (wink == 0f) drawCircle(bg, 29f, Offset(352f, 664f))
            else {
                val eye = Path().apply {
                    moveTo(352f - 32f * wink, 664f + 9f * wink)
                    quadraticBezierTo(352f, 664f - 49f * wink, 352f + 32f * wink, 664f + 9f * wink)
                }
                drawPath(eye, bg, style = Stroke(58f - 33f * wink, cap = StrokeCap.Round))
            }
        }
        val t0 = 935f
        if (t > t0) withTransform({ translate(0f, 47f); scale(S, S, Offset.Zero); translate(-CXU, -CYU) }) {
            STROKES.forEachIndexed { i, p ->
                val f = eOC(k(t, t0 + STROKE_T[i][0], t0 + STROKE_T[i][1]))
                if (f <= 0f) return@forEachIndexed
                if (f >= 1f) { drawPath(p, PAPER, style = WORD_STROKE); return@forEachIndexed }
                MEASURE.setPath(p, false); SEG.reset()
                MEASURE.getSegment(0f, MEASURE.length * f, SEG, true)
                drawPath(SEG, PAPER, style = WORD_STROKE)
            }
        }

        if (t > 1000f) {
            val q = k(t, 1000f, 1410f)
            val x = 78f + (DX - 78f) * q + 28f * arc(q)
            val y = -125f + (DY + 125f) * q * q - 22f * arc(q) - 7f * arc(k(t, 1410f, 1560f))
            drawCircle(GOLD, DR * spring(k(t, 1000f, 1150f)), Offset(x, y + 47f))
        }
    }
    val a = eOC(k(t, 1340f, 1610f))
    if (a > 0f) drawText(tag, topLeft = Offset((size.width - tag.size.width) / 2f,
        cy + (91f + (1f - a) * 7f) * dp - tag.size.height / 2f), alpha = a)
}
