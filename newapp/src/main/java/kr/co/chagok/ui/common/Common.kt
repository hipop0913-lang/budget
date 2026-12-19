package kr.co.chagok.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.ui.theme.AppColors
import kr.co.chagok.ui.theme.LocalAppColors
import java.text.NumberFormat
import java.util.Locale

/** 자산 이름 → 화면 표시 이름 "(농협) 생활비통장" */
val LocalAssetNames = androidx.compose.runtime.staticCompositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
fun assetLabel(name: String): String = LocalAssetNames.current[name] ?: name

/** 가족 가계부: 쓴 사람 표시 (uid → 첫 글자 · 색 · 이름). 가족이 아니면 비어 있음 */
data class Author(val letter: String, val color: Color, val name: String)
val LocalAuthors = androidx.compose.runtime.staticCompositionLocalOf<Map<String, Author>> { emptyMap() }
/** 자산이 누구 것인지 (가족 공통 · 나만 · 다른 사람 것) */
val LocalOwnership = androidx.compose.runtime.staticCompositionLocalOf { kr.co.chagok.data.Ownership() }

/** 분류 아이콘 오른쪽 아래 작은 동그라미 (가족 가계부에서 누가 적었는지) */
@Composable
fun AuthorDot(a: Author, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 16.dp) {
    val c = LocalAppColors.current
    Box(modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(c.card).padding(1.5.dp)
        .clip(androidx.compose.foundation.shape.CircleShape).background(a.color), contentAlignment = Alignment.Center) {
        Text(a.letter, color = Color.White, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.ExtraBold, lineHeight = (size.value * 0.5f).sp)
    }
}

/** 금액 입력칸: 1234567 → 1,234,567 (앞의 - 유지). 저장은 숫자만 */
object MoneyCommas : androidx.compose.ui.text.input.VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val raw = text.text
        val neg = raw.startsWith("-")
        val digits = raw.removePrefix("-")
        val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
        val out = (if (neg) "-" else "") + grouped
        // 원래 위치 → 바뀐 위치
        fun o2t(o: Int): Int {
            // 원래 글자 o개 뒤의 위치를 바뀐 글자열에서 찾는다
            var seen = 0; var i = 0
            while (i < out.length && seen < o) { if (out[i] != ',') seen++; i++ }
            return i
        }
        return androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(out), object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int) = o2t(offset.coerceIn(0, raw.length)).coerceIn(0, out.length)
            override fun transformedToOriginal(offset: Int) = out.take(offset.coerceIn(0, out.length)).count { it != ',' }
        })
    }
}

fun num(v: Long): String = NumberFormat.getIntegerInstance(Locale.KOREA).format(v)
fun won(v: Long): String = num(v) + "원"
fun signed(v: Long): String = (if (v > 0) "+" else if (v < 0) "-" else "") + num(kotlin.math.abs(v))

// ---------- 선 아이콘 ----------
private fun line(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
        fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
    ).build()

