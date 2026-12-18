package kr.co.chagok.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Insights
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.assetLabel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.recur.PlanCalc
import kr.co.chagok.ui.recur.PlanItem
import kr.co.chagok.ui.recur.PlanStatus
import kr.co.chagok.ui.stats.StatsCalc
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.YearMonth

/** 아직 내역이 안 된 일정 (예정 지출로 셈). 입력됨 · 건너뜀은 빠짐 */
internal val WAITING = setOf(PlanStatus.TODAY, PlanStatus.SOON, PlanStatus.LATER, PlanStatus.CONFIRM)

/**
 * 홈 대시보드 (0.30.0 시안 첫 번째, 명세 3.2).
 * 위에서부터: 로고 · 검색 · 알림 · 더보기 → 달 고르기 → 이번 달 지출 요약 → 확인할 알림(있을 때만) → 지출 예정(정기·할부) → 최근 내역.
 * 숫자는 모두 실제 자료에서 계산 (Insights · PlanCalc).
 */
@Composable
fun Dashboard(
    vm: LedgerViewModel, bottom: PaddingValues,
    onSearch: () -> Unit, onInbox: () -> Unit, onMore: () -> Unit, onBudget: () -> Unit, onRecur: () -> Unit,
    onOccurrence: (PlanItem) -> Unit,
    onAllEntries: () -> Unit, onEdit: (EntryEntity) -> Unit,
) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val recur by vm.recur.collectAsStateWithLifecycle()
    val pending by vm.pendingInbox.collectAsStateWithLifecycle()
    val month = view.month
    val today = LocalDate.now()
    val start = vm.periods.start(month); val end = vm.periods.end(month)
    val current = vm.periods.period(today) == month
    val future = start.isAfter(today)
    var picking by remember { mutableStateOf(false) }

    val periodEntries = remember(data.entries, month, vm.periods) { vm.inPeriod(data.entries, month) }
    // 이번 달 지출 = 오늘까지 쓴 돈. 오늘 뒤 날짜 내역(미리 적은 할부 등)은 '지출 예정'으로 (달력 탭 '쓴 돈'과 같게, 0.49.10)
    val ahead = if (current) periodEntries.filter { it.date > today.toString() } else emptyList()
    val spent = periodEntries.sumOf { it.expenseAmount } - ahead.sumOf { it.expenseAmount }
    val plan = remember(recur, start, end) { PlanCalc.plan(recur, start, end, today) }
    // 예정 지출: 지금 · 다음 기간만 (지난 기간엔 의미 없음). 이체 · 수입 일정은 소비가 아니라 뺌
    val waiting = waitingExpenses(plan, start, end, current || future)
    val budgetsOfMonth = data.budgets.filter { it.month == month.toString() }
    val b = Insights.budget(spent, budgetsOfMonth.firstOrNull { it.category.isEmpty() }?.amount ?: 0, budgetsOfMonth.filter { it.category.isNotEmpty() }.sumOf { it.amount },
        waiting.sumOf { it.amount } + ahead.sumOf { it.expenseAmount }, waiting.any { it.approx }, start, end, today)
    val cmp = remember(data.entries, month, vm.periods) {
        Insights.compare(data.entries, month, { vm.periods.start(it) to vm.periods.end(it) }, StatsCalc::rootOf, today, sameDay = false)
    }
    // 지출 예정 (0.50.0): 위 카드 '지출 예정'과 같은 돈 = 이번 달 아직 내역이 안 된 정기 · 할부 + 앞날짜로 미리 적은 내역.
    // 날짜 순으로 4줄까지, 칸이 남으면 다음 달 건(40일 안)을 흐리게 이어 붙임
    val nowStart = vm.periods.start(vm.periods.period(today)); val nowEnd = vm.periods.end(vm.periods.period(today))
    val nowWaiting = remember(recur, nowStart, nowEnd) { waitingExpenses(PlanCalc.plan(recur, nowStart, nowEnd, today), nowStart, nowEnd, true) }
    val nowLater = remember(data.entries, nowEnd) {
        val t = today.toString(); val e = nowEnd.toString()
        data.entries.filter { it.date > t && it.date <= e && it.expenseAmount > 0 }
    }
    val nextItems = remember(recur, today, nowEnd) {
        PlanCalc.plan(recur, today, today.plusDays(40), today).items.filter { it.status in WAITING && it.kind == Kind.EXPENSE && !it.written && it.date.isAfter(nowEnd) }
    }
    val soon = upcomingRows(nowWaiting, nowLater, nextItems, 4)
    val soonSum = nowWaiting.sumOf { it.amount } + nowLater.sumOf { it.expenseAmount }
    val soonTotal = if (soonSum > 0) "이번 달 " + (if (nowWaiting.any { it.approx }) "약 " else "") + num(soonSum) + "원" else ""
    val nextLabel = "${vm.periods.period(nowEnd.plusDays(1)).monthValue}월"
    val recent = remember(data.entries, month, vm.periods) {
        val t = today.toString()
        vm.inPeriod(data.entries, month).filter { it.date <= t }.take(5)
    }
    // 확인 안 한 정기지출 (날짜가 지났는데 아직 입력 안 함): 지출 예정에서 '미확인'으로 표시 (0.44.0 시안 ①)
    val unconfirmed = remember(recur, today) {
        PlanCalc.plan(recur, today, today.plusDays(40), today).items.count { it.status == PlanStatus.CONFIRM && it.date.isBefore(today) && it.kind != Kind.INCOME }
    }
    var spendOpen by remember { mutableStateOf(vm.settings.homeSpendOpen) }
    // ⑤ 분류 예산 경고 (0.51.0): 80% 넘은 분류만. 예산 화면과 같은 셈 (정기지출이 만든 내역은 뺌, 이번 달은 오늘까지)
    val catWarn = remember(data.entries, data.budgets, recur, month, vm.periods) {
        if (future) emptyList() else {
            val fixedIds = recur.runs.filter { it.entryId > 0 }.map { it.entryId }.toSet()
            val t = today.toString()
            val loose = periodEntries.filter { it.id !in fixedIds && (!current || it.date <= t) }
            budgetWarnings(budgetsOfMonth.filter { it.category.isNotEmpty() }.map { it.category to it.amount }, loose)
        }
    }
    // ⑥ 지난 달 결산 (0.51.0): 기간 첫 5일 동안만, 닫으면 그 달은 끝. 미리보기 앱은 비교용이라 날짜와 상관없이 띄움
    val context = androidx.compose.ui.platform.LocalContext.current
    val preview = context.packageName.endsWith(".preview") || forceReview
    val lastMonth = month.minusMonths(1)
    var closeTick by remember { mutableStateOf(0) }
    val reviewClosed = closeTick.let { vm.settings.reviewClosed }
    val showReview = current && reviewClosed != lastMonth.toString() && (preview || today.isBefore(start.plusDays(5)))
    val review = remember(data.entries, data.budgets, lastMonth, vm.periods, showReview) {
        if (!showReview) null else monthReview(data.entries, data.budgets, lastMonth, { vm.periods.start(it) to vm.periods.end(it) })
    }
    val icons = remember(data.categories) { data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon } }

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = bottom.calculateBottomPadding() + 104.dp)) {
        // 1) 로고 · 검색 · 알림 · 더보기
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(kr.co.chagok.ui.common.MoaLogo.vector(c.ink, c.pri, 17f), contentDescription = "moa.",
                    modifier = Modifier.semantics { heading() })
                Spacer(Modifier.weight(1f))
                IconButton(Icons.Search, "내역 찾기", onSearch, size = 48.dp)
                Box {
                    IconButton(Icons.Bell, if (pending.isEmpty()) "확인할 거래 알림" else "확인할 거래 알림 ${pending.size}건", onInbox, size = 48.dp)
                    if (pending.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(9.dp).clip(CircleShape).background(c.pri))
                }
                IconButton(Icons.Gear, "더보기 (가족 · 설정 · 백업)", onMore, size = 48.dp)
            }
        }
        // 2) 달 고르기
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { vm.moveMonth(-1) }.semantics { contentDescription = "이전 달" },
                    contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 20.dp) }
                Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { picking = true }
                    .semantics { contentDescription = "${month.year}년 ${month.monthValue}월, 눌러서 달 고르기" }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("${month.year}년 ${month.monthValue}월", color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text(" ▾", color = c.sub, fontSize = 14.sp)
                    if (!current) Text(if (future) "  다음 달" else "  지난 달", color = c.mut, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { vm.moveMonth(1) }.semantics { contentDescription = "다음 달" },
                    contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 20.dp) }
            }
        }
        // 3) 이번 달 지출 요약
        item { SpendCard(b, cmp, current, future, month, onBudget, spendOpen) { spendOpen = !spendOpen; vm.settings.homeSpendOpen = spendOpen } }
        if (catWarn.isNotEmpty()) item { CategoryWarnCard(catWarn, icons, onBudget) }
        review?.let { r -> item { ReviewCard(r) { vm.settings.reviewClosed = r.month.toString(); closeTick++ } } }
        // 4) 확인할 거래 알림 (0건이면 숨김)
        if (pending.isNotEmpty()) item { InboxBanner(pending.size, onInbox) }
        // 5) 지출 예정(정기·할부)
        item {
            Section("지출 예정", Icons.Calendar, "전체 보기", onRecur, badge = if (unconfirmed > 0) "미확인 $unconfirmed" else "", total = soonTotal) {
                if (soon.rows.isEmpty()) Text("예정된 정기지출 · 할부가 없어요", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                var prevHead = false
                soon.rows.forEachIndexed { i, x ->
                    if (i > 0 && !prevHead) Line()
                    prevHead = x.next == SoonKind.HEAD
                    when {
                        x.next == SoonKind.HEAD -> Text(nextLabel, color = c.mut, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                        x.entry != null -> LaterRow(x.entry, today) { onEdit(x.entry) }
                        x.item != null -> UpcomingRow(x.item, today, dim = x.next == SoonKind.ROW) { onOccurrence(x.item) }
                    }
                }
                if (soon.more > 0) Text("이번 달 ${soon.more}건 더 있어요", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onRecur).padding(vertical = 12.dp))
            }
        }
        // 6) 최근 내역
        item {
            Section("최근 내역", Icons.Rows, "전체 보기", onAllEntries) {
                if (recent.isEmpty()) Text(if (future) "아직 오지 않은 달이에요" else "이 달에는 기록이 없어요. 아래 + 로 남겨 보세요", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                recent.forEachIndexed { i, e -> if (i > 0) Line(); RecentRow(e, icons[(if (e.kind == Kind.INCOME) "1:" else "0:") + e.rootCategory] ?: "") { onEdit(e) } }
            }
        }
    }
    if (picking) MonthPicker(month, onPick = { m -> vm.showMonth(m); picking = false }) { picking = false }
}

