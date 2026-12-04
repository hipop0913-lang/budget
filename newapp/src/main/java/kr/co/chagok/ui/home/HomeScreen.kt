@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package kr.co.chagok.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import kr.co.chagok.ui.common.IconButton
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.Summary
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.assetLabel
import kr.co.chagok.ui.common.EmptyNote
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.signed
import kr.co.chagok.ui.common.tone
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun HomeScreen(vm: LedgerViewModel, bottom: PaddingValues, onInbox: () -> Unit = {}, onSearch: () -> Unit = {}, onBudget: () -> Unit = {}, onEdit: (EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val month = view.month
    val yearly = view.tab == 2
    val periodEntries = remember(data.entries, month, yearly, vm.periods) {
        if (yearly) data.entries.filter { vm.periods.period(LocalDate.parse(it.date)).year == month.year }
        else vm.inPeriod(data.entries, month)
    }
    val sum = vm.summary(periodEntries)
    val icons = remember(data.categories) { data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon } }
    val iconOf = { e: EntryEntity -> icons[(if (e.kind == Kind.INCOME) "1:" else "0:") + e.rootCategory] ?: "" }
    val budget = if (yearly) 0L else vm.wholeBudget(data.budgets, month)
    val selection by vm.selection.collectAsStateWithLifecycle()
    val pending by vm.pendingInbox.collectAsStateWithLifecycle()
    val selecting = selection.isNotEmpty()
    val pick = Pick(selection, { vm.toggleSelect(it.id) }, { ids -> vm.toggleGroup(ids) }, onEdit)
    var weekMode by remember { mutableStateOf(vm.settings.calendarView == "week") }

    Column(
        Modifier.fillMaxSize().background(c.bg),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom.calculateBottomPadding() + 96.dp)) {
            if (selecting) item { SelectHeader(selection.size, { vm.clearSelection() }) { vm.selectAll(periodEntries.map { it.id }) } }
            else item { Header(label = if (yearly) "${month.year}년" else if (month.year == LocalDate.now().year) "${month.monthValue}월" else "${month.year}년 ${month.monthValue}월", unit = if (yearly) "해" else "달", vm = vm, showToday = month != vm.periods.period(LocalDate.now()), onSearch = onSearch) }
            item { TabLine(listOf("목록", "달력", "월별", "결산"), view.tab, vm::setTab) }
            item { SummaryStrip(sum, budget, if (yearly) "올해 잔액" else "잔액", onBudget) }
            // 확인할 알림이 있을 때만 배너
            if (pending.isNotEmpty() && !selecting) item { InboxBanner(pending, onInbox) }
            when (view.tab) {
                0 -> {
                    val groups = vm.groups(periodEntries)
                    if (groups.isEmpty()) item { Spacer(Modifier.height(10.dp)); EmptyNote("아직 기록이 없어요", "아래 + 버튼으로 첫 내역을 남겨보세요.") }
                    item { Spacer(Modifier.height(12.dp)) }
                    // 시안 ①: 한 장 안에 날짜로만 나눔 (날짜 합계는 달력 탭에서)
                    itemsIndexed(groups, key = { _, g -> g.date.toString() }) { i, g -> DayGroup(g.date, g.entries, iconOf, pick, first = i == 0, last = i == groups.lastIndex) }
                }
                1 -> {
                    if (!selecting) item { CalendarModeToggle(weekMode) { weekMode = it; vm.settings.calendarView = if (it) "week" else "month" } }
                    item {
                        Spacer(Modifier.height(10.dp))
                        if (weekMode) WeekCard(vm, data.entries, view.selected) else MonthCalendar(vm, month, view.selected, periodEntries)
                    }
                    val dayList = data.entries.filter { it.date == view.selected.toString() }
                    item { Spacer(Modifier.height(10.dp)) }
                    if (dayList.isEmpty()) item { EmptyNote("${view.selected.monthValue}월 ${view.selected.dayOfMonth}일", "이 날은 기록이 없어요.") }
                    else item { DayCard(view.selected, dayList, iconOf, pick) }
                    if (!selecting) item { MonthNotes(vm, month) }
                }
                2 -> item { Spacer(Modifier.height(10.dp)); YearList(vm, month.year, data.entries) }
                3 -> {
                    item { Spacer(Modifier.height(10.dp)); Settlement(periodEntries, data.categories, sum) }
                    item { MonthNotes(vm, month) }
                }
            }
        }
    }
}