object Icons {
    val Left = line("left") { moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f) }
    val Right = line("right") { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
    val Close = line("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Plus = line("plus") { moveTo(12f, 5f); verticalLineTo(19f); moveTo(5f, 12f); horizontalLineTo(19f) }
    val Search = line("search") {
        moveTo(18f, 11f); arcTo(7f, 7f, 0f, true, true, 4f, 11f); arcTo(7f, 7f, 0f, true, true, 18f, 11f)
        moveTo(20f, 20f); lineTo(16.5f, 16.5f)
    }
    val Book = line("book") {
        moveTo(5f, 4f); horizontalLineTo(16f); arcTo(3f, 3f, 0f, false, true, 19f, 7f); verticalLineTo(20f)
        horizontalLineTo(8f); arcTo(3f, 3f, 0f, false, true, 5f, 17f); close()
        moveTo(5f, 17f); arcTo(3f, 3f, 0f, false, true, 8f, 14f); horizontalLineTo(19f)
    }
    val Home = line("home") {
        moveTo(4f, 10.5f); lineTo(12f, 4f); lineTo(20f, 10.5f); verticalLineTo(20f); horizontalLineTo(14.5f); verticalLineTo(14f)
        horizontalLineTo(9.5f); verticalLineTo(20f); horizontalLineTo(4f); close()
    }
    val Chart = line("chart") { moveTo(5f, 20f); verticalLineTo(10f); moveTo(12f, 20f); verticalLineTo(4f); moveTo(19f, 20f); verticalLineTo(13f) }
    val Wallet = line("wallet") {
        moveTo(5f, 6f); horizontalLineTo(19f); arcTo(2f, 2f, 0f, false, true, 21f, 8f); verticalLineTo(17f)
        arcTo(2f, 2f, 0f, false, true, 19f, 19f); horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 17f)
        verticalLineTo(8f); arcTo(2f, 2f, 0f, false, true, 5f, 6f); close()
        moveTo(3f, 10f); horizontalLineTo(21f); moveTo(16f, 14.5f); horizontalLineTo(18f)
    }
    val More = ImageVector.Builder("more", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
        for (x in listOf(6f, 12f, 18f)) { moveTo(x + 1.8f, 12f); arcTo(1.8f, 1.8f, 0f, true, true, x - 1.8f, 12f); arcTo(1.8f, 1.8f, 0f, true, true, x + 1.8f, 12f); close() }
    }.build()
    val Backspace = line("bs") {
        moveTo(21f, 6f); horizontalLineTo(9f); lineTo(3f, 12f); lineTo(9f, 18f); horizontalLineTo(21f); close()
        moveTo(17f, 10f); lineTo(13f, 14f); moveTo(13f, 10f); lineTo(17f, 14f)
    }
    val Swap = line("swap") { moveTo(7f, 4f); verticalLineTo(20f); moveTo(4f, 7f); lineTo(7f, 4f); lineTo(10f, 7f); moveTo(17f, 20f); verticalLineTo(4f); moveTo(14f, 17f); lineTo(17f, 20f); lineTo(20f, 17f) }
    val Trash = line("trash") { moveTo(4f, 7f); horizontalLineTo(20f); moveTo(10f, 11f); verticalLineTo(17f); moveTo(14f, 11f); verticalLineTo(17f); moveTo(6f, 7f); lineTo(7f, 20f); horizontalLineTo(17f); lineTo(18f, 7f); moveTo(9f, 7f); verticalLineTo(4f); horizontalLineTo(15f); verticalLineTo(7f) }
    val Chevron = Right
    val Pie = line("pie") {
        moveTo(20f, 12f); arcTo(8f, 8f, 0f, true, true, 4f, 12f); arcTo(8f, 8f, 0f, true, true, 20f, 12f)
        moveTo(12f, 4f); verticalLineTo(12f); lineTo(17.7f, 17.7f)
    }
    val Repeat = line("repeat") {
        moveTo(4.5f, 11f); arcTo(7.5f, 7.5f, 0f, false, true, 18f, 7f); moveTo(18.5f, 3.5f); verticalLineTo(7.5f); horizontalLineTo(14.5f)
        moveTo(19.5f, 13f); arcTo(7.5f, 7.5f, 0f, false, true, 6f, 17f); moveTo(5.5f, 20.5f); verticalLineTo(16.5f); horizontalLineTo(9.5f)
    }
    val Tag = line("tag") {
        moveTo(4f, 4f); horizontalLineTo(11.5f); lineTo(20f, 12.5f); lineTo(12.5f, 20f); lineTo(4f, 11.5f); close()
        moveTo(9.5f, 8f); arcTo(1.5f, 1.5f, 0f, true, true, 6.5f, 8f); arcTo(1.5f, 1.5f, 0f, true, true, 9.5f, 8f)
    }
    val Card = line("card") {
        moveTo(5f, 6f); horizontalLineTo(19f); arcTo(2f, 2f, 0f, false, true, 21f, 8f); verticalLineTo(16f); arcTo(2f, 2f, 0f, false, true, 19f, 18f)
        horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 16f); verticalLineTo(8f); arcTo(2f, 2f, 0f, false, true, 5f, 6f); close()
        moveTo(3f, 10.5f); horizontalLineTo(21f); moveTo(15f, 14.5f); horizontalLineTo(18f)
    }
    val Inbox = line("inbox") {
        moveTo(4f, 13f); lineTo(6.5f, 5f); horizontalLineTo(17.5f); lineTo(20f, 13f); verticalLineTo(19f); horizontalLineTo(4f); close()
        moveTo(4f, 13f); horizontalLineTo(8.5f); lineTo(10f, 15.5f); horizontalLineTo(14f); lineTo(15.5f, 13f); horizontalLineTo(20f)
    }
    val Moon = line("moon") { moveTo(19.5f, 14.5f); arcTo(8f, 8f, 0f, true, true, 9.5f, 4.5f); arcTo(6.5f, 6.5f, 0f, false, false, 19.5f, 14.5f); close() }
    val Rows = line("rows") {
        moveTo(6f, 4.5f); horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, true, 20f, 6.5f); verticalLineTo(9.5f); arcTo(2f, 2f, 0f, false, true, 18f, 11.5f)
        horizontalLineTo(6f); arcTo(2f, 2f, 0f, false, true, 4f, 9.5f); verticalLineTo(6.5f); arcTo(2f, 2f, 0f, false, true, 6f, 4.5f); close()
        moveTo(6f, 12.5f); horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, true, 20f, 14.5f); verticalLineTo(17.5f); arcTo(2f, 2f, 0f, false, true, 18f, 19.5f)
        horizontalLineTo(6f); arcTo(2f, 2f, 0f, false, true, 4f, 17.5f); verticalLineTo(14.5f); arcTo(2f, 2f, 0f, false, true, 6f, 12.5f); close()
    }
    val Calendar = line("calendar") {
        moveTo(5f, 5.5f); horizontalLineTo(19f); verticalLineTo(20f); horizontalLineTo(5f); close()
        moveTo(5f, 10f); horizontalLineTo(19f); moveTo(9f, 3.5f); verticalLineTo(7f); moveTo(15f, 3.5f); verticalLineTo(7f)
    }
    val Download = line("download") { moveTo(12f, 4f); verticalLineTo(15f); moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f); moveTo(5f, 19.5f); horizontalLineTo(19f) }
    val Upload = line("upload") { moveTo(12f, 20f); verticalLineTo(9f); moveTo(7.5f, 13.5f); lineTo(12f, 9f); lineTo(16.5f, 13.5f); moveTo(5f, 4.5f); horizontalLineTo(19f) }
    val Info = line("info") {
        moveTo(20f, 12f); arcTo(8f, 8f, 0f, true, true, 4f, 12f); arcTo(8f, 8f, 0f, true, true, 20f, 12f)
        moveTo(12f, 11f); verticalLineTo(16f); moveTo(12f, 8f); verticalLineTo(8.01f)
    }
    val Star = line("star") { moveTo(12f, 3.5f); lineTo(14.6f, 8.9f); lineTo(20.5f, 9.6f); lineTo(16.1f, 13.6f); lineTo(17.3f, 19.5f); lineTo(12f, 16.6f); lineTo(6.7f, 19.5f); lineTo(7.9f, 13.6f); lineTo(3.5f, 9.6f); lineTo(9.4f, 8.9f); close() }
    val Gear = line("gear") {
        moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 9f, 12f); arcTo(3f, 3f, 0f, true, true, 15f, 12f)
        moveTo(12f, 2.5f); verticalLineTo(5f); moveTo(12f, 19f); verticalLineTo(21.5f); moveTo(2.5f, 12f); horizontalLineTo(5f); moveTo(19f, 12f); horizontalLineTo(21.5f)
        moveTo(5.3f, 5.3f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(18.7f, 18.7f); moveTo(5.3f, 18.7f); lineTo(7f, 17f); moveTo(17f, 7f); lineTo(18.7f, 5.3f)
    }
    val Bell = line("bell") { moveTo(6f, 16f); verticalLineTo(11f); arcTo(6f, 6f, 0f, false, true, 18f, 11f); verticalLineTo(16f); lineTo(20f, 18f); horizontalLineTo(4f); close(); moveTo(10f, 20f); arcTo(2f, 2f, 0f, false, false, 14f, 20f) }
    val Copy = line("copy") {
        moveTo(10f, 8f); horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, true, 20f, 10f); verticalLineTo(18f); arcTo(2f, 2f, 0f, false, true, 18f, 20f)
        horizontalLineTo(10f); arcTo(2f, 2f, 0f, false, true, 8f, 18f); verticalLineTo(10f); arcTo(2f, 2f, 0f, false, true, 10f, 8f); close()
        moveTo(16f, 8f); verticalLineTo(5f); arcTo(1f, 1f, 0f, false, false, 15f, 4f); horizontalLineTo(5f); arcTo(1f, 1f, 0f, false, false, 4f, 5f)
        verticalLineTo(15f); arcTo(1f, 1f, 0f, false, false, 5f, 16f); horizontalLineTo(8f)
    }
    val Handle = line("handle") { moveTo(5f, 8f); horizontalLineTo(19f); moveTo(5f, 12f); horizontalLineTo(19f); moveTo(5f, 16f); horizontalLineTo(19f) }
    val Pen = line("pen") { moveTo(4f, 20f); horizontalLineTo(8f); lineTo(19f, 9f); lineTo(15f, 5f); lineTo(4f, 16f); close(); moveTo(13.5f, 6.5f); lineTo(17.5f, 10.5f) }
    val Note = line("note") { moveTo(6f, 4f); horizontalLineTo(15f); lineTo(18f, 7f); verticalLineTo(20f); horizontalLineTo(6f); close(); moveTo(9f, 11f); horizontalLineTo(15f); moveTo(9f, 15f); horizontalLineTo(15f) }
    val Lock = line("lock") {
        moveTo(6f, 11f); horizontalLineTo(18f); arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 12.5f); verticalLineTo(19f); arcTo(1.5f, 1.5f, 0f, false, true, 18f, 20.5f)
        horizontalLineTo(6f); arcTo(1.5f, 1.5f, 0f, false, true, 4.5f, 19f); verticalLineTo(12.5f); arcTo(1.5f, 1.5f, 0f, false, true, 6f, 11f); close()
        moveTo(8f, 11f); verticalLineTo(8f); arcTo(4f, 4f, 0f, false, true, 16f, 8f); verticalLineTo(11f)
    }
    val Finger = line("finger") {
        moveTo(7.5f, 18.5f); curveTo(8.6f, 16.6f, 9f, 14.6f, 9f, 12.5f); arcTo(3f, 3f, 0f, false, true, 15f, 12.5f); curveTo(15f, 14.2f, 14.8f, 15.8f, 14.3f, 17.4f)
        moveTo(12f, 12.5f); curveTo(12f, 15.4f, 11.3f, 18f, 10f, 20.5f)
        moveTo(5.2f, 15.5f); curveTo(5.8f, 14.6f, 6f, 13.6f, 6f, 12.5f); arcTo(6f, 6f, 0f, false, true, 18f, 12.5f); curveTo(18f, 14.4f, 17.8f, 16.2f, 17.3f, 18f)
        moveTo(6.2f, 7.2f); arcTo(8.5f, 8.5f, 0f, false, true, 17.8f, 7.2f)
    }
    val Camera = line("camera") {
        moveTo(4f, 8f); horizontalLineTo(7.5f); lineTo(9f, 5.5f); horizontalLineTo(15f); lineTo(16.5f, 8f); horizontalLineTo(20f); verticalLineTo(19f); horizontalLineTo(4f); close()
        moveTo(15.5f, 13f); arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 13f); arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 13f)
    }
    val Photo = line("photo") {
        moveTo(4f, 5f); horizontalLineTo(20f); verticalLineTo(19f); horizontalLineTo(4f); close()
        moveTo(4f, 16f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(15.5f, 12.5f); lineTo(20f, 17f)
        moveTo(16.5f, 8.5f); arcTo(1f, 1f, 0f, true, true, 14.5f, 8.5f); arcTo(1f, 1f, 0f, true, true, 16.5f, 8.5f)
    }
    val Eye = line("eye") {
        moveTo(2f, 12f); curveTo(4f, 8f, 7.5f, 5f, 12f, 5f); curveTo(16.5f, 5f, 20f, 8f, 22f, 12f); curveTo(20f, 16f, 16.5f, 19f, 12f, 19f); curveTo(7.5f, 19f, 4f, 16f, 2f, 12f); close()
        moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 9f, 12f); arcTo(3f, 3f, 0f, true, true, 15f, 12f)
    }
}

