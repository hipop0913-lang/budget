package kr.co.chagok.ui.budget

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import kr.co.chagok.ui.recur.Fixed
import kr.co.chagok.ui.recur.FixedState
import kr.co.chagok.ui.recur.PlanCalc
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Periods
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.AmountSheet
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.home.hatch
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.MoneyCommas
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.entry.CategoryPicker
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** 예산 계산 (화면과 따로 시험할 수 있게) */
object BudgetCalc {
    /** 예산 화면 '예정 지출' (0.58.0): 홈 '남은 예산'에서 빼는 돈을 정기지출 · 할부 · 그 외 미리 적은 내역으로 나눔 */
    data class Upcoming(
        val fixed: Long, val fixedCount: Int,
        val installment: Long, val installmentCount: Int,
        val other: Long, val otherCount: Int,
        /** 정기지출에 금액이 바뀌는 요금이 있어 추정인지 */
        val approx: Boolean,
    ) {
        val total: Long get() = fixed + installment + other
    }

    private val partNote = Regex("\\(\\d+/\\d+\\)\\s*$")

    /** waiting: 아직 내역이 안 된 정기 · 할부 회차, later: 오늘 뒤 날짜로 미리 적은 내역 */
    fun upcoming(waiting: List<kr.co.chagok.ui.recur.PlanItem>, later: List<EntryEntity>, r: kr.co.chagok.ui.RecurData): Upcoming {
        val partIds = r.parts.map { it.entryId }.filter { it > 0 }.toSet()
        val runIds = r.runs.map { it.entryId }.filter { it > 0 }.toSet()
        var f = 0L; var fn = 0; var i = 0L; var inn = 0; var o = 0L; var on = 0
        for (w in waiting) if (w.installment != null) { i += w.amount; inn++ } else { f += w.amount; fn++ }
        for (e in later) {
            val a = e.expenseAmount
            if (a <= 0) continue
            when {
                e.id in partIds || partNote.containsMatchIn(e.note) -> { i += a; inn++ }
                e.id in runIds -> { f += a; fn++ }
                else -> { o += a; on++ }
            }
        }
        return Upcoming(f, fn, i, inn, o, on, waiting.any { it.installment == null && it.approx })
    }

    /** 분류 예산에 잡히는 지출: 그 분류와 하위 분류의 지출 */
    fun spent(entries: List<EntryEntity>, category: String): Long =
        entries.filter { it.kind == Kind.EXPENSE && (it.category == category || it.category.startsWith("$category › ")) }.sumOf { it.amount }

    /** 예산 없는 분류 (큰 분류 기준, 쓴 돈 많은 순). budgeted 는 예산을 정한 분류 이름 */
    fun unbudgeted(entries: List<EntryEntity>, budgeted: Set<String>): List<Pair<String, Long>> =
        entries.filter { it.kind == Kind.EXPENSE && it.category.isNotBlank() }
            .groupBy { it.category.substringBefore(" › ") }
            .filterKeys { it !in budgeted }
            .map { (root, list) -> root to list.sumOf { it.amount } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }

    /**
     * 분류 예산 정할 때 보는 지난 달들 (최근 달부터, 0.53.0). 장부에 내역이 하나도 없는 달은 뺌 (쓰기 전 달이 평균을 끌어내리지 않게).
     * monthOf 는 그 달 내역 전체, fixedIds 는 정기지출이 만든 내역 (분류별 예산과 같은 기준으로 뺌)
     */
    fun history(monthOf: (YearMonth) -> List<EntryEntity>, fixedIds: Set<Long>, category: String, month: YearMonth, n: Int = 6): List<Pair<YearMonth, Long>> =
        monthly(monthOf, month, n) { list -> spent(list.filter { it.id !in fixedIds }, category) }

    /** 전체 예산용: 그 달 지출 전부 (정기지출 포함, 위 전체 예산 카드와 같은 숫자) */
    fun historyAll(monthOf: (YearMonth) -> List<EntryEntity>, month: YearMonth, n: Int = 6): List<Pair<YearMonth, Long>> =
        monthly(monthOf, month, n) { list -> list.sumOf { it.expenseAmount } }

