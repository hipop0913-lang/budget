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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
    val today = LocalDate.now()
    val current = !yearly && vm.periods.period(today) == month
    val daysLeft = if (current) ChronoUnit.DAYS.between(today, vm.periods.end(month)) + 1 else 0L
    // 이번 달이면 위 요약은 오늘까지 쓴 돈만, 오늘 뒤 날짜(할부·예약)는 '다가올 내역'으로 따로 (0.43.0 시안 2-②)
    val todayKey = today.toString()
    val upcoming = if (current) periodEntries.filter { it.date > todayKey } else emptyList()
    val heroSum = if (upcoming.isEmpty()) sum else vm.summary(periodEntries.filter { it.date <= todayKey })
    // 홈 '쓸 수 있는 돈'과 같은 숫자가 되게 아직 내역이 안 된 정기 · 할부 지출도 미리 뺌 (0.44.0)
    val recur by vm.recur.collectAsStateWithLifecycle()
    val planned = remember(recur, month, current) {
        val s = vm.periods.start(month); val e = vm.periods.end(month)
        waitingExpenses(kr.co.chagok.ui.recur.PlanCalc.plan(recur, s, e, today), s, e, current).sumOf { it.amount }
    }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val pending by vm.pendingInbox.collectAsStateWithLifecycle()
    val selecting = selection.isNotEmpty()
    val pick = Pick(selection, { vm.toggleSelect(it.id) }, { ids -> vm.toggleGroup(ids) }, onEdit)

    Column(
        Modifier.fillMaxSize().background(c.bg),
    ) {
        // 달력 탭: 위는 고정, 달력이 목록을 따라 접힘
        if (view.tab == 1) {
            if (selecting) SelectHeader(selection.size, { vm.clearSelection() }) { vm.selectAll(periodEntries.map { it.id }) }
            else Header(label = if (yearly) "${month.year}년" else if (month.year == LocalDate.now().year) "${month.monthValue}월" else "${month.year}년 ${month.monthValue}월", unit = if (yearly) "해" else "달", vm = vm, showToday = month != vm.periods.period(LocalDate.now()), onSearch = onSearch)
            TabPills(listOf("목록", "달력", "월별", "결산"), view.tab, vm::setTab)
            CalendarPane(vm, data.entries, month, view.selected, periodEntries, budget, heroSum.expense, sum.expense - heroSum.expense, iconOf, pick, bottom, pending, onInbox)
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom.calculateBottomPadding() + 96.dp)) {
            if (selecting) item { SelectHeader(selection.size, { vm.clearSelection() }) { vm.selectAll(periodEntries.map { it.id }) } }
            else item { Header(label = if (yearly) "${month.year}년" else if (month.year == LocalDate.now().year) "${month.monthValue}월" else "${month.year}년 ${month.monthValue}월", unit = if (yearly) "해" else "달", vm = vm, showToday = month != vm.periods.period(LocalDate.now()), onSearch = onSearch) }
            item { TabPills(listOf("목록", "달력", "월별", "결산"), view.tab, vm::setTab) }
            item { SummaryHero(heroSum, label = if (yearly) "${month.year}년 지출" else if (current) "이번 달 지출" else "${month.monthValue}월 지출",
                budgetLabel = if (current) "이번 달 쓸 수 있는 돈" else "${month.monthValue}월 예산", budget, daysLeft, upcoming.sumOf { it.expenseAmount }, planned, onBudget) }
            // 확인할 알림이 있을 때만 배너
            if (pending.isNotEmpty() && !selecting) item { InboxBanner(pending.size, onInbox) }
            when (view.tab) {
                0 -> {
                    val all = vm.groups(periodEntries)
                    // 이번 달이면 오늘은 맨 위 따로 (0.41.0 시안 ②), 나머지 날은 한 장 안에 날짜로만 나눔
                    val todayList = if (current) all.firstOrNull { it.date == today }?.entries.orEmpty() else emptyList()
                    val groups = if (current) all.filter { it.date < today } else all
                    val ahead = if (current) all.filter { it.date > today }.reversed() else emptyList()
                    item { Spacer(Modifier.height(12.dp)) }
                    if (current) item(key = "today") { TodayCard(today, todayList, iconOf, pick) }
                    if (ahead.isNotEmpty()) item(key = "ahead") { AheadCard(today, ahead, iconOf, pick) }
                    if (all.isEmpty() && !current) item { EmptyNote("아직 기록이 없어요", "아래 + 버튼으로 첫 내역을 남겨보세요.") }
                    itemsIndexed(groups, key = { _, g -> g.date.toString() }) { i, g -> DayGroup(g.date, g.entries, iconOf, pick, first = i == 0, last = i == groups.lastIndex, total = dayTotal(g.entries), count = true) }
                }
                1 -> {}
                2 -> item { Spacer(Modifier.height(10.dp)); YearList(vm, month.year, data.entries) }
                3 -> {
                    item { Spacer(Modifier.height(10.dp)); Settlement(periodEntries, data.categories, sum) }
                    item { MonthNotes(vm, month) }
                }
            }
        }
    }
}

