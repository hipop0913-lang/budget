package kr.co.chagok.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 시작 모션 — 기존 차곡 가계부의 "수첩 → 동전 3개 → 반짝 → 이름" 을 부드럽게 다시 만든 것.
 *
 * 기존 앱이 뚝뚝 끊기던 이유
 *  1. 그림을 소프트웨어로 매 프레임 다시 그림(그림자·투명 레이어) → 프레임이 밀림
 *  2. 시스템 시작 화면이 빈 코랄이라 앱이 뜰 때까지 비었다가 수첩이 툭 나타남
 *  3. 동전이 가속으로 떨어지다 딱 멈추고 따로 튕김
 * 바꾼 점
 *  1. 화면 갱신마다 그림만 다시 그림(그래픽 칩), 화면 구성은 다시 만들지 않음
 *  2. 시스템 시작 화면에 같은 수첩(drawable/splash_notebook)을 같은 자리·크기로 → 이어서 시작
 *  3. 동전은 실제 스프링 곡선으로 떨어져 한 번에 자연스럽게 자리 잡음
 *  처음엔 수첩이 화면 가운데(시작 화면과 같은 자리), 이름이 떠오르며 함께 위로 올라감.
 *  화면을 누르면 바로 끝 장면으로. 휴대폰 애니메이션 끄기면 건너뜀.
 */

private const val TOTAL = 2250f
private val BG = Color(0xFFF25B50)
private val BG_HI = Color(0xFFFF6251)
private val BG_EDGE = Color(0xFFF4473B)

private fun p(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - x).pow(3)

/** 감쇠 스프링: 시작 a → 0, 정지 상태에서 출발 (ζ=0.6, ω=19) */
private fun spring(tMs: Float, a: Float): Float {
    if (tMs <= 0f) return a
    val t = tMs / 1000f
    val z = 0.6f; val w = 19f
    val wd = w * sqrt(1 - z * z)
    return a * exp(-z * w * t) * (cos(wd * t) + (z / sqrt(1 - z * z)) * sin(wd * t))
}

@Composable
fun Intro(full: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) { onDone(); return@LaunchedEffect }
        // 두 번째부터도 같은 모션 (짧게 하지 않음). full 은 이전 호환용
        // 화면을 눌러 건너뛰면 이 움직임은 끊기므로(새 움직임이 이어받음), 끝났는지는 값이 끝까지 갔는지로 본다.
        // (예전엔 끊긴 쪽에서 onDone 을 불러서, 건너뛰면 투명한 시작 화면이 남아 모든 터치를 막았음)
        launch { time.animateTo(TOTAL, tween(TOTAL.toInt(), easing = LinearEasing)) }
        snapshotFlow { time.value }.first { it >= TOTAL }
        onDone()
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - p(time.value, 1950f, TOTAL) }
            .drawBehind {
                // 시스템 시작 화면(단색)에서 기존 앱의 은은한 빛 번짐으로 천천히 바뀜
                drawRect(BG)
                drawRect(Brush.radialGradient(listOf(BG_HI, BG, BG_EDGE), center = Offset(size.width * 0.28f, size.height * 0.16f),
                    radius = maxOf(size.width, size.height) * 1.05f), alpha = p(time.value, 0f, 400f))
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                        // 누르면 끝 장면으로 건너뛰기
                        if (e.changes.any { it.pressed } && time.value < 1950f) scope.launch { time.snapTo(1950f); time.animateTo(TOTAL, tween(300, easing = LinearEasing)) }
                    }
                }
            }
            .semantics { contentDescription = "bud. 시작 화면" },
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        // 마지막 자리: 글자까지 묶음 가운데가 화면 46.5% 높이. 처음 자리: 수첩이 화면 정가운데(시스템 시작 화면과 같은 자리)
        val groupH = 184f + 23f + 40f + 10f + 18f
        val artCenterInGroup = 92f - groupH / 2f // 묶음 가운데 기준 수첩 가운데 (dp)
        val finalShift = with(density) { (maxHeight.toPx() * (0.465f - 0.5f)) }
        val startShift = with(density) { (-artCenterInGroup).dp.toPx() }
        Column(
            Modifier.graphicsLayer {
                val m = easeOut(p(time.value, 880f, 1400f))
                translationY = startShift + (finalShift - startShift) * m
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(Modifier.size(184.dp)) { drawArt(time.value) }
            Spacer(Modifier.height(23.dp))
            // 이름: bud. 글자 로고 (마침표는 동전과 같은 금색)
            androidx.compose.foundation.Image(kr.co.chagok.ui.common.BudLogo.vector(Color.White, kr.co.chagok.ui.common.BudLogo.GOLD, 34f), contentDescription = null,
                modifier = Modifier.height(40.dp).padding(top = 3.dp, bottom = 3.dp).graphicsLayer {
                    val e = easeOut(p(time.value, 950f, 1350f)); alpha = e; translationY = 8.dp.toPx() * (1f - e)
                })
            Text("하루하루, 차곡차곡", color = Color(0xFFFFF4EF), fontSize = 12.sp, letterSpacing = 0.5.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp).height(18.dp).graphicsLayer {
                    val e = easeOut(p(time.value, 1130f, 1500f)); alpha = 0.88f * e; translationY = 5.dp.toPx() * (1f - e)
                })
        }
    }
}