    private fun monthly(monthOf: (YearMonth) -> List<EntryEntity>, month: YearMonth, n: Int, spentOf: (List<EntryEntity>) -> Long): List<Pair<YearMonth, Long>> =
        (1..n).map { month.minusMonths(it.toLong()) }.mapNotNull { m ->
            val list = monthOf(m)
            if (list.isEmpty()) null else m to spentOf(list)
        }

    /** 평균: 10만 원 아래는 백 원, 그 위는 천 원 단위 반올림 */
    fun average(rows: List<Pair<YearMonth, Long>>): Long {
        if (rows.isEmpty()) return 0
        val a = rows.sumOf { it.second } / rows.size
        return if (a < 100_000) (a + 50) / 100 * 100 else (a + 500) / 1000 * 1000
    }

    /** 남은 날 (오늘 포함). 지난 달이면 0, 앞으로의 달이면 한 달 전체 */
    fun daysLeft(p: Periods, month: YearMonth, today: LocalDate = LocalDate.now()): Long {
        val s = p.start(month); val e = p.end(month)
        return when {
            today.isAfter(e) -> 0
            today.isBefore(s) -> ChronoUnit.DAYS.between(s, e) + 1
            else -> ChronoUnit.DAYS.between(today, e) + 1
        }
    }

    /** 남은 돈을 남은 날로 나눈 하루 금액 (백 원 단위 내림) */
    fun perDay(left: Long, days: Long): Long = if (left <= 0 || days <= 0) 0 else left / days / 100 * 100
}