/**
 * 지출 요약 카드 (0.44.0 시안 ①): 큰 지출 · 이전 6개월 평균 대비(+ 파랑, - 코랄) · 예산 막대
 * → 쓸 수 있는 돈 (남은 예산 − 지출 예정). 누르면 남은 예산 · 지출 예정이 펼쳐짐 (기본 접음, 상태 기억)
 * → 하루에 쓸 수 있는 돈 (녹색 금액).
 */
@Composable
private fun SpendCard(b: Insights.Budget, cmp: Insights.Compare, current: Boolean, future: Boolean, month: YearMonth, onBudget: () -> Unit,
                      open: Boolean, onToggle: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).card(c, 18.dp).clickable(role = Role.Button, onClick = onBudget).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(if (current) "이번 달 지출" else "${month.monthValue}월 지출", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(num(b.spent) + "원", color = c.pri, fontSize = if (num(b.spent).length <= 9) 30.sp else 26.sp, fontWeight = FontWeight.Black, maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp))
            }
            if (cmp.months > 0 && !future) {
                Column(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(12.dp)).background(c.card2).padding(horizontal = 10.dp, vertical = 6.dp)
                    .semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.End) {
                    Text("이전 ${cmp.months}개월 평균 대비", color = c.sub, fontSize = 11.sp)
                    // 늘면 수입 색(파랑), 줄면 지출 색(코랄)
                    Text(Insights.pctLabel(cmp.pct, cmp.now > 0 && cmp.avg == 0L) + if (cmp.diff > 0) " ↑" else if (cmp.diff < 0) " ↓" else "",
                        color = if (cmp.diff > 0) c.inc else if (cmp.diff < 0) c.pri else c.sub, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        if (b.budget == null) {
            // 예산 없으면 0% 대신 정하기
            Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("예산 없음", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("예산 정하기", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            }
            return@Column
        }
        Text((if (b.fromCategories) "분류 예산 합계 " else "월 예산 ") + num(b.budget) + "원", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        val pct = b.usedPct ?: 0.0
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.card2)) {
                if (pct > 0) Box(Modifier.fillMaxWidth((pct / 100).toFloat().coerceIn(0.02f, 1f)).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.pri))
            }
            Text("%.1f%%".format(pct), color = if (pct > 100) c.pri else c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(1.dp).background(c.line))
        val left = b.left ?: 0
        val plan = current || future
        if (!plan) {
            // 지난 달: 예정 지출이 없으니 남은 예산 하나
            Stat(if (left >= 0) "남은 예산" else "예산 초과", (if (left < 0) "-" else "") + num(kotlin.math.abs(left)) + "원", if (left >= 0) c.ink else c.pri, big = true)
            return@Column
        }
        val usable = b.usable ?: 0
        // 여백 (0.49.5): 구분선 → 제목 14 · 제목 → 하루에 8 · 펼친 상자 안 위아래 12 로 같게
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onToggle).padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = "사용 가능 금액 ${num(usable)}원, " + if (open) "남은 예산 · 지출 예정 접기" else "남은 예산 · 지출 예정 펼치기" },
            verticalAlignment = Alignment.CenterVertically) {
            Text("사용 가능 금액", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text(if (open) " ▴" else " ▾", color = c.sub, fontSize = 14.sp) // 달 고르기 ▾ 와 같은 표시
            Spacer(Modifier.weight(1f))
            Text((if (usable < 0) "-" else "") + num(kotlin.math.abs(usable)) + "원", color = if (usable < 0) c.pri else c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(c.card2).padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(if (left >= 0) "남은 예산" else "예산 초과", (if (left < 0) "-" else "") + num(kotlin.math.abs(left)) + "원", if (left >= 0) c.ink else c.pri)
                Stat("지출 예정", (if (b.upcoming > 0) "-" else "") + (if (b.upcomingApprox) "약 " else "") + num(b.upcoming) + "원", c.sub)
            }
        }
        if (b.perDay != null && b.daysLeft != null) Text(buildAnnotatedString {
            append("일 ")
            withStyle(SpanStyle(color = c.save, fontWeight = FontWeight.ExtraBold)) { append(num(b.perDay) + "원") }
            append(" · ${b.daysLeft}일 남음")
        }, color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
        else if (usable < 0) Text("지출 예정까지 더하면 예산을 넘어요", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
    }
}

/** 화면 시험용: 날짜와 상관없이 지난 달 결산을 띄움 */
@androidx.annotation.VisibleForTesting internal var forceReview = false

internal data class CatWarn(val category: String, val budget: Long, val spent: Long) { val over get() = spent > budget }

/** 예산의 80% 이상 쓴 분류 (초과 먼저, 그다음 많이 쓴 비율 순) */
internal fun budgetWarnings(budgets: List<Pair<String, Long>>, entries: List<EntryEntity>): List<CatWarn> =
    budgets.filter { it.second > 0 }
        .map { (cat, amt) -> CatWarn(cat, amt, kr.co.chagok.ui.budget.BudgetCalc.spent(entries, cat)) }
        .filter { it.spent * 10 >= it.budget * 8 }
        .sortedWith(compareByDescending<CatWarn> { it.over }.thenByDescending { it.spent.toDouble() / it.budget })

@Composable
private fun CategoryWarnCard(rows: List<CatWarn>, icons: Map<String, String>, onBudget: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c, 18.dp).clickable(role = Role.Button, onClick = onBudget)
        .padding(horizontal = 16.dp, vertical = 6.dp)) {
        rows.forEachIndexed { i, w ->
            if (i > 0) Line()
            val root = w.category.substringBefore(" › ")
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {
                contentDescription = "${w.category} 예산 ${num(w.budget)}원, 지출 ${num(w.spent)}원, " + if (w.over) "${num(w.spent - w.budget)}원 초과" else "${w.spent * 100 / w.budget}%"
            }, verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(root, icons["0:$root"] ?: "", 0, 36.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(w.category.replace(" › ", " · "), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("예산 ${num(w.budget)} · 지출 ${num(w.spent)}", color = c.sub, fontSize = 12.sp, maxLines = 1)
                }
                Text(if (w.over) "${num(w.spent - w.budget)} 초과" else "${w.spent * 100 / w.budget}%",
                    color = if (w.over) c.pri else warnColor(c), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

internal data class Review(val month: YearMonth, val spent: Long, val budget: Long?, val up: Pair<String, Long>?, val down: Pair<String, Long>?, val bars: List<Pair<YearMonth, Long>>)

/** 지난 달 결산: 지출 · 예산 잔액 · 전월 대비 가장 늘고 준 분류 · 최근 3개월 지출 */
internal fun monthReview(entries: List<EntryEntity>, budgets: List<kr.co.chagok.data.BudgetEntity>, month: YearMonth,
                         range: (YearMonth) -> Pair<LocalDate, LocalDate>): Review? {
    fun of(m: YearMonth): List<EntryEntity> { val (s, e) = range(m); val a = s.toString(); val b = e.toString(); return entries.filter { it.date >= a && it.date <= b && it.expenseAmount > 0 } }
    val now = of(month)
    if (now.isEmpty()) return null
    val before = of(month.minusMonths(1))
    val byNow = now.groupBy { it.rootCategory.ifBlank { "미분류" } }.mapValues { (_, l) -> l.sumOf { it.expenseAmount } }
    val byBefore = before.groupBy { it.rootCategory.ifBlank { "미분류" } }.mapValues { (_, l) -> l.sumOf { it.expenseAmount } }
    val diffs = if (before.isEmpty()) emptyList() else (byNow.keys + byBefore.keys).map { it to (byNow[it] ?: 0) - (byBefore[it] ?: 0) }
    val whole = budgets.firstOrNull { it.month == month.toString() && it.category.isEmpty() }?.amount
        ?: budgets.filter { it.month == month.toString() && it.category.isNotEmpty() }.sumOf { it.amount }.takeIf { it > 0 }
    return Review(month, now.sumOf { it.expenseAmount }, whole,
        diffs.filter { it.second > 0 }.maxByOrNull { it.second }, diffs.filter { it.second < 0 }.minByOrNull { it.second },
        (2 downTo 0).map { month.minusMonths(it.toLong()) }.map { it to of(it).sumOf { e -> e.expenseAmount } })
}

@Composable
private fun ReviewCard(r: Review, onClose: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c, 18.dp).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${r.month.monthValue}월 결산", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(Icons.Close, "${r.month.monthValue}월 결산 닫기", onClose, tint = c.mut, size = 44.dp)
        }
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReviewLine("지출", num(r.spent) + "원", c.ink)
            if (r.budget != null) {
                val left = r.budget - r.spent
                ReviewLine("예산 ${num(r.budget)}원", if (left >= 0) "잔액 ${num(left)}원" else "${num(-left)}원 초과", if (left >= 0) c.save else c.pri)
            }
            r.up?.let { ReviewLine("전월 대비 증가", "${it.first} +${num(it.second)}원", c.ink) }
            r.down?.let { ReviewLine("전월 대비 감소", "${it.first} −${num(-it.second)}원", c.ink) }
            val max = r.bars.maxOf { it.second }.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(78.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                r.bars.forEachIndexed { i, (m, v) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${m.monthValue}월 지출 ${num(v)}원" },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height((56f * v / max).coerceAtLeast(2f).dp).clip(RoundedCornerShape(6.dp))
                            .background(if (i == r.bars.lastIndex) c.pri else c.card2))
                        Text("${m.monthValue}월", color = c.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** 확인 안 한 정기지출 표시 색 (주황) */
internal fun warnColor(c: kr.co.chagok.ui.theme.AppColors) = if (c.dark) androidx.compose.ui.graphics.Color(0xFFF0A46A) else androidx.compose.ui.graphics.Color(0xFFD9822B)

/** 이번 기간 아직 내역이 안 된 정기 · 할부 지출 (지금 · 다음 기간만). 홈 지출 카드와 목록 탭 요약이 같이 씀 */
internal fun waitingExpenses(plan: kr.co.chagok.ui.recur.Plan, start: LocalDate, end: LocalDate, active: Boolean): List<PlanItem> =
    if (active) plan.items.filter { it.status in WAITING && it.kind == Kind.EXPENSE && !it.written && !it.date.isBefore(start) && !it.date.isAfter(end) } else emptyList()

@Composable
private fun Stat(label: String, value: String, color: androidx.compose.ui.graphics.Color, big: Boolean = false) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(top = if (big) 14.dp else 0.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (big) c.ink else c.sub, fontSize = if (big) 16.sp else 14.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = if (big) 20.sp else 15.sp, fontWeight = if (big) FontWeight.ExtraBold else FontWeight.Bold)
    }
}

@Composable
private fun Section(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, more: String, onMore: () -> Unit, badge: String = "", total: String = "", content: @Composable () -> Unit) {
    val c = LocalAppColors.current
    // 여백 (0.49.5): 보이는 안쪽 여백 위 · 아래 · 좌우 16 (제목 줄은 누르기 쉽게 48 높이라 위는 4만)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c, 18.dp).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, c.ink, 20.dp)
            Text(title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp).semantics { heading() })
            if (badge.isNotEmpty()) Text(badge, color = warnColor(c), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
            Spacer(Modifier.weight(1f))
            Text(more, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onMore).padding(horizontal = 8.dp, vertical = 15.dp)
                    .semantics { contentDescription = "$title $more" })
        }
        if (total.isNotEmpty()) Text(total, color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 28.dp).offset(y = (-8).dp))
        Column(Modifier.padding(end = 8.dp)) { content() }
    }
}

