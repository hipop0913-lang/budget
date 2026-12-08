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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * 시작 화면 (0.31.0, moa. "소용돌이").
 *  크림 바탕 위로 색색의 점 수백 개가 사방에서 빨려 들어와 o 자리에서 빙글빙글 돌다가,
 *  o 에 가까운 것부터 풀려나 m · o · a 글자 자리에 하나씩 내려앉는다. 점들이 먹색으로 물들어 하나의 글자로 녹고,
 *  바깥 궤도를 돌던 코랄 점이 마지막에 빠져나와 마침표 자리에 통 튄다. 아래에 "우리 집 가계부".
 *  약 2.1초 + 머무름 + 사라지기 0.3초. 누르면 바로 끝 장면으로, 휴대폰 애니메이션 끄기면 건너뜀. 소리 없음.
 *  안드로이드 12+ 시스템 시작 화면은 같은 크림 단색(아이콘 없음)이라 그대로 이어짐.
 *
 * 좌표는 dp, 원점은 로고 가운데. 로고 폭 204dp (MoaLogo 글자 단위 1 = 0.5dp).
 */

private const val END = 2300f
private const val TOTAL = 2600f
private val CREAM = Color(0xFFF4F1EA)
private val INK = Color(0xFF1C1C1E)
private val CORAL = Color(0xFFF25B50)
private val GOLD = Color(0xFFFFC346)
private val MINT = Color(0xFF65BA9A)
private val SMOKE = Color(0xFF2E2E33)
private val TAG = Color(0xFF9A9184)
private val PAL = arrayOf(CORAL, GOLD, MINT, CORAL, GOLD, SMOKE)
private const val TAU = (PI * 2).toFloat()

private const val S = 0.5f                                    // 글자 단위 → dp
private const val CXU = 191f; private const val CYU = 50f      // 로고 가운데 (글자 단위)
private fun ux(u: Float) = (u - CXU) * S
private fun uy(v: Float) = (v - CYU) * S
private val OCX = ux(MoaLogo.O_X); private val OCY = uy(MoaLogo.O_Y)
private val OR = MoaLogo.O_R * S
private val DX = ux(MoaLogo.DOT_X); private val DY = uy(MoaLogo.DOT_Y); private val DR = MoaLogo.DOT_R * S
private const val LAND = 2.15f                                // 내려앉은 점 반지름

