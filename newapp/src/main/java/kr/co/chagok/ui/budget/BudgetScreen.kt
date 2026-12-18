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
import kr.co.chagok.ui.common.CategoryBadge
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
    val ahead = if (current) all.filter { it.date > todayKey }.sumOf { it.expenseAmount } else 0L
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
                .padding(horizontal = 12.dp, vertical = 8.dp)) { Text("지난달 그대로", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { month = prev.toString() }.semantics { contentDescription = "이전 달" },
                contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 18.dp) }
            Text("${ym.year}년 ${ym.monthValue}월", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 6.dp))
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { month = ym.plusMonths(1).toString() }.semantics { contentDescription = "다음 달" },
                contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 18.dp) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { WholeCard(ym, whole, spentAll, fixed.done, byCategory.sumOf { it.amount }, ahead) { editing = "" } }
            item { FixedCard(ym, fixed, iconOf, onRecur) }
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
        AmountDialog(
            title = if (cat.isEmpty()) "${ym.monthValue}월 전체 예산" else "${ym.monthValue}월 $cat 예산",
            hint = if (cat.isEmpty()) "${ym.monthValue}월 지출 ${num(spentAll)}원" else "${ym.monthValue}월 지출 ${num(BudgetCalc.spent(loose, cat))}원",
            initial = current,
            onSave = { vm.saveBudget(ym, cat, it); editing = null },
            onDelete = if (current > 0) ({ vm.deleteBudget(ym, cat); editing = null }) else null,
            onDismiss = { editing = null },
        )
    }
    if (askCopy) kr.co.chagok.ui.common.ConfirmSheet("지난달 예산으로 바꿀까요?", "${ym.monthValue}월에 정한 예산은 ${prev.monthValue}월 예산과 같게 바뀌어요.", "바꾸기",
        onConfirm = { vm.copyBudgets(prev, ym); askCopy = false }, onDismiss = { askCopy = false })
}

/** 전체 예산: 금액 + 막대(정기지출 · 그 외 · 남은 돈) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WholeCard(month: YearMonth, whole: Long, spent: Long, fixedDone: Long, categorySum: Long, ahead: Long, onEdit: () -> Unit) {
    val c = LocalAppColors.current
    val fixedPart = fixedDone.coerceIn(0, spent)
    val other = spent - fixedPart
    val left = whole - spent
    val soft = c.pri.copy(alpha = 0.35f)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).clickable(role = Role.Button, onClick = onEdit).padding(16.dp)
        .semantics {
            contentDescription = if (whole > 0) "${month.monthValue}월 예산 ${num(whole)}원, 정기지출 ${num(fixedPart)}원, 그 외 ${num(other)}원, " +
                (if (left >= 0) "남은 예산 ${num(left)}원" else "${num(-left)}원 초과") + ", 눌러서 바꾸기" else "전체 예산 정하기"
        }) {
        Text("${month.monthValue}월 예산", color = c.sub, fontSize = 13.sp)
        if (whole <= 0) {
            Text("아직 정하지 않았어요", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            Text(if (categorySum > 0) "분류 예산을 더하면 ${num(categorySum)}원 · 눌러서 전체 예산 정하기" else "예산 설정",
                color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            if (spent > 0) Text("${month.monthValue}월 지출 ${num(spent)}원", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            return@Column
        }
        Text("${num(whole)}원", color = c.ink, fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 2.dp))
        // 넘으면 쓴 돈 전체를 막대 기준으로
        val base = maxOf(whole, spent).toFloat()
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.card2)) {
            if (fixedPart > 0) Box(Modifier.weight(fixedPart / base).fillMaxHeight().background(c.pri))
            if (fixedPart > 0 && other > 0) Spacer(Modifier.width(2.dp))
            if (other > 0) Box(Modifier.weight(other / base).fillMaxHeight().background(soft))
            if (left > 0) Spacer(Modifier.weight(left / base))
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Legend(c.pri, "정기지출 납부 ${num(fixedPart)}")
            Legend(soft, "그 외 ${num(other)}")
            if (left >= 0) Legend(c.card2, "남은 예산 ${num(left)}")
            else Text("${num(-left)}원 초과", color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (ahead > 0) Text("지출 예정 ${num(ahead)}원 제외", color = c.mut, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    val c = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(color).then(if (color == c.card2) Modifier.border(1.dp, c.line, RoundedCornerShape(3.dp)) else Modifier))
        Text(text, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 5.dp))
    }
}

/** 이번 달 정기지출: 완료 · 확인 필요 · 예정 */
@Composable
private fun FixedCard(month: YearMonth, fixed: Fixed, iconOf: (String) -> String, onRecur: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(top = 6.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onRecur).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = "정기지출 ${month.monthValue}월 ${num(fixed.total)}원, 정기 일정 관리" },
            verticalAlignment = Alignment.CenterVertically) {
            Text("정기지출", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (fixed.items.isNotEmpty()) Text("${month.monthValue}월 ${num(fixed.total)}원", color = c.sub, fontSize = 13.sp)
            Spacer(Modifier.width(2.dp)); Icon(Icons.Chevron, c.mut, 14.dp)
        }
        // 위 막대의 '정기지출 납부'와 이 칸의 이번 달 전체가 헷갈리지 않게 나눠 적음 (0.51.0)
        if (fixed.items.isNotEmpty()) {
            val rest = (fixed.total - fixed.done).coerceAtLeast(0)
            Text(listOfNotNull("납부 ${num(fixed.done)}", rest.takeIf { it > 0 }?.let { "납부 예정 ${num(it)}" }).joinToString(" · "),
                color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
        }
        if (fixed.items.isEmpty()) {
            Text("정기지출이 없어요", color = c.sub, fontSize = 13.sp, lineHeight = 19.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp))
            return@Column
        }
        fixed.items.forEach { it ->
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
                    val state = when (it.state) { FixedState.DONE -> "완료"; FixedState.CONFIRM -> "확인 필요"; FixedState.PLANNED -> "예정" }
                    Text("${it.date.monthValue}월 ${it.date.dayOfMonth}일 · $state", color = if (it.state == FixedState.CONFIRM) c.priInk else c.mut, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 1.dp))
                }
                Text((if (it.approx) "약 " else "") + num(it.amount) + "원", color = if (done) c.ink else c.mut, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 8.dp))
            }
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
