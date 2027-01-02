package kr.co.chagok.ui.recur

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

/** 정기 · 할부 (시안 R-1 다가오는 일정 한 장) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurScreen(
    vm: LedgerViewModel, onBack: () -> Unit, onSchedule: (ScheduleEntity?) -> Unit, onInstallment: (InstallmentEntity) -> Unit,
    onConfirm: (ScheduleEntity, LocalDate) -> Unit, onNewEntry: () -> Unit,
    onOccurrence: (ScheduleEntity, LocalDate) -> Unit = { s, _ -> onSchedule(s) },
) {
    val c = LocalAppColors.current
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    val r by vm.recur.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    var month by remember { mutableStateOf(vm.periods.period(LocalDate.now())) }
    val from = vm.periods.start(month); val to = vm.periods.end(month)
    val plan = remember(r, from, to, data.entries) { PlanCalc.plan(r, from, to, entries = data.entries) }
    val icons = remember(data.categories) { data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon } }
    var adding by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 전체 · 1 정기 · 2 할부
    var showEnded by remember { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) } // 정기·반복 · 할부 전체 목록 (0.58.2: 접어 둠)
    val active = remember(r) { r.installments.filter { !PlanCalc.finished(it, r) } }
    val ended = remember(r) { r.installments.filter { PlanCalc.finished(it, r) } }
    val purple = if (c.dark) Color(0xFF9B7BFF) else Color(0xFF7A5AF0)
    val loose = remember(data.entries, r) { LooseInstallments.find(data.entries, r) }
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text("정기·할부", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 2.dp))
            Row(Modifier.padding(end = 8.dp).height(38.dp).clip(RoundedCornerShape(19.dp)).background(c.card).clickable(role = Role.Button) { adding = true }
                .padding(horizontal = 14.dp).semantics { contentDescription = "정기·할부 추가" }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Plus, c.ink, 16.dp)
                Text("추가", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
            }
        }
        // 0.25.0 시안 ①: 전체 · 정기 · 할부 탭
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(4.dp)) {
            listOf("전체", "정기 ${r.schedules.size}", "할부 ${active.size}").forEachIndexed { k, label ->
                val on = tab == k
                Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(11.dp)).background(if (on) c.card else Color.Transparent)
                    .clickable(role = Role.Tab) { tab = k }.semantics { contentDescription = label; selected = on }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.ink else c.mut, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        val shown = when (tab) { 1 -> plan.items.filter { it.schedule != null }; 2 -> plan.items.filter { it.installment != null }; else -> plan.items }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            val cur = shown.filter { !it.overdue }
            val late = shown.filter { it.overdue }
            if (tab != 2) item {
                val (total, paid) = if (tab == 1) PlanCalc.sum(cur) else plan.total to plan.paid
                val ya = if (if (tab == 1) PlanCalc.approx(cur) else plan.approx) "약 " else ""
                val moved = if (tab == 1) PlanCalc.transfer(cur) else plan.transfer
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (tab == 1) "${month.monthValue}월 정기지출" else "${month.monthValue}월 납부 예정액", color = c.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { month = month.minusMonths(1) }.semantics { contentDescription = "이전 달" }, contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 16.dp) }
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { month = month.plusMonths(1) }.semantics { contentDescription = "다음 달" }, contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 16.dp) }
                    }
                    Text(ya + won(total), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text("낸 돈 ${num(paid)} · 남은 $ya${num(total - paid)}", color = c.sub, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
                    if (total > 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.card2)
                        .semantics { contentDescription = "낸 돈 ${won(paid)}, 남은 돈 $ya${won(total - paid)}" }) {
                        Box(Modifier.fillMaxWidth((paid.toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(c.inc))
                    }
                    if (moved > 0) Text("저축·이체 ${won(moved)}은 따로", color = c.sub, fontSize = 12.5.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
            if (tab == 2) item { InstallmentSummary(month, active, r, purple) }
            if (tab != 1 && loose.isNotEmpty()) item { LooseCard(loose) { vm.bindInstallment(it) } }
            if (tab != 2) {
                val rowOf: @Composable (PlanItem) -> Unit = { it ->
                    PlanRow(it, icons, onClick = { it.schedule?.let { s -> onOccurrence(s, it.date) } ?: it.installment?.let(onInstallment) },
                        onConfirm = { it.schedule?.let { s -> onConfirm(s, it.date) } }, onSkip = { it.schedule?.let { s -> vm.markRun(s.id, it.date.toString(), -1) } })
                }
                if (late.isNotEmpty()) {
                    item { Section("지난달 확인 안 한 것") }
                    items(late, key = { "late-${it.schedule?.id}-${it.date}" }) { rowOf(it) }
                }
                item { Section("이번 달 일정") }
                if (cur.isEmpty()) item {
                    Text("이 달에는 일정이 없어요", color = c.sub, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
                }
                items(cur, key = { "${it.schedule?.id}-${it.installment?.id}-${it.part}-${it.date}" }) { rowOf(it) }
                val nInst = if (tab == 0) r.installments.size else 0
                if (r.schedules.size + nInst > 0) item {
                    val label = if (nInst > 0) "정기·반복 ${r.schedules.size}개 · 할부 ${nInst}건" else "정기·반복 전체 ${r.schedules.size}개"
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c, 18.dp).clickable(role = Role.Button) { showAll = !showAll }
                        .padding(horizontal = 16.dp, vertical = 14.dp).semantics { contentDescription = label + if (showAll) ", 접기" else ", 펼치기" },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Text(if (showAll) "접기" else "펼치기", color = c.sub, fontSize = 13.sp)
                    }
                }
            }
            if (tab != 2 && showAll && r.schedules.isNotEmpty()) {
                item { Section("정기·반복 ${r.schedules.size}개") }
                items(r.schedules, key = { "s${it.id}" }) { s ->
                    ListRow(icons[(if (s.kind == Kind.INCOME) "1:" else "0:") + s.category.substringBefore(" › ")] ?: "", s.category.substringBefore(" › "), s.kind,
                        s.name + if (!s.enabled) " (멈춤)" else "", (own.scheduleOwner(s)?.let { "$it · " } ?: "") + Recur.label(s.freq, s.anchor) + " · " + if (s.mode == ScheduleMode.AUTO) "자동 입력" else "확인하고 입력",
                        (if (s.mode == ScheduleMode.CONFIRM) "약 " else "") + num(s.amount)) { onSchedule(s) }
                }
            }
            if (tab == 2) {
                item { Section("진행 중") }
                if (active.isEmpty()) item {
                    Text("진행 중인 할부가 없어요", color = c.sub, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
                }
                items(active, key = { "a${it.id}" }) { i -> InstallmentRow(i, r, month, icons, purple) { onInstallment(i) } }
                if (ended.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 8.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { showEnded = !showEnded }
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("끝난 할부", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("${ended.size}개 " + if (showEnded) "접기" else "보기", color = c.sub, fontSize = 13.sp)
                        }
                    }
                    if (showEnded) items(ended, key = { "e${it.id}" }) { i -> InstallmentRow(i, r, month, icons, purple) { onInstallment(i) } }
                }
            }
            if (tab == 0 && showAll && r.installments.isNotEmpty()) {
                item { Section("할부 ${r.installments.size}건") }
                items(r.installments, key = { "i${it.id}" }) { i -> InstallmentRow(i, r, month, icons, purple) { onInstallment(i) } }
            }
        }
    }

    if (adding) ModalBottomSheet(onDismissRequest = { adding = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text("무엇을 추가할까요?", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            AddRow("정기지출 · 반복 내역") { adding = false; onSchedule(null) }
            AddRow("할부") { adding = false; onNewEntry() }
        }
    }
}

/** 할부 탭 위: 남은 할부 · 이번 달 나갈 돈 · 끝나는 달 */
@Composable
private fun InstallmentSummary(month: java.time.YearMonth, active: List<InstallmentEntity>, r: kr.co.chagok.ui.RecurData, purple: Color) {
    val c = LocalAppColors.current
    val left = active.sumOf { PlanCalc.remaining(it, r) }
    val thisMonth = active.sumOf { i ->
        val start = LocalDate.parse(i.startDate)
        (1..i.months).filter { java.time.YearMonth.from(Recur.partDate(start, it)) == month }.sumOf { Recur.partAmount(i.total, i.months, it) }
    }
    val end = active.maxOfOrNull { PlanCalc.lastDate(it) }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).padding(16.dp)
        .semantics(mergeDescendants = true) { contentDescription = "남은 할부 ${won(left)}, ${month.monthValue}월 납부 예정액 ${won(thisMonth)}" + (end?.let { ", ${it.year}년 ${it.monthValue}월에 끝나요" } ?: "") }) {
        Text("남은 할부", color = c.sub, fontSize = 13.sp)
        Text(won(left), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("${month.monthValue}월 납부 예정액" to won(thisMonth), "끝나는 달" to (end?.let { "${it.year}년 ${it.monthValue}월" } ?: "-")).forEach { (k, v) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(k, color = c.sub, fontSize = 12.sp)
                    Text(v, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

/** 할부 한 줄: 이번 달 회차 날짜 · 회차 막대 · 남은 금액 */
@Composable
private fun InstallmentRow(i: InstallmentEntity, r: kr.co.chagok.ui.RecurData, month: java.time.YearMonth, icons: Map<String, String>, purple: Color, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val done = PlanCalc.doneCount(i, r)
    val finished = PlanCalc.finished(i, r)
    val start = LocalDate.parse(i.startDate)
    val partNow = (1..i.months).firstOrNull { java.time.YearMonth.from(Recur.partDate(start, it)) == month }
    val next = PlanCalc.nextPart(i, r)
    val n = partNow ?: next ?: i.months
    val date = Recur.partDate(start, n)
    val made = PlanCalc.paid(i, r, n)
    val left = PlanCalc.remaining(i, r)
    val today = LocalDate.now()
    val (label, bg, fg) = when {
        finished -> Triple(if (i.closed) "멈춤" else "끝", c.card2, c.mut)
        made -> Triple("✓ 자동 입력됨", c.save.copy(alpha = 0.14f), c.save)
        partNow == null -> Triple("이번 달 없음", c.card2, c.mut)
        date == today -> Triple("오늘", c.priSoft, c.priInk)
        java.time.temporal.ChronoUnit.DAYS.between(today, date) in 1..7 -> Triple("${java.time.temporal.ChronoUnit.DAYS.between(today, date)}일 남음", c.card2, c.sub)
        else -> Triple("예정", c.card2, c.sub)
    }
    val root = i.category.substringBefore(" › ")
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics { contentDescription = "${i.name} 할부 ${i.months}개월 중 ${done}회, 남은 ${won(left)}, $label" }, verticalAlignment = Alignment.Top) {
        Column(Modifier.width(34.dp).padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${date.dayOfMonth}", color = if (finished) c.mut else c.ink, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Text("일", color = c.mut, fontSize = 10.sp)
        }
        CategoryBadge(root, icons["0:$root"] ?: "", Kind.EXPENSE, 38.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(i.name + " 할부", color = if (finished) c.mut else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${i.months}개월 중 ${n}회차" + (if (i.account.isNotBlank() && i.account != "미지정") " · ${i.account}" else ""), color = c.sub, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.card2)) {
                Box(Modifier.fillMaxWidth((done.toFloat() / i.months).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (finished) c.mut else purple))
            }
            Text(if (finished) "${num(i.total)}원 · ${i.months}개월 끝" else "남은 ${num(left)}원 · ${i.months - done}회", color = c.mut, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("-" + num(Recur.partAmount(i.total, i.months, n)), color = if (finished) c.mut else c.pri, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Box(Modifier.padding(top = 3.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp)) {
                Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun Section(t: String) {
    val c = LocalAppColors.current
    Text(t, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 2.dp))
}

@Composable
private fun AddRow(t: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Icon(Icons.Chevron, c.mut, 16.dp)
    }
}

@Composable
private fun ListRow(icon: String, root: String, kind: Int, title: String, sub: String, amount: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(root, icon, kind, 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, color = c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (amount.isNotEmpty()) Text(amount, color = if (kind == Kind.INCOME) c.inc else c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun PlanRow(p: PlanItem, icons: Map<String, String>, onClick: () -> Unit, onConfirm: () -> Unit, onSkip: () -> Unit) {
    val c = LocalAppColors.current
    val root = (p.schedule?.category ?: p.installment?.category ?: "").substringBefore(" › ")
    val (text, line) = PlanCalc.line(p)
    val (bg, fg) = when (p.status) {
        PlanStatus.AUTO_DONE, PlanStatus.DONE -> c.save.copy(alpha = 0.14f) to c.save
        PlanStatus.CONFIRM, PlanStatus.TODAY -> c.priSoft to c.priInk
        PlanStatus.SKIPPED -> c.card2 to c.mut
        else -> c.card2 to c.sub
    }
    val label = (if (p.status == PlanStatus.AUTO_DONE || p.status == PlanStatus.DONE) "✓ " else "") + text
    // 입력 · 건너뜀 끝난 줄은 흐리게, 남은 일정만 진하게 (0.50.1)
    val done = p.status == PlanStatus.AUTO_DONE || p.status == PlanStatus.DONE || p.status == PlanStatus.SKIPPED
    val amountColor = when { done -> c.sub; p.kind == Kind.INCOME -> c.inc; p.kind == Kind.TRANSFER -> c.transfer; else -> c.pri }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable(onClick = onClick).alpha(if (done) 0.5f else 1f).padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics { contentDescription = (if (p.overdue) "${p.date.monthValue}월 ${p.date.dayOfMonth}일" else "${p.date.dayOfMonth}일") + " ${p.title} ${won(p.amount)}, $text" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(38.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (p.overdue) Text("${p.date.monthValue}/${p.date.dayOfMonth}", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Black)
                else {
                    Text("${p.date.dayOfMonth}", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("일", color = c.mut, fontSize = 10.sp)
                }
            }
            CategoryBadge(root, icons[(if (p.kind == Kind.INCOME) "1:" else "0:") + root] ?: "", p.kind, 38.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(p.title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val who = p.schedule?.let { kr.co.chagok.ui.common.LocalOwnership.current.scheduleOwner(it) }
                Text((who?.let { "$it · " } ?: "") + line, color = c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
 Text((if (p.kind == Kind.INCOME) "+" else if (p.kind == Kind.TRANSFER) "" else "-") + num(p.amount), color = amountColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Box(Modifier.padding(top = 3.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        if (p.status == PlanStatus.CONFIRM || (p.status == PlanStatus.TODAY && p.schedule?.mode == ScheduleMode.CONFIRM)) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1.4f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(c.pri).clickable(role = Role.Button, onClick = onConfirm)
                    .semantics { contentDescription = "${p.title} 금액 확인하고 입력" }, contentAlignment = Alignment.Center) {
                    Text("금액 확인하고 입력", color = c.onPri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(c.card2).clickable(role = Role.Button, onClick = onSkip)
                    .semantics { contentDescription = "${p.title} 이번 회차 건너뛰기" }, contentAlignment = Alignment.Center) {
                    Text("이번 회차 건너뛰기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** 할부로 안 묶인 회차 내역 (예: '유산균 4개월치(2/2)'). 묶으면 할부 탭 · 홈 지출 예정에 나옴 (0.49.10) */
@Composable
private fun LooseCard(list: List<LooseInstallment>, onBind: (LooseInstallment) -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(16.dp)) {
        Text("할부로 안 묶인 내역", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        list.forEach { g ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(g.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${g.months}개월 · ${g.found.joinToString("·") { it.first.toString() }}회차 내역 있음 · ${g.last.monthValue}월 ${g.last.dayOfMonth}일 끝",
                        color = c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                Box(Modifier.padding(start = 12.dp).height(38.dp).clip(RoundedCornerShape(12.dp)).background(c.priSoft)
                    .clickable(role = Role.Button) { onBind(g) }.semantics { contentDescription = "${g.name} 할부로 묶기" }
                    .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text("할부로 묶기", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
