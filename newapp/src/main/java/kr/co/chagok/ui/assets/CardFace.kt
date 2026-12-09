package kr.co.chagok.ui.assets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.ui.theme.LocalAppColors

/** 카드·은행 색 8가지: [그라데이션 시작, 끝, 글자색] */
data class Swatch(val name: String, val from: Color, val to: Color, val ink: Color)

val SWATCHES = listOf(
    Swatch("코랄", Color(0xFFF25B50), Color(0xFFFF9466), Color.White),
    Swatch("네이비", Color(0xFF2B3654), Color(0xFF465680), Color.White),
    Swatch("블루", Color(0xFF2176FF), Color(0xFF5AA0FF), Color.White),
    Swatch("그린", Color(0xFF14965B), Color(0xFF3CC283), Color.White),
    Swatch("퍼플", Color(0xFF7B4DEB), Color(0xFFA584FF), Color.White),
    Swatch("골드", Color(0xFFE2A229), Color(0xFFF6CC6A), Color(0xFF3B2A06)),
    Swatch("화이트", Color(0xFFF7F7F9), Color(0xFFFFFFFF), Color(0xFF222428)),
    Swatch("블랙", Color(0xFF16171A), Color(0xFF3A3C42), Color.White),
)

fun swatch(i: Int) = SWATCHES[Math.floorMod(i, SWATCHES.size)]

private val GOLD = Brush.linearGradient(listOf(Color(0xFFB8862B), Color(0xFFF5D98B), Color(0xFFB8862B)))
private val SILVER = Brush.linearGradient(listOf(Color(0xFF9EA3AB), Color(0xFFF1F3F6), Color(0xFF9EA3AB)))
private val ROSE = Brush.linearGradient(listOf(Color(0xFFB76E79), Color(0xFFF4C7C3), Color(0xFFB76E79)))

/** 테두리 색: 0은 카드 글자색에 맞춤 */
val BORDER_COLOR_NAMES = listOf("자동", "금색", "은색", "로즈골드", "흰색", "검정", "코랄", "블루")
private fun borderBrush(i: Int, sw: Swatch): Brush = when (i) {
    1 -> GOLD; 2 -> SILVER; 3 -> ROSE
    4 -> SolidColor(Color.White); 5 -> SolidColor(Color(0xFF16171A)); 6 -> SolidColor(Color(0xFFF25B50)); 7 -> SolidColor(Color(0xFF2176FF))
    else -> SolidColor(sw.ink.copy(alpha = 0.7f))
}

/**
 * 테두리 값 = 굵기(1 얇게 · 2 보통 · 3 굵게) + 10 × (색 번호 + 1), 0은 없음.
 * 0.3.0 이전 값(1 얇게 · 2 굵게 · 3 금색)도 그대로 읽는다.
 */
fun borderStyle(b: Int): Int = when { b <= 0 -> 0; b < 10 -> when (b) { 1 -> 1; 2 -> 3; else -> 2 }; else -> (b % 10).coerceIn(1, 3) }
fun borderColorIndex(b: Int): Int = when { b <= 0 -> 0; b < 10 -> if (b == 3) 1 else 0; else -> (b / 10 - 1).coerceIn(0, BORDER_COLOR_NAMES.size - 1) }
fun encodeBorder(style: Int, color: Int): Int = if (style <= 0) 0 else style + 10 * (color + 1)

private fun Modifier.cardBorder(border: Int, sw: Swatch, shape: RoundedCornerShape): Modifier {
    val st = borderStyle(border)
    if (st == 0) return if (sw.from.luminance() > 0.8f) this.border(1.dp, Color(0x22000000), shape) else this
    val w = when (st) { 1 -> 1.5.dp; 2 -> 3.dp; else -> 5.dp }
    return this.border(w, borderBrush(borderColorIndex(border), sw), shape)
}

@Composable
fun BorderSwatches(selected: Int, cardColor: Int, onPick: (Int) -> Unit) {
    val c = LocalAppColors.current
    val sw = swatch(cardColor)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
        BORDER_COLOR_NAMES.forEachIndexed { i, name ->
            val on = i == selected
            Box(
                Modifier.size(36.dp).clip(CircleShape).then(if (on) Modifier.border(2.5.dp, c.pri, CircleShape) else Modifier)
                    .padding(if (on) 4.dp else 0.dp).clip(CircleShape).background(Brush.linearGradient(listOf(sw.from, sw.to)))
                    .border(5.dp, borderBrush(i, sw), CircleShape)
                    .clickable(role = Role.RadioButton) { onPick(i) }
                    .semantics { contentDescription = "테두리 색 $name" + if (on) ", 선택됨" else "" },
            )
        }
    }
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