/** 예산 화면 (0.23.0 시안 ①: 전체 예산 → 정기지출 → 분류별 예산) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(vm: LedgerViewModel, onRecur: () -> Unit = {}, onBack: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val recur by vm.recur.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(view.month.toString()) }
    val ym = YearMonth.parse(month)
    val prev = ym.minusMonths(1)
    var editing by remember { mutableStateOf<String?>(null) } // 분류 ("" = 전체)
    var picking by remember { mutableStateOf(false) }
    var askCopy by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    // 이번 달은 오늘까지 쓴 돈만. 앞날짜로 미리 적은 건 '예정'으로 따로 (홈 '남은 예산'과 같은 숫자, 0.50.0)
    val todayKey = java.time.LocalDate.now().toString()
    val all = remember(data.entries, ym, vm.periods) { vm.inPeriod(data.entries, ym) }
    val current = vm.periods.start(ym).toString() <= todayKey && todayKey <= vm.periods.end(ym).toString()
    val entries = remember(all, current, todayKey) { if (current) all.filter { it.date <= todayKey } else all }
    // 예정 지출 (0.58.0): 홈 '남은 예산'과 같은 돈 = 아직 내역이 안 된 정기 · 할부 회차(이번 · 다음 달) + 오늘 뒤로 미리 적은 내역
    val today = LocalDate.now()
    val pStart = vm.periods.start(ym); val pEnd = vm.periods.end(ym)
    val future = pStart.isAfter(today)
    val waiting = remember(recur, pStart, pEnd, todayKey) { kr.co.chagok.ui.home.waitingExpenses(PlanCalc.plan(recur, pStart, pEnd, today), pStart, pEnd, current || future) }
    val later = if (current) all.filter { it.date > todayKey } else emptyList()
    val upcoming = remember(waiting, later, recur) { BudgetCalc.upcoming(waiting, later, recur) }
    val fixed = remember(recur, data.entries, ym, vm.periods) { PlanCalc.fixed(recur, data.entries, vm.periods.start(ym), vm.periods.end(ym)) }
    // 정기지출이 만든 내역은 분류별 예산에서 뺌 (위 정기지출 칸에 따로 나오니 두 번 세지 않게)
    val fixedIds = remember(recur) { recur.runs.filter { it.entryId > 0 }.map { it.entryId }.toSet() }
    val loose = remember(entries, fixedIds) { entries.filter { it.id !in fixedIds } }
    val spentAll = entries.sumOf { it.expenseAmount }
    val budgets = data.budgets.filter { it.month == month }
    val whole = budgets.firstOrNull { it.category.isEmpty() }?.amount ?: 0
    val byCategory = budgets.filter { it.category.isNotEmpty() }
    val prevHas = data.budgets.any { it.month == prev.toString() }
    val rootOrder = remember(data.categories) { data.categories.filter { it.isRoot && !it.income }.associate { it.name to it.position } }
    val rows = byCategory.map { it to BudgetCalc.spent(loose, it.category) }
        .sortedWith(compareBy({ rootOrder[it.first.category.substringBefore(" › ")] ?: Int.MAX_VALUE }, { it.first.category }))
    val free = remember(loose, byCategory) { BudgetCalc.unbudgeted(loose, byCategory.map { it.category }.toSet()) }
    val iconOf = { name: String -> data.categories.firstOrNull { it.isRoot && !it.income && it.name == name.substringBefore(" › ") }?.icon ?: "" }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text("예산", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 2.dp))
            if (prevHas) Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { if (budgets.isEmpty()) vm.copyBudgets(prev, ym) else askCopy = true }
                .padding(horizontal = 12.dp, vertical = 8.dp)) { Text("지난달 예산 복사", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { month = prev.toString() }.semantics { contentDescription = "이전 달" },
                contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 18.dp) }
            Text("${ym.year}년 ${ym.monthValue}월", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 6.dp))
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { month = ym.plusMonths(1).toString() }.semantics { contentDescription = "다음 달" },
                contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 18.dp) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { WholeCard(ym, whole, spentAll, byCategory.sumOf { it.amount }, upcoming, current, pStart, pEnd, today) { editing = "" } }
            item { FixedCard(ym, fixed, today, onRecur) }
            item {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(top = 16.dp, bottom = 8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("분류별 예산", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Chip("+ 추가") { picking = true }
                    }
                    if (rows.isEmpty() && free.isEmpty()) Text("분류별 예산이 없어요", color = c.sub, fontSize = 13.sp,
                        lineHeight = 19.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp))
                    rows.forEach { (b, spent) -> CategoryRow(b, spent, iconOf(b.category)) { editing = b.category } }
                    free.forEach { (root, spent) -> FreeRow(root, spent, iconOf(root)) { editing = root } }
                }
            }
        }
    }

    if (picking) ModalBottomSheet(onDismissRequest = { picking = false }, containerColor = c.card) {
        CategoryPicker(data.categories.filter { !it.income && !it.archived }, Kind.EXPENSE) { picking = false; editing = it }
    }
    editing?.let { cat ->
        val current = budgets.firstOrNull { it.category == cat }?.amount ?: 0
        // 지난 6개월 평균 한 줄 + 펼치면 달마다 가로 막대 (분류 0.53.0 시안 ②, 전체 예산 0.53.1)
        val past = remember(cat, data.entries, ym, vm.periods, fixedIds) {
            if (cat.isEmpty()) BudgetCalc.historyAll({ vm.inPeriod(data.entries, it) }, ym)
            else BudgetCalc.history({ vm.inPeriod(data.entries, it) }, fixedIds, cat, ym)
        }
        val started = vm.periods.start(ym).toString() <= todayKey
        val now = if (started) ym to (if (cat.isEmpty()) spentAll else BudgetCalc.spent(loose, cat)) else null
        val todayDay = if (started && todayKey <= vm.periods.end(ym).toString()) LocalDate.now().dayOfMonth else 0
        AmountSheet(
            title = if (cat.isEmpty()) "${ym.monthValue}월 전체 예산" else "${ym.monthValue}월 $cat 예산",
            hint = if (cat.isEmpty()) "${ym.monthValue}월 지출 ${num(spentAll)}원" else "${ym.monthValue}월 지출 ${num(BudgetCalc.spent(loose, cat))}원",
            initial = current,
            onSave = { vm.saveBudget(ym, cat, it); editing = null }, onDismiss = { editing = null },
            extraLabel = if (current > 0) "예산 없애기" else null, onExtra = if (current > 0) ({ vm.deleteBudget(ym, cat); editing = null }) else null,
            below = if (past.isEmpty()) null else ({ value -> PastMonths(past, now, todayDay, value) }),
        )
    }
    if (askCopy) kr.co.chagok.ui.common.ConfirmSheet("지난달 예산으로 바꿀까요?", "${ym.monthValue}월에 정한 예산은 ${prev.monthValue}월 예산과 같게 바뀌어요.", "바꾸기",
        onConfirm = { vm.copyBudgets(prev, ym); askCopy = false }, onDismiss = { askCopy = false })
}

/** 전체 예산 (0.58.0): 남은 예산(예정 지출까지 뺀 금액, 홈과 같은 숫자) + 막대(쓴 돈 · 예정 지출 빗금) + 쓴 돈 / 예정 지출(정기지출 · 할부) */
@Composable
private fun WholeCard(month: YearMonth, whole: Long, spent: Long, categorySum: Long, up: BudgetCalc.Upcoming, current: Boolean,
                      start: LocalDate, end: LocalDate, today: LocalDate, onEdit: () -> Unit) {
    val c = LocalAppColors.current
    if (whole <= 0) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).clickable(role = Role.Button, onClick = onEdit).padding(16.dp)
            .semantics { contentDescription = "전체 예산 정하기" }) {
            Text("${month.monthValue}월 예산", color = c.sub, fontSize = 13.sp)
            Text("아직 정하지 않았어요", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            Text(if (categorySum > 0) "분류 예산을 더하면 ${num(categorySum)}원 · 눌러서 전체 예산 정하기" else "예산 설정",
                color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            if (spent > 0) Text("${month.monthValue}월 지출 ${num(spent)}원", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        return
    }
    val b = kr.co.chagok.data.Insights.budget(spent, whole, categorySum, up.total, up.approx, start, end, today)
    val left = b.usable ?: 0
    val ahead = up.total
    val approx = if (up.approx) "약 " else ""
    val label = if (left >= 0) "남은 예산" else if (ahead > 0) "예산 초과 예상" else "예산 초과"
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).clickable(role = Role.Button, onClick = onEdit).padding(16.dp)
        .semantics {
            contentDescription = "$label ${num(kotlin.math.abs(left))}원, ${month.monthValue}월 예산 ${num(whole)}원, 쓴 돈 ${num(spent)}원" +
                (if (ahead > 0) ", 예정 지출 $approx${num(ahead)}원" else "") + ", 눌러서 바꾸기"
        }) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(label, color = c.sub, fontSize = 13.sp)
                val v = num(kotlin.math.abs(left))
                Text(v + "원", color = if (left >= 0) c.ink else c.pri, fontSize = if (v.length <= 9) 30.sp else 26.sp, fontWeight = FontWeight.Black, maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp))
                Text("${month.monthValue}월 예산 ${num(whole)}원", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
            // 이번 달만, 넘으면 숨김 (홈과 같음)
            if (current && left >= 0) Column(Modifier.padding(start = 8.dp).widthIn(min = 104.dp).clip(RoundedCornerShape(12.dp)).background(c.card2)
                .padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
                Text("하루 권장", color = c.sub, fontSize = 12.sp)
                Text(num(b.perDay ?: 0) + "원", color = if ((b.perDay ?: 0) > 0) c.save else c.sub, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        // 막대: 쓴 돈(코랄) + 예정 지출(빗금). 넘으면 전체를 기준으로
        val base = maxOf(whole, spent + ahead).toFloat()
        val spentF = spent / base
        val aheadF = (ahead / base).coerceAtMost(1f - spentF)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.card2)) {
            if (spentF > 0f) Box(Modifier.fillMaxHeight().weight(spentF.coerceAtLeast(0.02f)).background(c.pri))
            if (aheadF > 0f) Box(Modifier.fillMaxHeight().weight(aheadF.coerceAtLeast(0.02f)).hatch(c.pri))
            val rest = 1f - spentF.coerceAtLeast(if (spentF > 0f) 0.02f else 0f) - aheadF.coerceAtLeast(if (aheadF > 0f) 0.02f else 0f)
            if (rest > 0.001f) Spacer(Modifier.weight(rest))
        }
        Column(Modifier.padding(top = 10.dp)) {
            MoneyLine("쓴 돈", "${num(spent)}원", { Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(c.pri)) })
            if (ahead > 0) {
                MoneyLine("예정 지출", "$approx${num(ahead)}원", { Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).hatch(c.pri)) })
                if (up.fixed > 0) MoneyLine("정기지출 ${up.fixedCount}건", "$approx${num(up.fixed)}원", sub = true)
                if (up.installment > 0) MoneyLine("할부 ${up.installmentCount}건", "${num(up.installment)}원", sub = true)
                if (up.other > 0) MoneyLine("미리 적은 내역 ${up.otherCount}건", "${num(up.other)}원", sub = true)
            }
        }
        if (current && b.daysLeft != null) Text("${b.daysLeft}일 남음", color = c.mut, fontSize = 12.sp, modifier = Modifier.align(Alignment.End).padding(top = 4.dp))
    }
}

