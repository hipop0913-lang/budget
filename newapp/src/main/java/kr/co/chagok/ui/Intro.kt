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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Paint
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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * 시작 화면 (0.32.0, moa. "집게 판"). 앱 아이콘과 같은 그림에서 시작한다.
 *  크림 바탕에 코랄 집게 판이 톡 내려앉고, 줄만 남긴 영수증 네 장이 양옆에서 날아와 한 장씩 집게 밑으로 쏙 끼워진다
 *  (끼울 때마다 집게가 살짝 들렸다 탁 닫힘). 맨 앞 영수증의 합계 자리 코랄 점만 남기고 판이 작아지며 사라지면,
 *  그 점이 통 튀어 올라 새로 그려지는 moa. 의 마침표가 된다. 아래에 "우리 집 가계부".
 *  약 2.3초 + 사라지기 0.3초. 누르면 바로 끝 장면으로, 휴대폰 애니메이션 끄기면 건너뜀. 소리 없음.
 *  안드로이드 12+ 시스템 시작 화면은 같은 크림 단색(아이콘 없음)이라 그대로 이어짐.
 *
 * 좌표는 dp, 원점은 로고 가운데. 로고 폭 204dp (MoaLogo 글자 단위 1 = 0.5dp).
 */

private const val END = 2300f
private const val TOTAL = 2600f
private val CREAM = Color(0xFFF4F1EA)
private val INK = Color(0xFF1C1C1E)
private val CORAL = Color(0xFFF25B50)
private val CORAL_DARK = Color(0xFFD2463C)
private val CORAL_SHADE = Color(0xFFB8352C)
private val CLIP = Color(0xFF2A2A2E)
private val BAR = Color(0xFFDADAE0)
private val BAR_HEAD = Color(0xFFCFCFD6)
private val BAR_SUB = Color(0xFFE6E6EA)
private val BAR_TOT = Color(0xFFBEBEC6)
private val TAG = Color(0xFF9A9184)
// 다크 모드: 앱 바탕(#141416)과 같은 바탕에서 시작 → 그대로 앱으로 이어짐
private val NIGHT_BG = Color(0xFF141416)
private val NIGHT_INK = Color(0xFFF2F3F5)
private val NIGHT_TAG = Color(0xFF9AA1AC)
private val NIGHT_CLIP = Color(0xFF3A3C44)
private const val PIf = PI.toFloat()

private const val S = 0.5f                                    // 글자 단위 → dp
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

/* 집게 판 (아이콘을 3.33배 키운 모양). 판 묶음의 원점은 화면 로고 가운데에서 BY 만큼 아래 */
private const val BY = 6f
private const val BW = 150f; private const val BH = 188f; private const val BT = -100f
private const val RW = 113f; private const val RH = 140f; private const val RT = -76.7f
private val RECEIPT: Path = Path().apply {
    val x0 = -RW / 2; val x1 = RW / 2; val y1 = RT + RH; val n = 7; val tw = RW / n
    moveTo(x0 + 6f, RT); lineTo(x1 - 6f, RT); quadraticBezierTo(x1, RT, x1, RT + 6f); lineTo(x1, y1)
    for (i in 0 until n) { lineTo(x1 - tw * (i + .5f), y1 - 8f); lineTo(x1 - tw * (i + 1), y1) }
    lineTo(x0, RT + 6f); quadraticBezierTo(x0, RT, x0 + 6f, RT); close()
}
private val CLIP_PATH: Path = PathParser().parsePathString(
    "M-33 -85A11.7 11.7 0 0 1 -21.3 -96.7H-11.7A11.7 11.7 0 0 1 11.7 -96.7H21.3A11.7 11.7 0 0 1 33 -85V-68.3A5 5 0 0 1 28 -63.3H-28A5 5 0 0 1 -33 -68.3Z"
).toPath()
private val TOT_DOT = Offset(RW / 2 - 22f, RT + RH - 22f)       // 영수증 위 합계 자리 (판 묶음 좌표)

