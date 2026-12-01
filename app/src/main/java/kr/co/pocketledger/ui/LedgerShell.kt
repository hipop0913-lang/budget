package kr.co.pocketledger.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale
import java.util.function.IntConsumer

/**
 * 가계부 메인의 새 디자인(② 소프트 카드 × Cal. 테마).
 * 기존 View 기반 화면 안에 ComposeView로 끼워 넣어 쓴다.
 * 색은 휴대폰(또는 앱 설정)의 다크/라이트를 따라간다.
 */
data class LedgerColors(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val card2: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val pri: Color,
    val onPri: Color,
    val expSoft: Color,
    val expInk: Color,
    val incSoft: Color,
    val incInk: Color,
    val over: Color,
    val bandBg: Color,
    val bandInk: Color,
    val bandBorder: Color,
    val navBg: Color,
    val navInactive: Color,
    val navActiveBg: Color,
    val navActiveInk: Color,
    val badgeBg: Color,
    val badgeInk: Color,
)

/** 다크(휴대폰 다크 모드): 소프트 다크 + 코랄 — 시안 C-3 */
val DarkLedgerColors = LedgerColors(
    dark = true,
    bg = Color(0xFF1C1E23), card = Color(0xFF272A31), card2 = Color(0xFF30343C),
    ink = Color(0xFFF1F2F5), sub = Color(0xFFADB3BE), line = Color(0xFF353941),
    pri = Color(0xFFFF6B5F), onPri = Color(0xFFFFFFFF),
    expSoft = Color(0x29FF6B5F), expInk = Color(0xFFFFB3AC),
    incSoft = Color(0x2E78A6FF), incInk = Color(0xFFBFD4FF), over = Color(0xFFFF8A80),
    bandBg = Color(0xFF30343C), bandInk = Color(0xFFF1F2F5), bandBorder = Color(0xFFFF6B5F),
    navBg = Color(0xFF30343C), navInactive = Color(0xFFADB3BE),
    navActiveBg = Color(0xFFFF6B5F), navActiveInk = Color(0xFFFFFFFF),
    badgeBg = Color(0xFFFF6B5F), badgeInk = Color(0xFFFFFFFF),
)

/** 라이트: 코랄 라이트 — 시안 C-1 (기존 가계부 코랄 #F25B50) */
val LightLedgerColors = LedgerColors(
    dark = false,
    bg = Color(0xFFF6F6F9), card = Color(0xFFFFFFFF), card2 = Color(0xFFF1F2F6),
    ink = Color(0xFF222428), sub = Color(0xFF666C76), line = Color(0xFFECEDF1),
    pri = Color(0xFFF25B50), onPri = Color(0xFFFFFFFF),
    expSoft = Color(0xFFFFECEA), expInk = Color(0xFFC2382D),
    incSoft = Color(0xFFE8F0FF), incInk = Color(0xFF2457C5), over = Color(0xFFD93A2F),
    bandBg = Color(0xFFFFFFFF), bandInk = Color(0xFF222428), bandBorder = Color(0xFFF25B50),
    navBg = Color(0xFFFFFFFF), navInactive = Color(0xFF9AA0AA),
    navActiveBg = Color(0xFFFFECEA), navActiveInk = Color(0xFFD94136),
    badgeBg = Color(0xFFF25B50), badgeInk = Color(0xFFFFFFFF),
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

fun ledgerColors(context: Context): LedgerColors {
    val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    return if (night) DarkLedgerColors else LightLedgerColors
}

private fun won(v: Long): String = NumberFormat.getIntegerInstance(Locale.KOREA).format(v)

// ---------- 아이콘 (선 아이콘, 24 기준) ----------
private fun lineIcon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
        fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
    ).build()