@Composable
fun Icon(v: ImageVector, tint: Color, size: Dp = 22.dp) {
    Image(v, contentDescription = null, colorFilter = ColorFilter.tint(tint), modifier = Modifier.size(size))
}

@Composable
fun IconButton(v: ImageVector, label: String, onClick: () -> Unit, tint: Color = LocalAppColors.current.ink, bg: Color = Color.Transparent, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(v, tint, 22.dp) }
}

/** 분류 이름 → 늘 같은 파스텔 색 */
fun tone(c: AppColors, root: String, kind: Int): Pair<Color, Color> = when {
    kind == 2 || root.isEmpty() -> c.card2 to c.transfer
    kind == 1 -> c.tones[4]
    else -> {
        var i = Math.floorMod(root.hashCode(), 6)
        if (i == 4) i = 5
        c.tones[i]
    }
}

@Composable
fun CategoryBadge(root: String, icon: String, kind: Int, size: Dp = 40.dp) {
    val c = LocalAppColors.current
    val (bg, fg) = tone(c, root, kind)
    val label = when {
        kind == 2 -> "↔"
        icon.isNotEmpty() -> icon
        root.isNotEmpty() -> root.substring(0, root.offsetByCodePoints(0, 1))
        else -> "?" // 분류를 아직 안 고름 (0.49.10, 점 하나는 깨진 그림처럼 보였음)
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.35f)).background(bg), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** 내역 줄 제목 (0.50.7): 지출처가 있으면 지출처, 없으면 내용, 둘 다 없으면 fallback */
fun rowTitle(e: kr.co.chagok.data.EntryEntity, fallback: String): String = e.counterparty.ifBlank { e.note.ifBlank { fallback } }