@Composable
private fun Line() { val c = LocalAppColors.current; Box(Modifier.fillMaxWidth().height(1.dp).background(c.line)) }

internal enum class SoonKind { HEAD, ROW }
internal data class SoonRow(val item: PlanItem? = null, val entry: EntryEntity? = null, val next: SoonKind? = null)
internal data class SoonRows(val rows: List<SoonRow>, val more: Int)

/** 홈 '지출 예정' 줄 (0.50.0, 웹 upcomingRows 와 같음): 이번 달 정기 · 할부와 미리 적은 내역을 날짜 순으로, 칸이 남으면 다음 달 건을 이어 붙임 */
internal fun upcomingRows(now: List<PlanItem>, later: List<EntryEntity>, next: List<PlanItem>, max: Int): SoonRows {
    val seen = HashSet<String>()
    val uniq = { l: List<PlanItem> -> l.filter { seen.add(it.title + "|" + it.sub) } }
    val mine = (uniq(now).map { it.date.toString() to SoonRow(item = it) } + later.map { it.date to SoonRow(entry = it) })
        .sortedBy { it.first }.map { it.second }
    val rows = mine.take(max).toMutableList()
    val left = max - rows.size
    val nx = if (left > 0) uniq(next).take(left) else emptyList()
    if (nx.isNotEmpty()) { rows += SoonRow(next = SoonKind.HEAD); rows += nx.map { SoonRow(item = it, next = SoonKind.ROW) } }
    return SoonRows(rows, maxOf(0, mine.size - max))
}