/** 영수증 네 장: 날아오는 자리, 처음 기울기, 끼워진 뒤 기울기(도) · 옆으로 비낀 정도, 줄 길이 */
private class Rc(val sx: Float, val sy: Float, val r0: Float, val r1: Float, val dx: Float, val t0: Float, val rows: FloatArray)
private val RCS = listOf(
    Rc(-330f, -250f, -42f, -4.5f, -4f, 240f, floatArrayOf(52f, 22f, 38f, 18f, 46f, 26f)),
    Rc(330f, -170f, 38f, 3.5f, 4f, 420f, floatArrayOf(44f, 18f, 54f, 24f, 36f, 20f)),
    Rc(-330f, 150f, -30f, -2f, -1.5f, 600f, floatArrayOf(58f, 20f, 40f, 26f, 48f, 16f)),
    Rc(330f, 260f, 26f, 0f, 0f, 780f, floatArrayOf(48f, 22f, 36f, 18f, 54f, 24f)),
)
private const val FLY = 300f                                   // 날아오는 시간, 도착 = t0 + FLY

private fun cl(x: Float) = x.coerceIn(0f, 1f)
private fun k(t: Float, a: Float, b: Float) = cl((t - a) / (b - a))
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun eOC(x: Float) = 1f - (1f - x).pow(3)
private fun eIQ(x: Float) = x * x
private fun eIC(x: Float) = x * x * x
private fun eIOC(x: Float) = if (x < .5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
private fun eOB(x: Float, s: Float = 1.7f) = if (x <= 0f) 0f else if (x >= 1f) 1f else 1f + (s + 1f) * (x - 1f).pow(3) + s * (x - 1f).pow(2)
private fun bez(a: Float, c: Float, b: Float, e: Float) = (1 - e) * (1 - e) * a + 2 * (1 - e) * e * c + e * e * b

@Composable
fun Intro(@Suppress("UNUSED_PARAMETER") full: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val dark = kr.co.chagok.ui.theme.LocalAppColors.current.bg.luminance() < 0.5f
    val tag = remember(measurer, dark) {
        measurer.measure("우리 집 가계부", TextStyle(color = if (dark) NIGHT_TAG else TAG, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard, letterSpacing = 1.sp))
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
            .background(if (dark) NIGHT_BG else CREAM)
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
    ) { drawIntro(min(time.value, END), tag, if (dark) NIGHT_INK else INK, if (dark) NIGHT_CLIP else CLIP) }
}

private fun DrawScope.drawIntro(t: Float, tag: TextLayoutResult, word: Color, clip: Color) {
    val cy = size.height * .475f
    val dp = density
    withTransform({ translate(size.width / 2f, cy); scale(dp, dp, Offset.Zero) }) {
        // 1) 집게 판 묶음: 톡 내려앉음 → 영수증 끼우기 → 작아지며 사라짐
        val ap = k(t, 0f, 220f)
        val ex = k(t, 1280f, 1500f)
        val bs = lerp(.86f, 1f, eOB(k(t, 0f, 360f))) * lerp(1f, .72f, eIQ(ex))
        val fade = ap * (1f - ex)
        if (fade > 0f) withTransform({ translate(0f, BY + (1f - eOC(ap)) * -26f + eIQ(ex) * 18f); scale(bs, bs, Offset.Zero) }) {
            // 나타나고 사라질 때는 판 묶음 전체를 한 겹으로 흐리게 (겹친 영수증이 비쳐 보이지 않게)
            val layer = fade < 1f
            if (layer) drawContext.canvas.saveLayer(Rect(-130f, -140f, 130f, 140f), Paint().apply { alpha = fade })
            val alpha = 1f
            drawRoundRect(CORAL_DARK, Offset(-BW / 2, BT + 5f), Size(BW, BH), CornerRadius(20f), alpha = alpha)
            drawRoundRect(CORAL, Offset(-BW / 2, BT), Size(BW, BH), CornerRadius(20f), alpha = alpha)
            var lift = 0f
            for (r in RCS) {
                val arr = r.t0 + FLY
                val q = k(t, r.t0, arr - 10f)
                if (q <= 0f) continue
                val e = eOC(q)
                val x = bez(r.sx, lerp(r.sx, r.dx, .55f), r.dx, e)
                val y = bez(r.sy, min(r.sy, 22f) - 120f, 22f, e) - 22f * eOC(k(t, arr - 10f, arr + 70f))
                val rot = lerp(r.r0, r.r1, eOB(q, 1.2f))
                lift += 8f * eOC(k(t, arr - 120f, arr - 20f)) * (1f - eIQ(k(t, arr - 10f, arr + 50f)))
                withTransform({ translate(x, y); rotate(rot, Offset.Zero) }) { receipt(r, alpha) }
            }
            // 집게: 영수증이 들어올 때마다 살짝 들렸다 탁 닫힘
            withTransform({ translate(0f, -lift) }) {
                drawPath(CLIP_PATH, clip, alpha = alpha)
                drawCircle(CORAL, 5f, Offset(0f, -96.7f), alpha = alpha)
                drawRoundRect(Color.White, Offset(-26f, -71f), Size(52f, 4f), CornerRadius(2f), alpha = alpha * .25f)
            }
            if (layer) drawContext.canvas.restore()
        }
        // 2) 합계 자리 코랄 점 → 커지며 떠올라 → moa. 마침표로 통
        val sx0 = TOT_DOT.x; val sy0 = TOT_DOT.y + BY
        if (t >= 1100f && t < 1700f) {
            val g = eOB(k(t, 1260f, 1460f))
            val r0 = lerp(4.6f, DR * 1.45f, g)
            if (t < 1480f) drawCircle(CORAL, r0, Offset(sx0, sy0), alpha = k(t, 1100f, 1101f))
            else {
                val q = eIOC(k(t, 1480f, 1700f))
                val x = bez(sx0, lerp(sx0, DX, .5f), DX, q); val y = bez(sy0, min(sy0, DY) - 74f, DY, q)
                drawCircle(CORAL, lerp(DR * 1.45f, DR, q), Offset(x, y))
            }
        } else if (t >= 1700f) {
            val d = (t - 1700f) / 1000f
            val b = abs(sin(d * PIf / .15f)) * 8f * exp(-d * 13f)
            val sq = exp(-(t - 1700f) / 50f) * .45f
            withTransform({ scale(1f + sq, 1f - sq * .75f, Offset(DX, DY - b + DR)) }) { drawCircle(CORAL, DR, Offset(DX, DY - b)) }
        }
        // 3) moa. 글자: 획 순서대로 그려짐
        val t0 = 1400f
        if (t > t0) withTransform({ scale(S, S, Offset.Zero); translate(-CXU, -CYU) }) {
            STROKES.forEachIndexed { i, p ->
                val f = eOC(k(t, t0 + STROKE_T[i][0], t0 + STROKE_T[i][1]))
                if (f <= 0f) return@forEachIndexed
                if (f >= 1f) { drawPath(p, word, style = WORD_STROKE); return@forEachIndexed }
                MEASURE.setPath(p, false); SEG.reset()
                MEASURE.getSegment(0f, MEASURE.length * f, SEG, true)
                drawPath(SEG, word, style = WORD_STROKE)
            }
        }
    }
    // 4) 우리 집 가계부
    val a = eOC(k(t, 1880f, 2200f))
    if (a > 0f) drawText(tag, topLeft = Offset((size.width - tag.size.width) / 2f, cy + (53f + (1f - a) * 6f) * density), alpha = a)
}

private val MEASURE = PathMeasure()
private val SEG = Path()

/** 줄만 남긴 영수증 한 장 (가운데 원점, 판 묶음 좌표) */
private fun DrawScope.receipt(r: Rc, alpha: Float) {
    withTransform({ translate(1.5f, 4f) }) { drawPath(RECEIPT, CORAL_SHADE, alpha = alpha * .35f) }
    drawPath(RECEIPT, Color.White, alpha = alpha)
    val x0 = -RW / 2 + 12f; val x1 = RW / 2 - 12f
    drawRoundRect(BAR_HEAD, Offset(-24f, RT + 20f), Size(48f, 8f), CornerRadius(4f), alpha = alpha)
    drawRoundRect(BAR_SUB, Offset(-14f, RT + 33f), Size(28f, 5f), CornerRadius(2.5f), alpha = alpha)
    for (i in 0 until 3) {
        val y = RT + 52f + i * 15f
        drawRoundRect(BAR, Offset(x0, y), Size(r.rows[i * 2], 6f), CornerRadius(3f), alpha = alpha)
        drawRoundRect(BAR, Offset(x1 - r.rows[i * 2 + 1], y), Size(r.rows[i * 2 + 1], 6f), CornerRadius(3f), alpha = alpha)
    }
    val yl = RT + RH - 36f
    drawRect(Color(0xFFE2E2E7), Offset(x0, yl), Size(x1 - x0, 1.4f), alpha = alpha)
    drawRoundRect(BAR_TOT, Offset(x0, TOT_DOT.y - 3.5f), Size(26f, 7f), CornerRadius(3.5f), alpha = alpha)
    drawCircle(CORAL, 4.6f, TOT_DOT, alpha = alpha)
}