private val WORD = PathParser().parsePathString(MoaLogo.M + MoaLogo.O + MoaLogo.A).toPath()
private val WORD_STROKE = Stroke(MoaLogo.STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun cl(x: Float) = x.coerceIn(0f, 1f)
private fun k(t: Float, a: Float, b: Float) = cl((t - a) / (b - a))
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun eOC(x: Float) = 1f - (1f - x).pow(3)
private fun eIQ(x: Float) = x * x
private fun eIOC(x: Float) = if (x < .5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
private fun eIOS(x: Float) = -(cos(PI.toFloat() * x) - 1f) / 2f
private fun eOB(x: Float, s: Float = 1.7f) = if (x <= 0f) 0f else if (x >= 1f) 1f else 1f + (s + 1f) * (x - 1f).pow(3) + s * (x - 1f).pow(2)

/** 점 하나: 도착 자리(tx, ty) · 소용돌이 궤도 · 나타나는 때 · 풀려나는 때 */
private class Dot(
    val tx: Float, val ty: Float, val th0: Float, val r0: Float, val w: Float, val r1: Float,
    val d: Float, val size: Float, val col: Color, val t2: Float,
)

/** 글자 단위 (u, v) 가 로고 선 안쪽인지 (선 가운데에서 반 굵기 이내) */
private fun inside(u: Float, v: Float): Boolean {
    val h = 12.6f
    for (x in floatArrayOf(0f, 44f, 88f)) if (hypot(u - x, v - v.coerceIn(35f, 87f)) <= h) return true
    if (hypot(u - 332f, v - v.coerceIn(13f, 87f)) <= h) return true
    for (cx in floatArrayOf(22f, 66f)) if (v <= 35f && abs(hypot(u - cx, v - 35f) - 22f) <= h) return true
    for (cx in floatArrayOf(MoaLogo.O_X, 295f)) if (abs(hypot(u - cx, v - MoaLogo.O_Y) - MoaLogo.O_R) <= h) return true
    return false
}

/** 로고 면을 벌집 격자(7.6 간격)로 나눈 자리마다 점 하나 (약 400개). 시드가 같아 매번 같은 움직임 */
private val DOTS: List<Dot> by lazy {
    val rnd = Random(21)
    val out = ArrayList<Dot>()
    val step = 7.6f
    var row = 0; var y = 2f
    while (y < 140f) {
        var x = 2f + if (row % 2 == 1) step / 2f else 0f
        while (x < 470f) {
            val u = x - 25f; val v = y - 20f
            if (inside(u, v)) {
                val tx = ux(u); val ty = uy(v)
                out += Dot(
                    tx, ty, th0 = rnd.nextFloat() * TAU, r0 = 220f + rnd.nextFloat() * 260f, w = 4.2f + rnd.nextFloat() * 2.4f,
                    r1 = OR + (rnd.nextFloat() - .5f) * 18f, d = rnd.nextFloat() * 300f, size = 1.6f + rnd.nextFloat() * 2.8f,
                    col = PAL[min(PAL.size - 1, (rnd.nextFloat() * PAL.size).toInt())],
                    t2 = 860f + hypot(tx - OCX, ty - OCY) * 2.3f + rnd.nextFloat() * 110f,
                )
            }
            x += step
        }
        y += step * .866f; row++
    }
    out
}

/** 소용돌이 궤도 위 자리 → o[0], o[1], 각도 o[2]. 안쪽으로 들어올수록 빨리 돈다 */
private fun vortex(th0: Float, r0: Float, w: Float, r1: Float, d: Float, t: Float, o: FloatArray) {
    val inf = eIOC(k(t, d, 760f + d * .4f))
    val th = th0 + w * max(0f, t) / 1000f * (1f + 1.2f * inf)
    val r = lerp(r0, r1, inf)
    o[0] = OCX + cos(th) * r; o[1] = OCY + sin(th) * r * .9f; o[2] = th
}

private fun bez(ax: Float, ay: Float, cx: Float, cy: Float, bx: Float, by: Float, e: Float, o: FloatArray) {
    val a = (1 - e) * (1 - e); val b = 2 * (1 - e) * e; val c = e * e
    o[0] = a * ax + b * cx + c * bx; o[1] = a * ay + b * cy + c * by
}

/** 점의 t 시점 자리: 궤도를 돌다 t2 부터 0.44초 동안 궤도 방향으로 빠져나와 제자리로 */
private fun place(p: Dot, t: Float, o: FloatArray) {
    val q = k(t, p.t2, p.t2 + 440f)
    vortex(p.th0, p.r0, p.w, p.r1, p.d, if (q <= 0f) t else p.t2, o)
    if (q <= 0f) return
    val fx = o[0]; val fy = o[1]; val th = o[2]
    bez(fx, fy, fx - sin(th) * 34f, fy + cos(th) * 34f, p.tx, p.ty, eOC(q), o)
}

// 마침표: 바깥 궤도를 돌다 1.42초에 빠져나와 1.7초에 내려앉음
private const val P_TH0 = 1.2f; private const val P_R0 = 300f; private const val P_W = 3.6f
private val P_R1 = OR + 26f

private fun dotPlace(t: Float, o: FloatArray) {
    val pq = k(t, 1420f, 1700f)
    vortex(P_TH0, P_R0, P_W, P_R1, 0f, if (pq <= 0f) t else 1420f, o)
    if (pq <= 0f) return
    val fx = o[0]; val fy = o[1]
    bez(fx, fy, lerp(fx, DX, .6f), min(fy, DY) - 90f, DX, DY, eIQ(pq), o)
}

@Composable
fun Intro(@Suppress("UNUSED_PARAMETER") full: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val tag = remember(measurer) {
        measurer.measure("우리 집 가계부", TextStyle(color = TAG, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard, letterSpacing = 1.sp))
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
            .semantics { contentDescription = "moa. 시작 화면" },
    ) { drawIntro(min(time.value, END), tag) }
}

private fun DrawScope.drawIntro(t: Float, tag: TextLayoutResult) {
    val cy = size.height * .475f
    val o = FloatArray(3)
    val dp = density
    withTransform({ translate(size.width / 2f, cy); scale(dp, dp, Offset.Zero) }) {
        // 1) 점들: 나타나서 → 소용돌이 → 글자 자리로. 날아가는 동안은 짧은 잔상
        val m = k(t, 1520f, 1780f)
        for (p in DOTS) {
            val pop = eOB(k(t, p.d * .6f, p.d * .6f + 260f))
            if (pop <= 0f) continue
            val q = k(t, p.t2, p.t2 + 440f)
            val r = lerp(p.size, LAND, eOC(q)) * pop * (1f + m * .5f)
            val col = lerp(p.col, INK, k(q, .55f, 1f))
            if (q < 1f && m <= 0f) {
                if (t >= 36f) { place(p, t - 36f, o); drawCircle(col, r * .8f, Offset(o[0], o[1]), alpha = .12f) }
                if (t >= 18f) { place(p, t - 18f, o); drawCircle(col, r * .8f, Offset(o[0], o[1]), alpha = .26f) }
            }
            if (m >= 1f) continue
            place(p, t, o)
            drawCircle(col, r, Offset(o[0], o[1]), alpha = 1f - m)
        }
        // 2) 점들이 녹아 하나의 글자로
        val solid = eIOS(m)
        if (solid > 0f) withTransform({ scale(S, S, Offset.Zero); translate(-CXU, -CYU) }) { drawPath(WORD, INK, alpha = solid, style = WORD_STROKE) }
        // 3) 코랄 마침표: 바깥 궤도 → 빠져나와 → 통 튀며 앉음 (아래쪽 기준으로 눌렸다 펴짐)
        if (t > 80f) {
            val pop = eOB(k(t, 80f, 360f))
            if (t < 1700f) {
                if (t < 1420f) {
                    dotPlace(t - 36f, o); drawCircle(CORAL, DR * pop * .8f, Offset(o[0], o[1]), alpha = .12f)
                    dotPlace(t - 18f, o); drawCircle(CORAL, DR * pop * .8f, Offset(o[0], o[1]), alpha = .26f)
                }
                dotPlace(t, o); drawCircle(CORAL, DR * pop, Offset(o[0], o[1]))
            } else {
                val d = (t - 1700f) / 1000f
                val b = abs(sin(d * PI.toFloat() / .15f)) * 9f * exp(-d * 13f)
                val sq = exp(-(t - 1700f) / 50f) * .45f
                withTransform({ scale(1f + sq, 1f - sq * .75f, Offset(DX, DY - b + DR)) }) { drawCircle(CORAL, DR, Offset(DX, DY - b)) }
            }
        }
    }
    // 4) 우리 집 가계부
    val a = eOC(k(t, 1800f, 2120f))
    if (a > 0f) drawText(tag, topLeft = Offset((size.width - tag.size.width) / 2f, cy + (53f + (1f - a) * 6f) * density), alpha = a)
}