/** 확인할 알림 배너 (대기 알림 있을 때만) */
@Composable
private fun InboxBanner(pending: List<kr.co.chagok.data.InboxEntity>, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val first = pending.first()
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).clip(RoundedCornerShape(20.dp)).background(c.ink)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)
        .semantics { contentDescription = "확인할 알림 ${pending.size}건, 눌러서 확인" }, verticalAlignment = Alignment.CenterVertically) {
        Box {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.pri), contentAlignment = Alignment.Center) { Icon(Icons.Bell, Color.White, 20.dp) }
            Box(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp).size(20.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Text("${pending.size}", color = c.pri, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("확인할 알림 ${pending.size}건", color = c.bg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(first.party.ifBlank { first.appName } + (if (first.amount > 0) " ${num(first.amount)}원" else "") + (if (pending.size > 1) " 외 ${pending.size - 1}건" else ""),
                color = c.bg.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Chevron, c.bg, 18.dp)
    }
}

/** 목록에서 누르기 · 꾹 누르기 동작 */
class Pick(val selected: Set<Long>, val onToggle: (EntryEntity) -> Unit, val onGroup: (List<Long>) -> Unit, val onEdit: (EntryEntity) -> Unit)

/** 여러 건 고르는 중 위쪽 줄 */
@Composable
private fun SelectHeader(count: Int, onClose: () -> Unit, onAll: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "선택 끝내기", onClose)
            Text("${count}건 선택", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onAll).padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text("전체 선택", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text("눌러서 더 고르기 · 날짜를 누르면 그날 전부", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, bottom = 2.dp))
    }
}

@Composable
private fun Header(label: String, unit: String, vm: LedgerViewModel, showToday: Boolean, onSearch: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { if (unit == "해") vm.moveYear(-1) else vm.moveMonth(-1) }
            .semantics { contentDescription = "이전 $unit" }, contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 20.dp) }
        Text(label, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { if (unit == "해") vm.moveYear(1) else vm.moveMonth(1) }
            .semantics { contentDescription = "다음 $unit" }, contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 20.dp) }
        Spacer(Modifier.weight(1f))
        if (showToday) {
            Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.card).clickable(role = Role.Button) { vm.goToday() }.padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center) { Text("오늘", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(8.dp))
        }
        IconButton(Icons.Search, "내역 찾기", onSearch, bg = c.card, size = 40.dp)
    }
}