/** 요약 한 줄: 왼쪽 이름, 오른쪽 금액. sub 면 한 칸 들여 작게 */
@Composable
private fun MoneyLine(label: String, value: String, mark: (@Composable () -> Unit)? = null, sub: Boolean = false) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = if (sub) 15.dp else 0.dp, top = if (sub) 2.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mark != null) { mark(); Spacer(Modifier.width(6.dp)) }
        Text(label, color = if (sub) c.mut else c.sub, fontSize = if (sub) 12.sp else 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = if (sub) c.sub else c.ink, fontSize = if (sub) 12.sp else 13.sp, fontWeight = if (sub) FontWeight.Normal else FontWeight.Bold)
    }
}

/** 날짜 칸 아래 줄 (0.58.0): 완료 · 확인 필요 · 'D-N'(오늘), 그리고 결제수단 */
internal fun fixedSub(state: FixedState, date: LocalDate, account: String, today: LocalDate): String {
    val d = ChronoUnit.DAYS.between(today, date)
    val head = when (state) {
        FixedState.DONE -> "완료"
        FixedState.CONFIRM -> "확인 필요"
        FixedState.PLANNED -> if (d <= 0) "오늘" else "D-$d"
    }
    return if (account.isBlank() || account == "미지정") head else "$head · $account"
}