/** 금액 위에 작게 보일 내용: 지출처가 제목일 때만 (같은 말이면 안 보임) */
fun rowNote(e: kr.co.chagok.data.EntryEntity): String =
    if (e.counterparty.isNotBlank() && e.note.isNotBlank() && e.note.trim() != e.counterparty.trim()) e.note.trim() else ""

/** 금액 + 그 위에 작은 회색 내용 */
@Composable
fun AmountWithNote(note: String, amount: String, color: Color, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    Column(modifier, horizontalAlignment = Alignment.End) {
        if (note.isNotEmpty()) Text(note, color = c.sub, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp))
        Text(amount, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/** 둥근 흰 카드 */
fun Modifier.card(c: AppColors, radius: Dp = 18.dp): Modifier = this.clip(RoundedCornerShape(radius)).background(c.card)

/** 칸 나눔 전환 (목록/달력/월별/결산, 지출/수입/이체) */
@Composable
fun Segmented(items: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, colors: List<Color>? = null) {
    val c = LocalAppColors.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).padding(4.dp)) {
        items.forEachIndexed { i, label ->
            val on = i == selected
            val bg = if (on) (colors?.getOrNull(i) ?: c.pri) else Color.Transparent
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(14.dp)).background(bg)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { contentDescription = if (on) "$label, 선택됨" else label },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.onPri else c.sub, fontSize = 14.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
            }
        }
    }
}

