package kr.co.chagok.ui.home

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** 많이 쓴 날 계산 (시안 ② + 표시 C) */
object HighDays {
    /**
     * 기준 금액: 예산이 있으면 하루 예산(예산 ÷ 기간 날 수),
     * 없으면 지금까지 하루 평균의 1.5배 (지난 기간은 기간 전체 평균)
     */
    fun threshold(expense: Long, budget: Long, start: LocalDate, end: LocalDate, today: LocalDate): Long {
        val days = ChronoUnit.DAYS.between(start, end) + 1
        if (budget > 0) return budget / days
        val elapsed = when {
            today.isBefore(start) -> return 0
            today.isAfter(end) -> days
            else -> ChronoUnit.DAYS.between(start, today) + 1
        }
        return if (expense <= 0) 0 else expense * 3 / (2 * elapsed)
    }

    /** 날짜(yyyy-MM-dd) → 그날 지출, 기준보다 많은 날만 */
    fun of(entries: List<EntryEntity>, threshold: Long): Map<String, Long> {
        if (threshold <= 0) return emptyMap()
        return entries.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.expenseAmount } }.filterValues { it > threshold }
    }
}

/** 달력 탭: 작은 한 달 달력이 목록을 올리면 고른 주 한 줄로 접힘 */
@Composable
fun CalendarPane(
    vm: LedgerViewModel, all: List<EntryEntity>, month: YearMonth, selected: LocalDate, periodEntries: List<EntryEntity>,
    budget: Long, expense: Long, ahead: Long, iconOf: (EntryEntity) -> String, pick: Pick, bottom: PaddingValues,
    pending: List<InboxEntity>, onInbox: () -> Unit,
) {
    val c = LocalAppColors.current
    val p = vm.periods
    val selecting = pick.selected.isNotEmpty()
    var weekMode by remember { mutableStateOf(vm.settings.calendarView == "week") }
    var onlyHigh by remember(month) { mutableStateOf(false) }
    val today = LocalDate.now()
    val start = p.start(month); val end = p.end(month)
    val limit = remember(expense, budget, start, end) { HighDays.threshold(expense, budget, start, end, today) }
    val high = remember(periodEntries, limit) { HighDays.of(periodEntries, limit) }
    val byDay = remember(all) { all.groupBy { it.date } }

    Column(Modifier.fillMaxSize()) {
        // 위 한 줄: 이번 달 지출 · 많이 쓴 날 · 달력/주간
        if (!selecting) Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("지출 ", color = c.sub, fontSize = 13.sp)
            Text(num(expense), color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            // 앞날짜로 미리 적은 건 쓴 돈에서 빼고 '예정'으로 (홈 · 목록과 같은 숫자, 0.50.0)
            Text(if (ahead > 0) "  예정 ${num(ahead)}" else "", color = c.mut, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            if (!weekMode && high.isNotEmpty()) {
                Row(Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (onlyHigh) c.pri else c.priSoft)
                    .clickable(role = Role.Switch) { onlyHigh = !onlyHigh }.padding(horizontal = 10.dp)
                    .semantics { contentDescription = "지출 많은 날 ${high.size}일만 보기" + if (onlyHigh) ", 켜짐" else "" }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).border(1.5.dp, if (onlyHigh) Color.White else c.pri, CircleShape))
                    Text(" 지출 많은 날 ${high.size}", color = if (onlyHigh) c.onPri else c.priInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(6.dp))
            }
            Row(Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(c.card).padding(3.dp)) {
                listOf(false to "달력", true to "주간").forEach { (w, label) ->
                    val on = w == weekMode
                    Box(Modifier.height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.ink else Color.Transparent)
                        .clickable(role = Role.RadioButton) { weekMode = w; vm.settings.calendarView = if (w) "week" else "month"; onlyHigh = false }
                        .padding(horizontal = 10.dp).semantics { contentDescription = "$label 보기" + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                        Text(label, color = if (on) c.bg else c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 아래 목록에 보일 날짜들
        val days: List<LocalDate> = when {
            weekMode -> listOf(selected)
            onlyHigh -> high.keys.sortedDescending().map { LocalDate.parse(it) }
            else -> {
                val ws = p.weekStartOf(selected)
                listOf(selected) + (6 downTo 0).map { ws.plusDays(it.toLong()) }.filter { it != selected && byDay[it.toString()].orEmpty().isNotEmpty() }
            }
        }
        val state = rememberLazyListState()
        val density = LocalDensity.current
        val gridStart = p.weekStartOf(start)
        val weeks = ((ChronoUnit.DAYS.between(gridStart, end) / 7) + 1).toInt()
        val selWeek = (ChronoUnit.DAYS.between(gridStart, selected) / 7).toInt().coerceIn(0, weeks - 1)
        val rowPx = with(density) { 48.dp.toPx() }
        val legendPx = with(density) { 22.dp.toPx() }
        val maxCollapse = if (weekMode) 0f else rowPx * (weeks - 1) + (if (high.isNotEmpty()) legendPx else 0f)
        var collapsed by remember { mutableFloatStateOf(0f) }
        if (collapsed > maxCollapse) collapsed = maxCollapse
        val scope = rememberCoroutineScope()
        fun snap() {
            val target = if (collapsed > maxCollapse / 2) maxCollapse else 0f
            if (target != collapsed) scope.launch { animate(collapsed, target) { v, _ -> collapsed = v } }
        }
        // 목록을 올리면 먼저 달력을 접고, 맨 위에서 내리면 다시 폄
        val conn = remember(maxCollapse) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y >= 0 || collapsed >= maxCollapse) return Offset.Zero
                    val use = maxOf(available.y, -(maxCollapse - collapsed))
                    collapsed -= use
                    return Offset(0f, use)
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y <= 0 || collapsed <= 0f) return Offset.Zero
                    val use = minOf(available.y, collapsed)
                    collapsed -= use
                    return Offset(0f, use)
                }
            }
        }
        LaunchedEffect(state.isScrollInProgress) { if (!state.isScrollInProgress) snap() }
        val f = if (maxCollapse > 0f) collapsed / maxCollapse else 0f

        Column(Modifier.fillMaxSize().nestedScroll(conn)) {
            if (weekMode) {
                Spacer(Modifier.height(8.dp))
                WeekCard(vm, all, selected)
            } else {
                val drag = rememberDraggableState { d -> collapsed = (collapsed - d).coerceIn(0f, maxCollapse) }
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c)
                    .draggable(drag, Orientation.Vertical, onDragStopped = { snap() }).padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)) {
                    val names = listOf("일", "월", "화", "수", "목", "금", "토")
                    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                        for (i in 0 until 7) {
                            val d = (p.weekStart + i) % 7
                            Text(names[d], Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                color = when (d) { 0 -> c.sunday; 6 -> c.saturday; else -> c.sub })
                        }
                    }
                    for (w in 0 until weeks) {
                        val h = if (w == selWeek) 48.dp else (48 * (1 - f)).dp
                        if (h.value <= 0.5f) continue
                        Row(Modifier.fillMaxWidth().height(h).clipToBounds().alpha(if (w == selWeek) 1f else 1 - f)) {
                            for (i in 0 until 7) {
                                val day = gridStart.plusDays((w * 7 + i).toLong())
                                val inside = !day.isBefore(start) && !day.isAfter(end)
                                Box(Modifier.weight(1f)) { if (inside) DayCell(day, byDay[day.toString()].orEmpty(), day == selected, day == today, day.toString() in high) { vm.select(day) } }
                            }
                        }
                    }
                    if (high.isNotEmpty() && f < 1f) Text(
                        "동그라미 = " + (if (budget > 0) "하루 예산(${shortWon(limit)})" else "하루 평균의 1.5배(${shortWon(limit)})") + "보다 지출 많은 날",
                        color = c.mut, fontSize = 11.sp, maxLines = 1,
                        modifier = Modifier.fillMaxWidth().height((22 * (1 - f)).dp).alpha(1 - f).padding(start = 8.dp, top = 4.dp))
                    Box(Modifier.fillMaxWidth().clickable(role = Role.Button) { scope.launch { animate(collapsed, if (collapsed > 0f) 0f else maxCollapse) { v, _ -> collapsed = v } } }
                        .semantics { contentDescription = if (f > 0.5f) "달력 펴기" else "달력 접기" }.padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.line))
                    }
                }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = state, contentPadding = PaddingValues(top = 10.dp, bottom = bottom.calculateBottomPadding() + 96.dp)) {
                if (pending.isNotEmpty() && !selecting) item { InboxBanner(pending.size, onInbox) }
                if (onlyHigh) item {
                    Text("지출 많은 날 ${high.size}일 · 기준 ${won(limit)}", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 22.dp, bottom = 6.dp))
                }
                val shown = days.filter { it == selected && !onlyHigh || byDay[it.toString()].orEmpty().isNotEmpty() }
                itemsIndexed(shown, key = { _, d -> d.toString() }) { i, d ->
                    val l = byDay[d.toString()].orEmpty()
                    if (l.isEmpty()) {
                        // 아래에 다른 날이 이어지면 카드끼리 붙지 않게 띄움
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = if (i < shown.lastIndex) 10.dp else 0.dp).card(c).padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text("${d.monthValue}.${d.dayOfMonth}. " + d.format(java.time.format.DateTimeFormatter.ofPattern("E", java.util.Locale.KOREAN)) + if (d == today) " · 오늘" else "",
                                color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("이 날은 기록이 없어요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    } else DayGroup(d, l, iconOf, pick, first = i == 0 || shown[i - 1].let { byDay[it.toString()].orEmpty().isEmpty() }, last = i == shown.lastIndex,
                        total = l.sumOf { it.expenseAmount } to l.sumOf { it.incomeAmount }, high = d.toString() in high)
                }
                if (!selecting) item { MonthNotes(vm, month) }
            }
        }
    }
}