/** 정기지출 (0.58.0): 낸 건수 막대 + 아직 안 낸 것 3건, 나머지는 접기 */
@Composable
private fun FixedCard(month: YearMonth, fixed: Fixed, today: LocalDate, onRecur: () -> Unit) {
    val c = LocalAppColors.current
    var open by rememberSaveable(month.toString()) { mutableStateOf(false) }
    val doneN = fixed.items.count { it.state == FixedState.DONE }
    val approx = fixed.items.any { it.approx && it.state != FixedState.DONE }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(top = 6.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onRecur).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = "정기지출 ${month.monthValue}월 ${if (approx) "약 " else ""}${num(fixed.total)}원, 정기 일정 관리" },
            verticalAlignment = Alignment.CenterVertically) {
            Text("정기지출", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (fixed.items.isNotEmpty()) Text((if (approx) "약 " else "") + num(fixed.total) + "원", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.width(2.dp)); Icon(Icons.Chevron, c.mut, 14.dp)
        }
        if (fixed.items.isEmpty()) {
            Text("정기지출이 없어요", color = c.sub, fontSize = 13.sp, lineHeight = 19.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp))
            return@Column
        }
        // 낸 건수 막대
        Column(Modifier.padding(horizontal = 16.dp).semantics(mergeDescendants = true) {}) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.card2)) {
                if (doneN > 0) Box(Modifier.fillMaxHeight().weight(doneN.toFloat()).background(c.inc))
                if (doneN < fixed.items.size) Spacer(Modifier.weight((fixed.items.size - doneN).toFloat()))
            }
            Text("$doneN / ${fixed.items.size}건 냄 · " + (if (fixed.planned > 0) "남은 ${if (approx) "약 " else ""}${num(fixed.planned)}원" else "모두 냄"),
                color = c.mut, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
        }
        val notDone = fixed.items.filter { it.state != FixedState.DONE }
        val shown = if (open || fixed.items.size <= 3) fixed.items else notDone.take(3)
        shown.forEach { it ->
            val done = it.state == FixedState.DONE
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                val (bg, fg) = when (it.state) {
                    FixedState.DONE -> c.incSoft to c.incInk
                    FixedState.CONFIRM -> c.priSoft to c.priInk
                    FixedState.PLANNED -> c.card2 to c.mut
                }
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(bg), contentAlignment = Alignment.Center) {
                    if (done) Text("✓", color = fg, fontSize = 17.sp, fontWeight = FontWeight.Black)
                    else Text("${it.date.dayOfMonth}", color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(it.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(fixedSub(it.state, it.date, it.schedule.account, today), color = if (it.state == FixedState.CONFIRM) c.priInk else c.mut, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                }
                Text(num(it.amount) + "원", color = if (done) c.ink else c.sub, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 8.dp))
            }
        }
        val hidden = fixed.items.size - shown.size
        if (hidden > 0 || (open && fixed.items.size > 3)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
            Text(if (open) "접기" else if (shown.isEmpty()) "${hidden}건 보기" else "${hidden}건 더 보기", color = c.priInk, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.padding(top = 12.dp, bottom = 4.dp))
        }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(c.priSoft).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }.padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(label, color = c.priInk, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun CategoryRow(b: BudgetEntity, spent: Long, icon: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val left = b.amount - spent
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)
        .semantics { contentDescription = "${b.category} 예산 ${num(b.amount)}원 중 ${num(spent)}원" + if (left < 0) ", ${num(-left)}원 초과" else ", ${num(left)}원 남음" },
        verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(b.category.substringBefore(" › "), icon, Kind.EXPENSE, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(b.category.replace(" › ", " · "), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = if (left < 0) c.priInk else c.ink, fontWeight = FontWeight.ExtraBold)) { append(num(spent)) }
                    withStyle(SpanStyle(color = c.mut)) { append(" / ${num(b.amount)}원") }
                }, fontSize = 14.sp)
            }
            Bar(spent, b.amount, Modifier.padding(top = 8.dp), 7.dp)
            if (left < 0) Text("${num(-left)}원 초과", color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

/** 예산 없는 분류: 이번 달 쓴 돈 + 예산 정하기 */
@Composable
private fun FreeRow(root: String, spent: Long, icon: String, onSet: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(root, icon, Kind.EXPENSE, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(root, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("예산 없음", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
        }
        Text("${num(spent)}원", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
        Box(Modifier.padding(start = 8.dp).semantics(mergeDescendants = true) { contentDescription = "$root 예산 정하기" }) { Chip("예산 정하기", onSet) }
    }
}

@Composable
private fun Bar(value: Long, total: Long, modifier: Modifier, height: androidx.compose.ui.unit.Dp) {
    val c = LocalAppColors.current
    val f = if (total <= 0) 0f else (value.toFloat() / total).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(c.card2)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(height / 2)).background(c.pri))
    }
}