/** 확인할 거래 알림 카드 (홈 · 달력 탭 같은 모양, 대기 알림 있을 때만) */
@Composable
internal fun InboxBanner(count: Int, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c, 18.dp).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) { contentDescription = "확인할 거래 알림 ${count}건, 눌러서 확인" },
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Bell, c.pri, 22.dp)
        Text("확인할 거래 알림", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp))
        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(c.pri).padding(horizontal = 10.dp, vertical = 3.dp)) {
            Text("${count}건", color = c.onPri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        Icon(Icons.Right, c.sub, 18.dp)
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

/** 알약 탭 (위쪽 시안 ①) */
@Composable
private fun TabPills(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalAppColors.current
    val track = if (c.dark) c.card else c.line
    val on = if (c.dark) Color(0xFF3A3E47) else c.card
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).clip(RoundedCornerShape(15.dp)).background(track).padding(3.dp)) {
        items.forEachIndexed { i, label ->
            val sel = i == selected
            Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) on else Color.Transparent)
                .clickable(role = Role.Tab) { onSelect(i) }.semantics { contentDescription = label + if (sel) ", 선택됨" else "" },
                contentAlignment = Alignment.Center) {
                Text(label, color = if (sel) c.ink else c.mut, fontSize = 15.sp, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold)
            }
        }
    }
}

/**
 * 요약. 예산이 있으면 남은 돈을 크게 (0.43.0 시안 1-③): "11만원 남았어요", 막대, 쓴 돈 · 하루에 쓸 수 있는 돈.
 * 남은 돈 = 홈 '쓸 수 있는 돈': 예산 − 오늘까지 쓴 돈 − 다가올 내역(오늘 뒤 날짜) − 아직 내역이 안 된 정기 · 할부 (0.44.0). 예산이 없으면 지출을 크게, 수입과 차이는 문장으로.
 * 누르면 예산 화면.
 */