@Composable
private fun LaterRow(e: EntryEntity, today: LocalDate, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val date = LocalDate.parse(e.date)
    val d = java.time.temporal.ChronoUnit.DAYS.between(today, date)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp)
        .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.card2), contentAlignment = Alignment.Center) { Icon(Icons.Rows, c.sub, 20.dp) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.note.ifBlank { e.counterparty.ifBlank { e.category.ifBlank { "내역" } } }, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(5.dp)).background(c.card2).padding(horizontal = 5.dp, vertical = 2.dp)) {
                    Text("미리 입력", color = c.sub, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        style = androidx.compose.ui.text.TextStyle(lineHeight = 11.sp, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both)))
                }
            }
            Text("${date.monthValue}월 ${date.dayOfMonth}일 (D-$d)", color = c.sub, fontSize = 13.sp, maxLines = 1)
        }
        Text(num(e.expenseAmount) + "원", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun UpcomingRow(p: PlanItem, today: LocalDate, dim: Boolean = false, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val d = java.time.temporal.ChronoUnit.DAYS.between(today, p.date)
    // 날짜가 지났는데 아직 확인(입력) 안 한 정기지출은 '미확인' (0.44.0 시안 ①)
    val overdue = p.status == PlanStatus.CONFIRM && d < 0
    val dday = when { overdue -> "${-d}일 지남"; p.status == PlanStatus.CONFIRM && d <= 0 -> "확인 필요"; d == 0L -> "오늘"; d > 0 -> "D-$d"; else -> "" }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).alpha(if (dim) 0.55f else 1f).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp)
        .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.card2), contentAlignment = Alignment.Center) { Icon(Icons.Repeat, c.sub, 20.dp) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // 미확인 표시: 글자 위아래 빈 줄 높이를 잘라 납작하게 (0.49.7)
                if (overdue) Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(5.dp)).background(warnColor(c)).padding(horizontal = 5.dp, vertical = 2.dp)) {
                    Text("미확인", color = c.card, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        style = androidx.compose.ui.text.TextStyle(lineHeight = 11.sp, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both)))
                }
            }
            val who = p.schedule?.let { kr.co.chagok.ui.common.LocalOwnership.current.scheduleOwner(it) }
            Text((if (overdue) "${p.date.monthValue}월 ${p.date.dayOfMonth}일 · $dday" else "${p.date.monthValue}월 ${p.date.dayOfMonth}일 ($dday)") + (who?.let { " · $it" } ?: ""),
                color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text((if (p.approx) "약 " else "") + num(p.amount) + "원", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun RecentRow(e: EntryEntity, icon: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val color = when (e.kind) { Kind.INCOME -> c.inc; Kind.TRANSFER -> c.transfer; else -> c.ink }
    val sign = when (e.kind) { Kind.INCOME -> "+"; Kind.EXPENSE -> "-"; else -> "" }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp)
        .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(e.rootCategory, icon, e.kind, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(e.note.ifBlank { e.counterparty.ifBlank { e.category.ifBlank { if (e.kind == Kind.TRANSFER) "이체" else "내역" } } }, color = c.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val pay = if (e.kind == Kind.TRANSFER) "${assetLabel(e.account)} → ${assetLabel(e.toAccount)}" else assetLabel(e.account)
            Text(listOf(e.category.ifBlank { if (e.kind == Kind.TRANSFER) "이체" else "미분류" }, pay, "${e.date.substring(5, 7).toInt()}/${e.date.substring(8).toInt()}").joinToString(" · "),
                color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(sign + num(e.amount) + "원", color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** 달 바로 고르기: 해 넘기기 + 12달 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MonthPicker(month: YearMonth, onPick: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    var year by remember { mutableIntStateOf(month.year) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                IconButton(Icons.Left, "이전 해", { year-- }, size = 48.dp)
                Text("${year}년", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(100.dp), textAlign = TextAlign.Center)
                IconButton(Icons.Right, "다음 해", { year++ }, size = 48.dp)
            }
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().heightIn(max = 260.dp).padding(top = 8.dp), userScrollEnabled = false) {
                items((1..12).toList()) { m ->
                    val sel = year == month.year && m == month.monthValue
                    Box(Modifier.padding(4.dp).height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) c.pri else c.card2)
                        .clickable(role = Role.Button) { onPick(YearMonth.of(year, m)) }.semantics { contentDescription = "${year}년 ${m}월" + if (sel) ", 선택됨" else "" },
                        contentAlignment = Alignment.Center) {
                        Text("${m}월", color = if (sel) c.onPri else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