/** 하단 탭 아이콘 (0.51.0 시안 ②): 안 고르면 회색 선, 고르면 코랄로 채움 (안쪽 선은 바탕색으로 비움). 웹 TabIcon 과 같은 모양 */
private val TAB_ICON = listOf(
    "M3.5 10.6L12 3.6l8.5 7V19a1.6 1.6 0 0 1-1.6 1.6H5.1A1.6 1.6 0 0 1 3.5 19Z" to "M9.5 20.6v-5.2h5v5.2",
    "M6.5 5H17.5A3 3 0 0 1 20.5 8V17.6A3 3 0 0 1 17.5 20.6H6.5A3 3 0 0 1 3.5 17.6V8A3 3 0 0 1 6.5 5Z" to
        "M3.5 10h17M8 3v4M16 3v4M8.5 14.3h.01M12 14.3h.01M15.5 14.3h.01M8.5 17.4h.01M12 17.4h.01",
    "M11 4.2a8.2 8.2 0 1 0 8.8 8.8H11ZM14 2.8a7.4 7.4 0 0 1 7.2 7.2H14Z" to "",
    "M6 6H18A3 3 0 0 1 21 9V17.5A3 3 0 0 1 18 20.5H6A3 3 0 0 1 3 17.5V9A3 3 0 0 1 6 6Z" to "M21 10.5h-4.3a2.3 2.3 0 0 0 0 4.6H21M6 6l9.5-3 1 3",
)