@Composable
private fun SummaryHero(sum: Summary, label: String, budgetLabel: String, budget: Long, daysLeft: Long, upcoming: Long, planned: Long, onBudget: () -> Unit) {
    val c = LocalAppColors.current
    val used = sum.expense + upcoming + planned
    val pct = if (budget > 0) (used * 100 / budget).toInt() else 0
    val left = budget - used
    val gap = sum.balance
    val gapText = when { gap < 0 && sum.income > 0 -> "수입보다 ${num(-gap)}원 더 씀"; gap > 0 -> "${num(gap)}원 남음"; else -> "" }
    val perDay = if (budget > 0 && left > 0 && daysLeft > 0) "하루 ${shortWon(left / daysLeft)}원씩 · ${daysLeft}일" else ""
    val aheadText = when {
        budget > 0 && upcoming + planned > 0 -> "지출 예정 ${num(upcoming + planned)}원도 빼고 셌어요"
        budget <= 0 && upcoming > 0 -> "다가올 내역 ${num(upcoming)}원은 따로 세요"
        else -> ""
    }
    val amount = num(sum.expense)
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp).clip(RoundedCornerShape(18.dp))
        .then(if (budget > 0) Modifier.clickable(role = Role.Button, onClick = onBudget) else Modifier)
        .semantics(mergeDescendants = true) {
            contentDescription = if (budget > 0) "$budgetLabel ${won(budget)} 중 " + (if (left >= 0) "${won(left)} 남음" else "${won(-left)} 넘음") +
                ", 쓴 돈 ${won(sum.expense)}" + (if (perDay.isNotEmpty()) ", $perDay" else "") + (if (aheadText.isNotEmpty()) ", $aheadText" else "") + ", 눌러서 예산 보기"
            else "$label ${won(sum.expense)}, 수입 ${won(sum.income)}" + (if (gapText.isNotEmpty()) ", $gapText" else "") + if (aheadText.isNotEmpty()) ", $aheadText" else ""
        }
        .padding(horizontal = 12.dp, vertical = 6.dp)) {
        if (budget > 0) {
            Text(budgetLabel, color = c.sub, fontSize = 13.sp)
            Row(Modifier.padding(top = 2.dp)) {
                Text(shortWon(kotlin.math.abs(left)) + "원", color = if (left < 0) c.pri else c.ink, fontSize = 34.sp, fontWeight = FontWeight.Black, maxLines = 1,
                    softWrap = false, modifier = Modifier.alignByBaseline())
                Text(if (left < 0) " 넘었어요" else " 남았어요", color = if (left < 0) c.pri else c.ink, fontSize = 19.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.alignByBaseline().padding(start = 2.dp))
            }
            Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.line)) {
                Box(Modifier.fillMaxWidth(pct.coerceIn(0, 100) / 100f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.pri))
            }
            Row(Modifier.padding(top = 7.dp)) {
                Text(buildAnnotatedString {
                    append("쓴 돈 ")
                    withStyle(SpanStyle(color = c.pri, fontWeight = FontWeight.Bold)) { append("${num(sum.expense)}원") }
                }, color = c.sub, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(perDay, color = c.sub, fontSize = 12.sp)
            }
        } else {
            Text(label, color = c.sub, fontSize = 13.sp)
            Row(Modifier.padding(top = 2.dp)) {
                // 큰 금액은 글자를 줄여 다 보이게
                Text(amount, color = c.pri, fontSize = if (amount.length <= 11) 34.sp else 28.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
                    modifier = Modifier.alignByBaseline())
                Text("원", color = c.pri, fontSize = 21.sp, fontWeight = FontWeight.Black, modifier = Modifier.alignByBaseline().padding(start = 2.dp))
            }
            Text(buildAnnotatedString {
                append("수입 ")
                withStyle(SpanStyle(color = c.inc, fontWeight = FontWeight.Bold)) { append("${num(sum.income)}원") }
                if (gapText.isNotEmpty()) { append(" · "); withStyle(SpanStyle(color = c.ink, fontWeight = FontWeight.Bold)) { append(gapText) } }
            }, color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        if (aheadText.isNotEmpty()) Text(aheadText, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

/** 날짜 "12.7." 은 먹색 굵게, 요일은 일요일 코랄 · 토요일 파랑 · 나머지 회색 (목록 · 오늘 카드 · 달력 같은 표기) */
@Composable
internal fun DateText(date: LocalDate, size: androidx.compose.ui.unit.TextUnit) {
    val c = LocalAppColors.current
    Text("${date.monthValue}.${date.dayOfMonth}.", color = c.ink, fontSize = size, fontWeight = FontWeight.Bold)
    Text(" " + date.format(DateTimeFormatter.ofPattern("E", Locale.KOREAN)), fontSize = size,
        color = when (date.dayOfWeek) { DayOfWeek.SUNDAY -> c.sunday; DayOfWeek.SATURDAY -> c.saturday; else -> c.sub })
}

/** 그날 지출 · 수입 합계 */
internal fun dayTotal(list: List<EntryEntity>): Pair<Long, Long> = list.sumOf { it.expenseAmount } to list.sumOf { it.incomeAmount }

/** 목록 탭: 날짜 묶음 하나 (여럿이 이어져 카드 한 장처럼 보임). count 면 "· 3건" 과 그날 합계 */
@Composable
internal fun DayGroup(date: LocalDate, list: List<EntryEntity>, iconOf: (EntryEntity) -> String, pick: Pick, first: Boolean, last: Boolean,
                      total: Pair<Long, Long>? = null, high: Boolean = false, count: Boolean = false) {
    val c = LocalAppColors.current
    val selecting = pick.selected.isNotEmpty()
    val r = 22.dp
    val shape = RoundedCornerShape(topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp, bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(shape).background(c.card).padding(top = if (first) 6.dp else 0.dp, bottom = if (last) 6.dp else 0.dp)) {
        if (!first) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().then(if (selecting) Modifier.clickable { pick.onGroup(list.map { it.id }) } else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            DateText(date, if (count) 13.sp else 12.sp)
            if (count) Text(" · ${list.size}건", color = c.sub, fontSize = 13.sp)
            if (date == LocalDate.now()) Text(" · 오늘", color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (high) Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp)).background(c.pri).padding(horizontal = 6.dp, vertical = 1.dp)) {
                Text("많이 씀", color = c.onPri, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
            // 달력 탭에서만 그날 합계
            if (total != null) {
                Spacer(Modifier.weight(1f))
                val unit = if (count) "원" else ""
                val size = if (count) 13.sp else 12.sp
                if (total.first > 0) Text(num(total.first) + unit, color = c.pri, fontSize = size, fontWeight = if (count) FontWeight.ExtraBold else FontWeight.Bold)
                if (total.second > 0) Text(num(total.second) + unit, color = c.inc, fontSize = size, fontWeight = if (count) FontWeight.ExtraBold else FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        list.sortedWith(compareByDescending<EntryEntity> { it.time }.thenByDescending { it.id }).forEach { e -> EntryRow(e, iconOf(e), pick) }
    }
}

/** 목록 맨 위 오늘 카드: 코럴 테두리, 오늘 합계, 내역마다 시각. 오늘 내역이 없어도 보임 */
@Composable
internal fun TodayCard(date: LocalDate, list: List<EntryEntity>, iconOf: (EntryEntity) -> String, pick: Pick) {
    val c = LocalAppColors.current
    val selecting = pick.selected.isNotEmpty()
    val exp = list.sumOf { it.expenseAmount }
    val inc = list.sumOf { it.incomeAmount }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).clip(shape).background(c.card).border(1.5.dp, c.pri, shape).padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().then(if (selecting && list.isNotEmpty()) Modifier.clickable { pick.onGroup(list.map { it.id }) } else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically) {
            Text("오늘", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(end = 8.dp))
            DateText(date, 13.sp)
            if (list.isNotEmpty()) Text(" · ${list.size}건", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            if (list.isNotEmpty() && (exp > 0 || inc == 0L)) Text(won(exp), color = if (exp > 0) c.pri else c.sub, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            if (inc > 0) Text(won(inc), color = c.inc, fontSize = if (exp > 0) 13.sp else 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
        }
        if (list.isEmpty()) Text("오늘은 아직 없어요", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        list.sortedWith(compareByDescending<EntryEntity> { it.time }.thenByDescending { it.id }).forEach { e -> EntryRow(e, iconOf(e), pick, showTime = true) }
    }
}

/** 오늘 뒤 날짜 내역 (할부 · 예약): 오늘 카드 아래 흐린 카드, 가까운 날부터, 날짜마다 D-n (0.43.0 시안 2-②) */
@Composable
internal fun AheadCard(today: LocalDate, groups: List<kr.co.chagok.ui.DayGroup>, iconOf: (EntryEntity) -> String, pick: Pick) {
    val c = LocalAppColors.current
    val selecting = pick.selected.isNotEmpty()
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth()) {
    Text("다가올 내역", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 26.dp, bottom = 6.dp, top = 2.dp))
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).clip(shape).border(1.dp, c.line, shape)
        .alpha(0.62f).padding(vertical = 6.dp)) {
        groups.forEachIndexed { i, g ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().then(if (selecting) Modifier.clickable { pick.onGroup(g.entries.map { it.id }) } else Modifier)
                .padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                DateText(g.date, 13.sp)
                Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(6.dp)).background(c.sub).padding(horizontal = 5.dp)) {
                    Text("D-${ChronoUnit.DAYS.between(today, g.date)}", color = c.card, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.weight(1f))
                val (exp, inc) = dayTotal(g.entries)
                if (exp > 0) Text(num(exp) + "원", color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                if (inc > 0) Text(num(inc) + "원", color = c.inc, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            }
            g.entries.sortedWith(compareByDescending<EntryEntity> { it.time }.thenByDescending { it.id }).forEach { e -> EntryRow(e, iconOf(e), pick) }
        }
    }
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
private fun EntryRow(e: EntryEntity, icon: String, pick: Pick, showTime: Boolean = false) {
    val c = LocalAppColors.current
    val selecting = pick.selected.isNotEmpty()
    val on = e.id in pick.selected
    val view = androidx.compose.ui.platform.LocalView.current
    val title = e.note.ifBlank { e.counterparty.ifBlank { if (e.kind == Kind.TRANSFER) "이체" else e.subCategory.ifBlank { e.rootCategory } } }
    val meta = if (e.kind == Kind.TRANSFER) "${assetLabel(e.account)} → ${assetLabel(e.toAccount)}" + (if (e.fee > 0) " · 수수료 ${num(e.fee)}" else "")
    else e.category.ifBlank { "미분류" } + (if (e.points > 0) " · 포인트 ${num(e.points)}" else "") // 지출 수단은 메인 목록에 표시하지 않음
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
        // 가족 가계부: 내가 쓴 건 표시 없이, 다른 사람이 쓴 줄에만 동그라미 (0.43.0 시안 4-①)
        val author = kr.co.chagok.ui.common.LocalAuthors.current[e.createdBy]?.takeIf { e.createdBy != kr.co.chagok.ui.common.LocalOwnership.current.me }
        Box {
            CategoryBadge(e.rootCategory, icon, e.kind, 32.dp)
            if (author != null) kr.co.chagok.ui.common.AuthorDot(author, Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (e.photoUri.isNotBlank()) Box(Modifier.padding(start = 5.dp)) { Icon(Icons.Camera, c.mut, 14.dp) }
            }
            Text((if (showTime && e.time.isNotBlank()) "${e.time.take(5)} · " else "") + meta + if (e.memo.isNotBlank()) " · ${e.memo}" else "", color = c.sub, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val (txt, col) = when (e.kind) {
            Kind.INCOME -> num(e.amount) to c.inc
            Kind.TRANSFER -> num(e.amount) to c.transfer
            else -> num(e.amount) to c.pri
        }
        Text(txt, color = col, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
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
    // 처음 기록한 달 전 · 아직 안 온 달은 0원 줄을 쭉 늘어놓지 않음 (기록이 있으면 보임, 0.49.10)
    val first = all.minOfOrNull { it.date } ?: "9999-12-31"
    val nowEnd = vm.periods.end(vm.periods.period(java.time.LocalDate.now())).toString()
    val months = (12 downTo 1).map { YearMonth.of(year, it) }.filter { ym ->
        vm.inPeriod(all, ym).isNotEmpty() || (vm.periods.end(ym).toString() >= first && vm.periods.start(ym).toString() <= nowEnd)
    }
    if (months.isEmpty()) { EmptyNote("기록이 없어요", "${year}년에는 기록이 없어요."); return }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(vertical = 6.dp)) {
        for (ym in months) {
            val m = ym.monthValue
            // 이번 달은 오늘까지 쓴 돈만 (앞날짜로 미리 적은 건 지출 예정, 홈 · 목록과 같은 숫자, 0.50.0)
            val todayKey = java.time.LocalDate.now().toString()
            val inM = vm.inPeriod(all, ym)
            val s = vm.summary(if (vm.periods.start(ym).toString() <= todayKey && todayKey <= vm.periods.end(ym).toString()) inM.filter { it.date <= todayKey } else inM)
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
