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

/** 예산 화면 (시안 B-1) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(vm: LedgerViewModel, onBack: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(view.month.toString()) }
    val ym = YearMonth.parse(month)
    val prev = ym.minusMonths(1)
    var editing by remember { mutableStateOf<String?>(null) } // 분류 ("" = 전체)
    var picking by remember { mutableStateOf(false) }
    var askCopy by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    val entries = remember(data.entries, ym, vm.periods) { vm.inPeriod(data.entries, ym) }
    val spentAll = entries.sumOf { it.expenseAmount }
    val budgets = data.budgets.filter { it.month == month }
    val whole = budgets.firstOrNull { it.category.isEmpty() }?.amount ?: 0
    val byCategory = budgets.filter { it.category.isNotEmpty() }
    val prevHas = data.budgets.any { it.month == prev.toString() }
    val rootOrder = remember(data.categories) { data.categories.filter { it.isRoot && !it.income }.associate { it.name to it.position } }
    val rows = byCategory.map { it to BudgetCalc.spent(entries, it.category) }
        .sortedWith(compareBy({ rootOrder[it.first.category.substringBefore(" › ")] ?: Int.MAX_VALUE }, { it.first.category }))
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
            item { WholeCard(vm, ym, whole, spentAll, byCategory.sumOf { it.amount }) { editing = "" } }
            item {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(top = 16.dp, bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("분류별 예산", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        if (rows.isNotEmpty()) Text("눌러서 금액 바꾸기", color = c.mut, fontSize = 12.sp)
                    }
                    if (rows.isEmpty()) Text("식비 · 생활비처럼 분류마다 쓸 돈을 정해 두면 넘을 때 바로 보여요.", color = c.sub, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
                    rows.forEach { (b, spent) -> CategoryRow(b, spent, iconOf(b.category)) { editing = b.category } }
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).clickable(role = Role.Button) { picking = true }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("+ 분류 예산 추가", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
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
            hint = if (cat.isEmpty()) "${ym.monthValue}월에 쓴 돈 ${num(spentAll)}원" else "${ym.monthValue}월에 쓴 돈 ${num(BudgetCalc.spent(entries, cat))}원",
            initial = current,
            onSave = { vm.saveBudget(ym, cat, it); editing = null },
            onDelete = if (current > 0) ({ vm.deleteBudget(ym, cat); editing = null }) else null,
            onDismiss = { editing = null },
        )
    }
    if (askCopy) AlertDialog(onDismissRequest = { askCopy = false }, title = { Text("지난달 예산으로 바꿀까요?") },
        text = { Text("${ym.monthValue}월에 정한 예산은 ${prev.monthValue}월 예산과 같게 바뀌어요.") },
        confirmButton = { TextButton({ vm.copyBudgets(prev, ym); askCopy = false }) { Text("바꾸기", color = c.pri) } },
        dismissButton = { TextButton({ askCopy = false }) { Text("취소") } })
}

@Composable
private fun WholeCard(vm: LedgerViewModel, month: YearMonth, whole: Long, spent: Long, categorySum: Long, onEdit: () -> Unit) {
    val c = LocalAppColors.current
    val thisMonth = month == vm.periods.period(LocalDate.now())
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).clickable(role = Role.Button, onClick = onEdit).padding(16.dp)
        .semantics { contentDescription = if (whole > 0) "${month.monthValue}월 예산 ${num(whole)}원 중 ${num(spent)}원 씀, 눌러서 바꾸기" else "전체 예산 정하기" }) {
        Text(if (thisMonth) "이번 달 예산" else "${month.monthValue}월 예산", color = c.sub, fontSize = 13.sp)
        if (whole <= 0) {
            Text("아직 정하지 않았어요", color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            Text(if (categorySum > 0) "분류 예산을 더하면 ${num(categorySum)}원 · 눌러서 전체 예산 정하기" else "눌러서 한 달에 쓸 돈 정하기",
                color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            return@Column
        }
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = c.ink, fontSize = 28.sp, fontWeight = FontWeight.Black)) { append(num(spent)) }
            withStyle(SpanStyle(color = c.sub, fontSize = 15.sp)) { append("  / ${num(whole)}원") }
        }, modifier = Modifier.padding(top = 2.dp))
        Bar(spent, whole, Modifier.padding(top = 12.dp), 10.dp)
        val left = whole - spent
        val days = BudgetCalc.daysLeft(vm.periods, month)
        val pct = (spent * 100 / whole).toInt()
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val msg = when {
                left < 0 -> "${num(-left)}원 넘었어요"
                days == 0L -> "남은 ${num(left)}원"
                else -> "남은 ${num(left)}원 · 하루 ${num(BudgetCalc.perDay(left, days))}원씩 쓰면 돼요"
            }
            Text(msg, color = if (left < 0) c.priInk else c.sub, fontSize = 13.sp, fontWeight = if (left < 0) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
            Text("$pct%", color = if (left < 0) c.priInk else c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun CategoryRow(b: BudgetEntity, spent: Long, icon: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val left = b.amount - spent
    val pct = (spent * 100 / b.amount).toInt()
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
        .semantics { contentDescription = "${b.category} 예산 ${num(b.amount)}원 중 ${num(spent)}원" + if (left < 0) ", ${num(-left)}원 초과" else ", ${num(left)}원 남음" },
        verticalAlignment = Alignment.Top) {
        CategoryBadge(b.category.substringBefore(" › "), icon, Kind.EXPENSE, 40.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(b.category.replace(" › ", " · "), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = c.ink, fontWeight = FontWeight.ExtraBold)) { append(num(spent)) }
                    withStyle(SpanStyle(color = c.sub)) { append(" / ${num(b.amount)}") }
                }, fontSize = 14.sp)
            }
            Bar(spent, b.amount, Modifier.padding(top = 8.dp), 7.dp)
            if (left < 0) Text("초과 ${num(-left)}원", color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 5.dp))
            else Text("남은 ${num(left)}원 · $pct%", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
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

/** 금액 입력 창 (천 단위 반점) */
@Composable
fun AmountDialog(title: String, hint: String, initial: Long, onSave: (Long) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit, autoFocus: Boolean = true) {
    val c = LocalAppColors.current
    var text by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focus.requestFocus() } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column {
            OutlinedTextField(text, { v -> text = v.filter { it.isDigit() }.take(12).trimStart('0') }, Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true, suffix = { Text("원") }, visualTransformation = MoneyCommas,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), placeholder = { Text("0") })
            Spacer(Modifier.height(8.dp))
            Text(hint, color = c.sub, fontSize = 13.sp)
        }
    }, confirmButton = {
        TextButton({ onSave(text.toLongOrNull() ?: 0) }, enabled = (text.toLongOrNull() ?: 0) > 0) { Text("저장", color = c.pri) }
    }, dismissButton = {
        Row {
            if (onDelete != null) TextButton(onDelete) { Text("예산 없애기", color = c.sub) }
            TextButton(onDismiss) { Text("취소") }
        }
    })
}