private val IcLeft = lineIcon("left") { moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f) }
private val IcRight = lineIcon("right") { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
private val IcSearch = lineIcon("search") {
    moveTo(18f, 11f); arcTo(7f, 7f, 0f, true, true, 4f, 11f); arcTo(7f, 7f, 0f, true, true, 18f, 11f)
    moveTo(20f, 20f); lineTo(16.5f, 16.5f)
}
private val IcBell = lineIcon("bell") {
    moveTo(6f, 16f); verticalLineTo(11f); arcTo(6f, 6f, 0f, false, true, 18f, 11f); verticalLineTo(16f)
    lineTo(20f, 18f); horizontalLineTo(4f); close()
    moveTo(10f, 20f); arcTo(2f, 2f, 0f, false, false, 14f, 20f)
}
private val IcStar = lineIcon("star") {
    moveTo(12f, 3.5f); lineTo(14.6f, 8.9f); lineTo(20.5f, 9.6f); lineTo(16.1f, 13.6f); lineTo(17.3f, 19.5f)
    lineTo(12f, 16.6f); lineTo(6.7f, 19.5f); lineTo(7.9f, 13.6f); lineTo(3.5f, 9.6f); lineTo(9.4f, 8.9f); close()
}
private val IcPlus = lineIcon("plus") { moveTo(12f, 5f); verticalLineTo(19f); moveTo(5f, 12f); horizontalLineTo(19f) }
private val IcBook = lineIcon("book") {
    moveTo(5f, 4f); horizontalLineTo(16f); arcTo(3f, 3f, 0f, false, true, 19f, 7f); verticalLineTo(20f)
    horizontalLineTo(8f); arcTo(3f, 3f, 0f, false, true, 5f, 17f); close()
    moveTo(5f, 17f); arcTo(3f, 3f, 0f, false, true, 8f, 14f); horizontalLineTo(19f)
}
private val IcChart = lineIcon("chart") {
    moveTo(5f, 20f); verticalLineTo(10f); moveTo(12f, 20f); verticalLineTo(4f); moveTo(19f, 20f); verticalLineTo(13f)
}
private val IcWallet = lineIcon("wallet") {
    moveTo(5f, 6f); horizontalLineTo(19f); arcTo(2f, 2f, 0f, false, true, 21f, 8f); verticalLineTo(17f)
    arcTo(2f, 2f, 0f, false, true, 19f, 19f); horizontalLineTo(5f); arcTo(2f, 2f, 0f, false, true, 3f, 17f)
    verticalLineTo(8f); arcTo(2f, 2f, 0f, false, true, 5f, 6f); close()
    moveTo(3f, 10f); horizontalLineTo(21f); moveTo(16f, 14.5f); horizontalLineTo(18f)
}
private val IcMore = ImageVector.Builder("more", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
    for (x in listOf(6f, 12f, 18f)) { moveTo(x + 1.8f, 12f); arcTo(1.8f, 1.8f, 0f, true, true, x - 1.8f, 12f); arcTo(1.8f, 1.8f, 0f, true, true, x + 1.8f, 12f); close() }
}.build()

@Composable
private fun Icon(v: ImageVector, tint: Color, size: Int = 22) {
    Image(v, contentDescription = null, colorFilter = ColorFilter.tint(tint), modifier = Modifier.size(size.dp))
}

@Composable
private fun CircleIconButton(v: ImageVector, label: String, onClick: () -> Unit, badge: Int = 0) {
    val c = LocalLedgerColors.current
    Box(Modifier.size(44.dp)) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(c.card)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (badge > 0) "$label, 확인 대기 ${badge}건" else label },
            contentAlignment = Alignment.Center,
        ) { Icon(v, c.ink, 20) }
        if (badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp)
                    .widthIn(min = 19.dp).height(19.dp).clip(CircleShape).background(c.badgeBg)
                    .border(2.dp, c.bg, CircleShape).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { Text(if (badge > 99) "99+" else badge.toString(), color = c.badgeInk, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

// ---------- 상단: 월 이동 · 아이콘 ----------
@Composable
fun LedgerHeader(
    periodLabel: String, prevLabel: String, nextLabel: String,
    onPrev: () -> Unit, onNext: () -> Unit, onPickDate: () -> Unit,
    pendingCount: Int, onInbox: () -> Unit, onFavorites: () -> Unit, onSearch: () -> Unit,
) {
    val c = LocalLedgerColors.current
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(c.card).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onPrev)
                .semantics { contentDescription = prevLabel }, contentAlignment = Alignment.Center) { Icon(IcLeft, c.ink, 19) }
            Text(
                periodLabel, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPickDate)
                    .semantics { contentDescription = "$periodLabel, 날짜 선택" }.padding(horizontal = 2.dp, vertical = 6.dp),
            )
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onNext)
                .semantics { contentDescription = nextLabel }, contentAlignment = Alignment.Center) { Icon(IcRight, c.ink, 19) }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircleIconButton(IcBell, "문자·알림", onInbox, pendingCount)
            CircleIconButton(IcStar, "즐겨찾기 목록", onFavorites)
            CircleIconButton(IcSearch, "검색", onSearch)
        }
    }
}

// ---------- 목록 / 달력 / 월별 / 결산 ----------
@Composable
fun ModeTabs(selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalLedgerColors.current
    val labels = listOf("목록", "달력", "월별", "결산")
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .clip(RoundedCornerShape(18.dp)).background(c.card).padding(4.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (on) c.pri else Color.Transparent)
                    .clickable(role = Role.Tab, onClick = { onSelect(i) })
                    .semantics { contentDescription = if (on) "$label, 선택됨" else label },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.onPri else c.sub, fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
            }
        }
    }
}