/** 밑줄 글자 탭 (시안 ①) */
@Composable
private fun TabLine(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(Modifier.padding(horizontal = 12.dp)) {
            items.forEachIndexed { i, label ->
                val on = i == selected
                Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Tab) { onSelect(i) }.padding(horizontal = 8.dp)
                    .semantics { contentDescription = label + if (on) ", 선택됨" else "" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = if (on) c.ink else c.mut, fontSize = 15.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 7.dp))
                    Box(Modifier.width(28.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (on) c.pri else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

/** 요약 한 줄 (카드 없이): 지출 · 수입 | 오른쪽에 예산 (없으면 잔액), 아래 얇은 예산 막대 */
@Composable
private fun SummaryStrip(sum: Summary, budget: Long, balanceLabel: String, onBudget: () -> Unit) {
    val c = LocalAppColors.current
    val pct = if (budget > 0) (sum.expense * 100 / budget).toInt() else 0
    val left = budget - sum.expense
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp).clip(RoundedCornerShape(16.dp))
        .then(if (budget > 0) Modifier.clickable(role = Role.Button, onClick = onBudget)
            .semantics { contentDescription = "지출 ${won(sum.expense)}, 수입 ${won(sum.income)}, 예산 $pct%, " + (if (left >= 0) "${won(left)} 남음" else "${won(-left)} 초과") + ", 눌러서 예산 보기" } else Modifier)
        .padding(start = 0.dp, end = 10.dp, top = 2.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Stat("지출", num(sum.expense), c.pri, Modifier)
            Stat("수입", num(sum.income), c.inc, Modifier.padding(start = 4.dp))
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                if (budget > 0) {
                    Text("예산 $pct%", color = c.sub, fontSize = 12.sp)
                    Text(if (left >= 0) "${num(left)} 남음" else "${num(-left)} 초과", color = if (left >= 0) c.ink else c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 1.dp))
                } else {
                    Text(balanceLabel, color = c.sub, fontSize = 12.sp)
                    Text(num(kotlin.math.abs(sum.balance)), color = netColor(c, sum.balance), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 1.dp))
                }
            }
        }
        if (budget > 0) Box(Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.line)) {
            Box(Modifier.fillMaxWidth(pct.coerceIn(0, 100) / 100f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.pri))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, ink: Color, modifier: Modifier) {
    val c = LocalAppColors.current
    Column(modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.Start) {
        Text(label, color = c.sub, fontSize = 12.sp)
        // 큰 금액은 글자를 줄여 다 보이게
        Text(value, color = ink, fontSize = when { value.length <= 10 -> 19.sp; else -> 16.sp }, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
    }
}

/** 목록 탭: 날짜 묶음 하나 (여럿이 이어져 카드 한 장처럼 보임). 날짜 합계는 안 보임 */
@Composable
private fun DayGroup(date: LocalDate, list: List<EntryEntity>, iconOf: (EntryEntity) -> String, pick: Pick, first: Boolean, last: Boolean) {
    val c = LocalAppColors.current
    val selecting = pick.selected.isNotEmpty()
    val r = 22.dp
    val shape = RoundedCornerShape(topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp, bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(c.card).padding(top = if (first) 6.dp else 0.dp, bottom = if (last) 6.dp else 0.dp)) {
        if (!first) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().then(if (selecting) Modifier.clickable { pick.onGroup(list.map { it.id }) } else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${date.monthValue}.${date.dayOfMonth}", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(" " + date.format(DateTimeFormatter.ofPattern("E", Locale.KOREAN)), fontSize = 12.sp,
                color = when (date.dayOfWeek) { DayOfWeek.SUNDAY -> c.sunday; DayOfWeek.SATURDAY -> c.saturday; else -> c.sub })
            if (date == LocalDate.now()) Text(" · 오늘", color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        list.sortedWith(compareByDescending<EntryEntity> { it.time }.thenByDescending { it.id }).forEach { e -> EntryRow(e, iconOf(e), pick) }
    }
}

@Composable
fun DayCard(date: LocalDate, list: List<EntryEntity>, iconOf: (EntryEntity) -> String, pick: Pick) {
    val c = LocalAppColors.current
    val net = list.sumOf { it.incomeAmount } - list.sumOf { it.expenseAmount }
    val selecting = pick.selected.isNotEmpty()
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).card(c).padding(vertical = 4.dp)) {
        // 고르는 중에는 날짜를 누르면 그날 전부
        Row(Modifier.fillMaxWidth().then(if (selecting) Modifier.clickable { pick.onGroup(list.map { it.id }) } else Modifier)
            .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${date.monthValue}.${date.dayOfMonth}", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            val dow = date.dayOfWeek
            Text(" " + date.format(DateTimeFormatter.ofPattern("E", Locale.KOREAN)), fontSize = 13.sp,
                color = when (dow) { DayOfWeek.SUNDAY -> c.sunday; DayOfWeek.SATURDAY -> c.saturday; else -> c.sub })
            Spacer(Modifier.weight(1f))
            Text(num(kotlin.math.abs(net)) + "원", color = netColor(c, net, c.sub), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        list.sortedWith(compareByDescending<EntryEntity> { it.time }.thenByDescending { it.id }).forEach { e -> EntryRow(e, iconOf(e), pick) }
    }
}

@Composable
private fun EntryRow(e: EntryEntity, icon: String, pick: Pick) {
    val c = LocalAppColors.current
    val selecting = pick.selected.isNotEmpty()
    val on = e.id in pick.selected
    val view = androidx.compose.ui.platform.LocalView.current
    val title = e.note.ifBlank { e.counterparty.ifBlank { if (e.kind == Kind.TRANSFER) "이체" else e.subCategory.ifBlank { e.rootCategory } } }
    val meta = if (e.kind == Kind.TRANSFER) "${assetLabel(e.account)} → ${assetLabel(e.toAccount)}" + (if (e.fee > 0) " · 수수료 ${num(e.fee)}" else "")
    else e.category.ifBlank { "미분류" } // 지출 수단은 메인 목록에 표시하지 않음
    Row(
        Modifier.fillMaxWidth().background(if (on) c.priSoft else Color.Transparent)
            .combinedClickable(
                onClick = { if (selecting) pick.onToggle(e) else pick.onEdit(e) },
                onLongClick = { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); pick.onToggle(e) },
                onLongClickLabel = "여러 건 선택",
            ).padding(horizontal = 16.dp, vertical = 5.dp)
            .semantics { contentDescription = "$title ${won(e.amount)}" + (if (e.photoUri.isNotBlank()) ", 사진 있음" else "") + if (selecting) (if (on) ", 선택됨" else ", 선택 안 됨") else ", 수정" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.animation.AnimatedVisibility(selecting) {
            Box(Modifier.padding(end = 12.dp).size(24.dp).clip(CircleShape).background(if (on) c.pri else Color.Transparent)
                .then(if (on) Modifier else Modifier.border(2.dp, c.mut, CircleShape)), contentAlignment = Alignment.Center) {
                if (on) Text("✓", color = c.onPri, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        CategoryBadge(e.rootCategory, icon, e.kind, 32.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (e.photoUri.isNotBlank()) Box(Modifier.padding(start = 5.dp)) { Icon(Icons.Camera, c.mut, 14.dp) }
            }
            Text(meta + if (e.memo.isNotBlank()) " · ${e.memo}" else "", color = c.sub, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val (txt, col) = when (e.kind) {
            Kind.INCOME -> num(e.amount) to c.inc
            Kind.TRANSFER -> num(e.amount) to c.transfer
            else -> num(e.amount) to c.pri
        }
        Text(txt, color = col, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun MonthCalendar(vm: LedgerViewModel, month: YearMonth, selected: LocalDate, list: List<EntryEntity>) {
    val c = LocalAppColors.current
    val p = vm.periods
    val start = p.start(month); val end = p.end(month)
    val gridStart = p.weekStartOf(start)
    val weeks = ((ChronoUnit.DAYS.between(gridStart, end) / 7) + 1).toInt()
    val byDay = remember(list) { list.groupBy { it.date } }
    val names = listOf("일", "월", "화", "수", "목", "금", "토")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            for (i in 0 until 7) {
                val d = (p.weekStart + i) % 7
                Text(names[d], Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = when (d) { 0 -> c.sunday; 6 -> c.saturday; else -> c.sub })
            }
        }
        for (w in 0 until weeks) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val day = gridStart.plusDays((w * 7 + i).toLong())
                    val inside = !day.isBefore(start) && !day.isAfter(end)
                    val items = byDay[day.toString()].orEmpty()
                    val inc = items.sumOf { it.incomeAmount }; val exp = items.sumOf { it.expenseAmount }
                    val sel = day == selected
                    val dow = day.dayOfWeek.value % 7
                    Column(
                        Modifier.weight(1f).height(60.dp).padding(1.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) c.priSoft else Color.Transparent)
                            .clickable { vm.select(day) }.alpha(if (inside) 1f else 0.4f)
                            .semantics { contentDescription = "${day.monthValue}월 ${day.dayOfMonth}일" + (if (inc > 0) " 수입 ${won(inc)}" else "") + (if (exp > 0) " 지출 ${won(exp)}" else "") },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.padding(top = 5.dp).size(22.dp).clip(CircleShape).background(if (sel) c.pri else Color.Transparent), contentAlignment = Alignment.Center) {
                            Text(day.dayOfMonth.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = if (sel) c.onPri else when (dow) { 0 -> c.sunday; 6 -> c.saturday; else -> c.ink })
                        }
                        if (inc > 0) Text(short(inc), color = c.inc, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (exp > 0) Text(short(exp), color = c.pri, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** 합계: +면 파란색, -면 코랄 */
internal fun netColor(c: kr.co.chagok.ui.theme.AppColors, v: Long, zero: Color = c.ink): Color = when { v > 0 -> c.inc; v < 0 -> c.pri; else -> zero }

private fun short(v: Long): String = when {
    v >= 100_000_000 -> String.format(Locale.US, "%.1f억", v / 100_000_000.0).replace(".0억", "억")
    v >= 1_000_000 -> String.format(Locale.US, "%.1f만", v / 10_000.0).replace(".0만", "만")
    else -> num(v)
}

@Composable
private fun YearList(vm: LedgerViewModel, year: Int, all: List<EntryEntity>) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(vertical = 6.dp)) {
        for (m in 12 downTo 1) {
            val ym = YearMonth.of(year, m)
            val s = vm.summary(vm.inPeriod(all, ym))
            Row(Modifier.fillMaxWidth().clickable { vm.openMonth(ym) }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(72.dp)) {
                    Text("${m}월", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    val st = vm.periods.start(ym); val en = vm.periods.end(ym)
                    Text("${st.monthValue}.${st.dayOfMonth}~${en.monthValue}.${en.dayOfMonth}", color = c.mut, fontSize = 11.sp)
                }
                Text(num(s.income), Modifier.weight(1f), textAlign = TextAlign.End, color = c.inc, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(num(s.expense), color = c.pri, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(num(kotlin.math.abs(s.balance)), color = netColor(c, s.balance, c.mut), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun Settlement(list: List<EntryEntity>, categories: List<CategoryEntity>, sum: Summary) {
    val c = LocalAppColors.current
    val byRoot = list.filter { it.kind != Kind.INCOME && it.expenseAmount > 0 }
        .groupBy { if (it.kind == Kind.TRANSFER) "이체 수수료" else it.rootCategory.ifBlank { "미분류" } }
        .mapValues { (_, l) -> l.sumOf { it.expenseAmount } }.toList().sortedByDescending { it.second }
    val icons = categories.filter { it.isRoot && !it.income }.associate { it.name to it.icon }
    if (byRoot.isEmpty()) { EmptyNote("지출이 없어요", "이 기간에는 지출 기록이 없어요."); return }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("분류별 지출", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
        byRoot.forEach { (root, v) ->
            val pct = if (sum.expense > 0) (v * 100 / sum.expense).toInt() else 0
            val (_, fg) = tone(c, root, 0)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(root, icons[root] ?: "", if (root == "이체 수수료") 2 else 0)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Row {
                        Text(root, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(" $pct%", color = c.sub, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Text(num(v), color = c.pri, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 7.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.line)) {
                        Box(Modifier.fillMaxWidth(pct.coerceIn(1, 100) / 100f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(fg))
                    }
                }
            }
        }
    }
}