/** 금액 입력 창: 아래에서 올라오는 창 + 앱 숫자판 (숫자판의 큰 버튼이 저장) */
@Composable
fun AmountDialog(title: String, hint: String, initial: Long, onSave: (Long) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    kr.co.chagok.ui.common.AmountSheet(title, hint, initial, onSave, onDismiss, extraLabel = if (onDelete != null) "예산 없애기" else null, onExtra = onDelete)
}

/**
 * 지난 달 지출 (분류 · 전체 예산): 평소엔 "지난 N개월 평균" 한 줄, 누르면 달마다 가로 막대 (0.53.0 시안 ②).
 * 맨 위는 고르는 달(평균 제외, 진행 중이면 "이번 달"). 초록 점선은 지금 입력한 예산
 */
@Composable
private fun PastMonths(past: List<Pair<YearMonth, Long>>, now: Pair<YearMonth, Long>?, todayDay: Int, value: Long?) {
    val c = LocalAppColors.current
    var open by rememberSaveable { mutableStateOf(false) }
    val avg = BudgetCalc.average(past)
    val goal = (value ?: 0).coerceAtLeast(0)
    val max = maxOf(past.maxOf { it.second }, now?.second ?: 0, goal).coerceAtLeast(1).toFloat()
    val shape = if (open) RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp) else RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().clip(shape).background(c.card2).clickable(role = Role.Button) { open = !open }
            .semantics(mergeDescendants = true) { contentDescription = "지난 ${past.size}개월 평균 ${num(avg)}원, " + if (open) "접기" else "펼치기" }
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("지난 ${past.size}개월 평균", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("${num(avg)}원", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(if (open) "접기" else "펼치기", color = c.mut, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
            Box(Modifier.rotate(if (open) -90f else 90f)) { Icon(Icons.Right, c.mut, 12.dp) }
        }
        if (!open) return@Column
        // 작은 화면에서도 숫자판이 밀려나지 않게 펼친 칸은 높이를 묶고 넘치면 스크롤
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)).background(c.card2)
            .heightIn(max = 250.dp).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Spacer(Modifier.height(4.dp))
            if (now != null) {
                MonthBar(now.first, now.second, max, goal, todayDay > 0)
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(1.dp).background(c.line))
            }
            past.forEach { (m, v) -> MonthBar(m, v, max, goal, false) }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (goal > 0) {
                    DashLine(c.save, Modifier.width(2.dp).height(12.dp))
                    Text("입력한 예산", color = c.save, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp))
                }
                val foot = buildList {
                    if (now != null) add(if (todayDay > 0) "${now.first.monthValue}월은 ${todayDay}일까지" else "${now.first.monthValue}월은 평균 제외")
                }.joinToString(" · ")
                if (foot.isNotEmpty()) Text((if (goal > 0) " · " else "") + foot, color = c.mut, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MonthBar(m: YearMonth, v: Long, max: Float, goal: Long, now: Boolean) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {
        contentDescription = "${m.monthValue}월 ${num(v)}원" + if (now) ", 이번 달" else ""
    }, verticalAlignment = Alignment.CenterVertically) {
        Text("${m.monthValue}월", color = if (now) c.priInk else c.sub, fontSize = 13.5.sp, fontWeight = if (now) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(40.dp))
        Box(Modifier.weight(1f).height(18.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.line)) {
                val f = (v / max).coerceIn(0f, 1f)
                if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(5.dp))
                    .then(if (now) Modifier.hatch(c.pri) else Modifier.background(c.pri.copy(alpha = 0.5f))))
            }
            if (goal > 0) Row(Modifier.fillMaxWidth()) {
                val g = (goal / max).coerceIn(0f, 1f)
                if (g > 0f) Spacer(Modifier.weight(g))
                DashLine(c.save, Modifier.width(2.dp).fillMaxHeight())
                if (g < 1f) Spacer(Modifier.weight(1f - g))
            }
        }
        Text(num(v), color = c.ink, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
            modifier = Modifier.width(80.dp).padding(start = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

/** 세로 점선 */
@Composable
private fun DashLine(color: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val dash = 3.dp.toPx(); var y = 0f
        while (y < size.height) {
            drawLine(color, androidx.compose.ui.geometry.Offset(size.width / 2, y), androidx.compose.ui.geometry.Offset(size.width / 2, minOf(y + dash, size.height)), strokeWidth = size.width)
            y += dash * 2
        }
    }
}