/** 작은 날짜 칸: 고른 날 = 코랄 동그라미, 많이 쓴 날 = 코랄 테두리 동그라미, 오늘 = 회색 테두리 */
@Composable
private fun DayCell(day: LocalDate, items: List<EntryEntity>, sel: Boolean, today: Boolean, high: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val exp = items.sumOf { it.expenseAmount }; val inc = items.sumOf { it.incomeAmount }
    val dow = day.dayOfWeek.value % 7
    Column(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
        .semantics { contentDescription = "${day.monthValue}월 ${day.dayOfMonth}일" + (if (exp > 0) " 지출 ${won(exp)}" else "") + (if (inc > 0) " 수입 ${won(inc)}" else "") + (if (high) ", 지출 많은 날" else "") },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top) {
        val ring = when { sel -> Modifier.background(c.pri, CircleShape); high -> Modifier.background(c.priSoft, CircleShape).border(1.5.dp, c.pri, CircleShape)
            today -> Modifier.border(1.5.dp, c.mut, CircleShape); else -> Modifier }
        Box(Modifier.padding(top = 3.dp).size(24.dp).then(ring), contentAlignment = Alignment.Center) {
            Text(day.dayOfMonth.toString(), fontSize = 12.sp, fontWeight = if (high || sel) FontWeight.Black else FontWeight.Bold,
                color = when { sel -> c.onPri; high -> c.priInk; dow == 0 -> c.sunday; dow == 6 -> c.saturday; else -> c.ink })
        }
        when {
            exp > 0 -> Text(shortWon(exp), color = if (high) c.pri else c.sub, fontSize = 10.sp, fontWeight = if (high) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 1, lineHeight = 13.sp, modifier = Modifier.padding(top = 2.dp))
            inc > 0 -> Text(shortWon(inc), color = c.inc, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, lineHeight = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