internal fun tabIcon(page: Int, on: Boolean, ink: Color, cut: Color): ImageVector {
    val (o, d) = TAB_ICON[page]
    val b = ImageVector.Builder("tab$page$on", 24.dp, 24.dp, 24f, 24f)
    if (on) {
        b.addPath(androidx.compose.ui.graphics.vector.addPathNodes(o), fill = SolidColor(ink), stroke = SolidColor(ink), strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        if (d.isNotEmpty()) b.addPath(androidx.compose.ui.graphics.vector.addPathNodes(d), fill = null, stroke = SolidColor(cut), strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    } else b.addPath(androidx.compose.ui.graphics.vector.addPathNodes(o + d), fill = null, stroke = SolidColor(ink), strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    return b.build()
}

/** 누르면 살짝 떴다가 제자리 (0.51.0): 0.45초, 4dp 위 · 1.08배 */
private suspend fun androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.pop() {
    snapTo(0f)
    animateTo(1f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    animateTo(0f, androidx.compose.animation.core.tween(250, easing = androidx.compose.animation.core.FastOutSlowInEasing))
}

private fun Modifier.popLayer(p: () -> Float): Modifier = graphicsLayer {
    val v = p()
    translationY = -4.dp.toPx() * v
    scaleX = 1f + 0.08f * v; scaleY = 1f + 0.08f * v
}

/** 하단 탭 (M-1, 0.51.2부터 화면 아래에 붙음) */
@Composable
fun FloatingNav(active: Int, onSelect: (Int) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    // 0.30.0 하단 메뉴 (명세 3.1): 홈 · 달력 · 기록(+) · 통계 · 자산. 아이콘 + 글자, 한 칸 최소 48dp
    val items = listOf(Icons.Home to "홈", Icons.Calendar to "달력", null to "기록", Icons.Chart to "통계", Icons.Wallet to "자산")
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val pops = androidx.compose.runtime.remember { List(5) { androidx.compose.animation.core.Animatable(0f) } }
    val cut = c.navActiveBg.compositeOver(c.navBg)
    // 0.51.2: 화면 아래에 붙임 (바탕 + 위 얇은 선). 시스템 내비게이션 자리까지 같은 바탕
    Column(modifier.fillMaxWidth().background(c.navBg)) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { slot, (icon, label) ->
            if (icon == null) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        scope.launch { pops[slot].pop() }; onAdd()
                    }.semantics(mergeDescendants = true) { contentDescription = "내역 추가" },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.popLayer { pops[slot].value }.size(34.dp).clip(CircleShape).background(c.pri), contentAlignment = Alignment.Center) { Icon(Icons.Plus, c.onPri, 20.dp) }
                    Text(label, color = c.navInactive, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                }
                return@forEachIndexed
            }
            val page = if (slot < 2) slot else slot - 1
            val on = page == active
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).clickable(role = Role.Tab) {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    scope.launch { pops[slot].pop() }; onSelect(page)
                }
                    .semantics(mergeDescendants = true) { contentDescription = if (on) "$label, 선택됨" else label },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.popLayer { pops[slot].value }.size(width = 52.dp, height = 34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) c.navActiveBg else Color.Transparent),
                    contentAlignment = Alignment.Center) {
                    val ink = if (on) c.navActiveInk else c.navInactive
                    val v = androidx.compose.runtime.remember(page, on, ink, cut) { tabIcon(page, on, ink, cut) }
                    androidx.compose.foundation.Image(v, contentDescription = null, modifier = Modifier.size(22.dp))
                }
                Text(label, color = if (on) c.navActiveInk else c.navInactive, fontSize = 11.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
    Spacer(Modifier.fillMaxWidth().navigationBarsPadding())
    }
}

@Composable
fun EmptyNote(title: String, body: String) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).card(c).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(body, color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