/** 카드 앞면 (실물 비율 1.586 : 1) */
@Composable
fun CardFront(a: AssetEntity, modifier: Modifier = Modifier, compact: Boolean = false) {
    val sw = swatch(a.color)
    val shape = RoundedCornerShape(if (compact) 6.dp else 18.dp)
    Box(
        modifier.aspectRatio(1.586f).clip(shape)
            .background(Brush.linearGradient(listOf(sw.from, sw.to)))
            .cardBorder(a.border, sw, shape),
    ) {
        if (compact) {
            Box(Modifier.padding(start = 5.dp, top = 6.dp).size(9.dp, 7.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE9C46A)))
            return@Box
        }
        // 은은한 원 무늬
        Box(Modifier.align(Alignment.TopEnd).offset(x = 60.dp, y = (-50).dp).size(190.dp).clip(CircleShape).background(sw.ink.copy(alpha = 0.08f)))
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.name.ifBlank { "새 카드" }, color = sw.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (a.bankName.isNotBlank()) Text(a.bankName, color = sw.ink.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.size(42.dp, 32.dp).clip(RoundedCornerShape(7.dp)).background(Brush.linearGradient(listOf(Color(0xFFE9C46A), Color(0xFFF6E2A8)))))
            Spacer(Modifier.weight(1f))
            Text(kr.co.chagok.data.CardMask.front(a.last4), color = sw.ink.copy(alpha = 0.9f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    }
}

/** 카드 뒷면: 자기띠 + 관리 정보 */
@Composable
fun CardBack(a: AssetEntity, modifier: Modifier = Modifier, panel: @Composable BoxScope.() -> Unit) {
    val sw = swatch(a.color)
    val shape = RoundedCornerShape(18.dp)
    Box(modifier.aspectRatio(1.586f).clip(shape).background(Brush.linearGradient(listOf(sw.to, sw.from))).cardBorder(a.border, sw, shape)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(22.dp))
            Box(Modifier.fillMaxWidth().height(38.dp).background(Color(0xFF1B1C20)))
            Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 12.dp), content = panel)
        }
    }
}

/** 누르면 뒤집히는 카드 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun FlipCard(a: AssetEntity, flipped: Boolean, onFlip: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, back: @Composable BoxScope.() -> Unit) {
    val angle by animateFloatAsState(if (flipped) 180f else 0f, tween(450), label = "flip")
    Box(
        modifier.shadow(10.dp, RoundedCornerShape(18.dp)).graphicsLayer { rotationY = angle; cameraDistance = 14f * density }
            .combinedClickable(role = Role.Button, onClick = onFlip, onLongClick = onLongClick, onLongClickLabel = if (onLongClick != null) "자세히" else null)
            .semantics { contentDescription = if (flipped) "${a.name} 뒷면, 눌러서 앞면 보기" else "${a.name} 카드, 눌러서 뒷면 보기" },
    ) {
        if (angle <= 90f) CardFront(a, Modifier.fillMaxWidth())
        else CardBack(a, Modifier.fillMaxWidth().graphicsLayer { rotationY = 180f }, back)
    }
}

/** 은행·현금 표시: 첫 글자 대신 입력한 은행 이름 */
@Composable
fun BankPill(a: AssetEntity, height: Dp = 30.dp) {
    val c = LocalAppColors.current
    val sw = swatch(a.color)
    val (label, bg, ink) = when {
        a.kind == AssetKind.CASH -> Triple("현금", c.card2, c.sub)
        a.kind == AssetKind.CARD -> Triple(a.bankName.ifBlank { "카드" }, sw.from, sw.ink)
        else -> Triple(a.bankName.ifBlank { "은행" }, sw.from, sw.ink)
    }
    Box(
        Modifier.height(height).widthIn(min = 46.dp, max = 84.dp).clip(RoundedCornerShape(height / 2)).background(bg)
            .then(if (sw.from.luminance() > 0.8f && a.kind != AssetKind.CASH) Modifier.border(1.dp, c.line, RoundedCornerShape(height / 2)) else Modifier)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, fontSize = if (label.length > 4) 10.sp else 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 목록용 작은 카드 */
@Composable
fun MiniCard(a: AssetEntity) {
    CardFront(a, Modifier.size(46.dp, 29.dp), compact = true)
}

@Composable
fun Swatches(selected: Int, onPick: (Int) -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
        SWATCHES.forEachIndexed { i, sw ->
            val on = i == selected
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .then(if (on) Modifier.border(2.5.dp, c.pri, CircleShape) else Modifier)
                    .padding(if (on) 4.dp else 0.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(sw.from, sw.to)))
                    .then(if (sw.from.luminance() > 0.8f || (c.dark && sw.from.luminance() < 0.15f)) Modifier.border(1.dp, if (c.dark) c.sub else c.line, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { onPick(i) }
                    .semantics { contentDescription = if (on) "${sw.name}, 선택됨" else sw.name },
            )
        }
    }
}