// ---------- 그림 (기존 앱과 같은 256 칸 좌표) ----------
private val PAPER = Brush.linearGradient(listOf(Color(0xFFFFFDF6), Color(0xFFFFF0DF)), Offset(57f, 30f), Offset(187f, 204f))
private val EDGE = Brush.linearGradient(listOf(Color(0xFFFFE8D0), Color(0xFFF7CCAD)), Offset(66f, 36f), Offset(66f, 210f))
private val COIN = Brush.linearGradient(0f to Color(0xFFFFDA68), 0.6f to Color(0xFFFFC346), 1f to Color(0xFFF9A825), start = Offset(-36f, 0f), end = Offset(36f, 29f))
private val COIN_TOP = Brush.linearGradient(listOf(Color(0xFFFFF1B5), Color(0xFFFFE388)), Offset(0f, -12f), Offset(0f, 12f))
private val COIN_X = floatArrayOf(181f, 177f, 185f)
private val COIN_Y = floatArrayOf(203f, 182f, 161f)

private val coinBody = Path().apply {
    moveTo(-36f, 0f)
    cubicTo(-36f, -6.6f, -19.9f, -12f, 0f, -12f); cubicTo(19.9f, -12f, 36f, -6.6f, 36f, 0f)
    lineTo(36f, 17f)
    cubicTo(36f, 23.6f, 19.9f, 29f, 0f, 29f); cubicTo(-19.9f, 29f, -36f, 23.6f, -36f, 17f)
    close()
}

private fun star(cx: Float, cy: Float, r: Float, k: Float) = Path().apply {
    moveTo(cx, cy - r); lineTo(cx + k, cy - k); lineTo(cx + r, cy); lineTo(cx + k, cy + k)
    lineTo(cx, cy + r); lineTo(cx - k, cy + k); lineTo(cx - r, cy); lineTo(cx - k, cy - k); close()
}
private val sparkL = star(225f, 139f, 10f, 3f)
private val sparkS = star(207f, 118.5f, 6f, 1.5f)

private fun DrawScope.drawArt(t: Float) {
    val u = size.width / 256f
    scale(u, u, pivot = Offset.Zero) {
        // 수첩: 처음부터 보임 (시작 화면과 이어짐), 그림자만 살짝 나타남
        val sh = p(t, 0f, 260f)
        for (i in 0..2) drawRoundRect(Color.Black.copy(alpha = 0.07f * sh), Offset(57f - i, 30f + 6f + i * 2f), Size(130f + 2f * i, 174f + 2f * i), CornerRadius(21f + i))
        drawRoundRect(EDGE, Offset(66f, 36f), Size(129f, 174f), CornerRadius(21f))
        drawRoundRect(PAPER, Offset(57f, 30f), Size(130f, 174f), CornerRadius(21f))
        drawLine(Color(0xFFF6B8A3), Offset(95f, 51f), Offset(95f, 184f), 4f, StrokeCap.Round)
        val ink = Color(0xFFF5B8A5)
        drawLine(ink, Offset(111f, 66f), Offset(165f, 66f), 5f, StrokeCap.Round)
        drawLine(ink, Offset(111f, 94f), Offset(165f, 94f), 5f, StrokeCap.Round)
        drawLine(ink, Offset(111f, 122f), Offset(149f, 122f), 5f, StrokeCap.Round)
        drawLine(ink, Offset(111f, 150f), Offset(142f, 150f), 5f, StrokeCap.Round)
        for (y in listOf(65f, 111f, 157f)) {
            drawCircle(Color(0xFFC66D52), 10f, Offset(70f, y))
            drawRoundRect(Color(0xFFFFF9ED), Offset(40f, y - 6f), Size(31f, 11f), CornerRadius(5.5f))
            drawRoundRect(Color(0xFFFFFDF7), Offset(40f, y - 6f), Size(31f, 11f), CornerRadius(5.5f), style = Stroke(1.5f))
        }
        // 동전 3개: 차례로 스프링으로 떨어져 쌓임
        for (i in 0..2) {
            val start = 140f + i * 280f
            if (t < start) continue
            val a = p(t, start, start + 90f)
            val dy = spring(t - start, -105f)
            translate(COIN_X[i], COIN_Y[i] + dy) { drawCoin(a) }
        }
        // 반짝
        val sp = p(t, 1050f, 1220f) * (1f - p(t, 1420f, 1620f))
        if (sp > 0f) {
            val s = 0.65f + 0.35f * easeOut(sp)
            withTransform({ scale(s, s, Offset(218f, 130f)) }) {
                drawPath(sparkL, Color(0xFFFFF3C8).copy(alpha = sp))
                drawPath(sparkS, Color(0xFFFFF3C8).copy(alpha = 0.8f * sp))
            }
        }
    }
}

private fun DrawScope.drawCoin(alpha: Float) {
    drawPath(coinBody, COIN, alpha = alpha)
    drawOval(COIN_TOP, Offset(-36f, -12f), Size(72f, 24f), alpha = alpha)
    drawOval(Color(0xFFFFD058), Offset(-36f, -12f), Size(72f, 24f), alpha = alpha, style = Stroke(3f))
    drawArc(Color(0x99ED9E21), 0f, 180f, false, Offset(-34f, 5f), Size(68f, 22f), alpha = alpha, style = Stroke(1.7f, cap = StrokeCap.Round))
    val ridge = Color(0xB3FFE07A)
    for ((x, y0, y1) in listOf(Triple(-26f, 7f, 15f), Triple(-18f, 10f, 19f), Triple(-8f, 12f, 21f), Triple(3f, 12f, 21f), Triple(15f, 10f, 19f), Triple(26f, 7f, 15f))) {
        drawLine(ridge, Offset(x, y0), Offset(x, y1), 1.2f, StrokeCap.Round, alpha = alpha)
    }
}