// ---------- 요약 카드 ----------
@Composable
fun SummaryCard(expense: Long, income: Long, balance: Long, balanceLabel: String, budgetTotal: Long, budgetUsed: Long, note: String?) {
    val c = LocalLedgerColors.current
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .clip(RoundedCornerShape(22.dp)).background(c.card).padding(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("지출", won(expense), c.expSoft, c.expInk, Modifier.weight(1f))
            Tile("수입", won(income), c.incSoft, c.incInk, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 2.dp, end = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text(balanceLabel, color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(won(balance) + "원", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (note != null) {
            Text(note, color = c.sub, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 2.dp, end = 2.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (budgetTotal > 0) {
            val pct = (budgetUsed * 100 / budgetTotal).coerceAtLeast(0)
            val left = budgetTotal - budgetUsed
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 2.dp, end = 2.dp)) {
                Text("예산 $pct%", color = c.sub, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(if (left >= 0) "${won(left)}원 남음" else "${won(-left)}원 초과",
                    color = if (left >= 0) c.sub else c.over, fontSize = 12.sp,
                    fontWeight = if (left >= 0) FontWeight.Normal else FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.line)) {
                Box(Modifier.fillMaxWidth((pct.coerceAtMost(100)) / 100f).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (left >= 0) c.pri else c.over))
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, bg: Color, ink: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(value, color = ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}

// ---------- 확인 대기 알림 띠 (있을 때만) ----------
@Composable
fun PendingBand(count: Int, title: String, onOpen: () -> Unit, onSave: () -> Unit) {
    val c = LocalLedgerColors.current
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .clip(RoundedCornerShape(18.dp)).background(c.bandBg)
            .border(1.5.dp, c.bandBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen).semantics { contentDescription = "확인 대기 알림 ${count}건, $title" }
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(c.pri), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "99+" else count.toString(), color = c.onPri, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("확인 대기 알림", color = c.sub, fontSize = 12.sp)
            Text(title, color = c.bandInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
        }
        Box(
            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.pri)
                .clickable(role = Role.Button, onClick = onSave).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("저장", color = c.onPri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
    }
}

// ---------- 떠 있는 하단 탭 ----------
@Composable
fun FloatingNav(active: Int, addLabel: String, onSelect: (Int) -> Unit, onAdd: () -> Unit) {
    val c = LocalLedgerColors.current
    val items = listOf(IcBook to "가계부", IcChart to "통계", IcWallet to "자산", IcMore to "더보기")
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .shadow(if (c.dark) 16.dp else 10.dp, RoundedCornerShape(32.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(32.dp)).background(c.navBg).height(64.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        items.forEachIndexed { i, (icon, label) ->
            if (i == 2) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(c.pri)
                        .clickable(role = Role.Button, onClick = onAdd).semantics { contentDescription = addLabel },
                    contentAlignment = Alignment.Center,
                ) { Icon(IcPlus, c.onPri, 24) }
            }
            if (i == active) {
                Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(c.navActiveBg)
                        .clickable(role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { contentDescription = "$label, 선택됨" }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, c.navActiveInk, 19)
                    Text(label, color = c.navActiveInk, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, c.navInactive, 21) }
            }
        }
    }
}

/** 자바(MainActivity)에서 부르기 위한 진입점. */
object LedgerShell {
    class Top(
        @JvmField val periodLabel: String,
        @JvmField val prevLabel: String,
        @JvmField val nextLabel: String,
        @JvmField val mode: Int,
        @JvmField val expense: Long,
        @JvmField val income: Long,
        @JvmField val balance: Long,
        @JvmField val balanceLabel: String,
        @JvmField val balanceNote: String?,
        @JvmField val budgetTotal: Long,
        @JvmField val budgetUsed: Long,
    )

    /** 확인 대기 알림 상태. 새 알림이 오면 화면 전체를 다시 그리지 않고 이것만 바꾼다. */
    class Pending {
        var count by mutableIntStateOf(0)
        var title by mutableStateOf("")
        fun set(count: Int, title: String) { this.count = count; this.title = title }
    }

    class TopActions(
        @JvmField val prev: Runnable,
        @JvmField val next: Runnable,
        @JvmField val pickDate: Runnable,
        @JvmField val inbox: Runnable,
        @JvmField val favorites: Runnable,
        @JvmField val search: Runnable,
        @JvmField val mode: IntConsumer,
        @JvmField val savePending: Runnable,
    )

    @JvmStatic
    fun top(context: Context, s: Top, p: Pending, a: TopActions): ComposeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        val colors = ledgerColors(context)
        setContent {
            CompositionLocalProvider(LocalLedgerColors provides colors) {
                Column(Modifier.padding(bottom = 2.dp)) {
                    LedgerHeader(s.periodLabel, s.prevLabel, s.nextLabel, a.prev::run, a.next::run, a.pickDate::run,
                        p.count, a.inbox::run, a.favorites::run, a.search::run)
                    ModeTabs(s.mode) { a.mode.accept(it) }
                    SummaryCard(s.expense, s.income, s.balance, s.balanceLabel, s.budgetTotal, s.budgetUsed, s.balanceNote)
                    if (p.count > 0) PendingBand(p.count, p.title, a.inbox::run, a.savePending::run)
                }
            }
        }
    }

    @JvmStatic
    fun nav(context: Context, active: Int, addLabel: String, select: IntConsumer, add: Runnable): ComposeView =
        ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            val colors = ledgerColors(context)
            setContent {
                CompositionLocalProvider(LocalLedgerColors provides colors) {
                    FloatingNav(active, addLabel, { select.accept(it) }, add::run)
                }
            }
        }
}
