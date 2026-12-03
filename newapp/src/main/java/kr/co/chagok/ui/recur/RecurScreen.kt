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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.FavoriteEntity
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
) {
    val c = LocalAppColors.current
    val r by vm.recur.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    var month by remember { mutableStateOf(vm.periods.period(LocalDate.now())) }
    val from = vm.periods.start(month); val to = vm.periods.end(month)
    val plan = remember(r, from, to) { PlanCalc.plan(r, from, to) }
    val icons = remember(data.categories) { data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon } }
    var adding by remember { mutableStateOf(false) }
    var fav by remember { mutableStateOf<FavoriteEntity?>(null) }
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
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            // 이번 달 나갈 돈
            item {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${month.monthValue}월에 나갈 돈", color = c.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { month = month.minusMonths(1) }.semantics { contentDescription = "이전 달" }, contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 16.dp) }
                        Box(Modifier.size(32.dp).clip(CircleShape).clickable { month = month.plusMonths(1) }.semantics { contentDescription = "다음 달" }, contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 16.dp) }
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(won(plan.total), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
                        Text("낸 것 ${num(plan.paid)} · 남은 것 ${num(plan.remaining)}", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, bottom = 5.dp))
                    }
                    if (plan.total > 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.card2)
                        .semantics { contentDescription = "낸 것 ${won(plan.paid)}, 남은 것 ${won(plan.remaining)}" }) {
                        Box(Modifier.fillMaxWidth((plan.paid.toFloat() / plan.total).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(c.inc))
                    }
                    if (plan.installmentLeft > 0) Text("남은 할부 총액 ${won(plan.installmentLeft)}", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            item { Section("이번 달 일정") }
            if (plan.items.isEmpty()) item {
                Text("이 달에는 일정이 없어요. 오른쪽 위 \"추가\"로 통신비 · 구독료 · 적금 같은 정기 일정을 넣어보세요.", color = c.sub, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
            }
            items(plan.items, key = { "${it.schedule?.id}-${it.installment?.id}-${it.part}-${it.date}" }) { it ->
                PlanRow(it, icons, onClick = { it.schedule?.let(onSchedule) ?: it.installment?.let(onInstallment) },
                    onConfirm = { it.schedule?.let { s -> onConfirm(s, it.date) } }, onSkip = { it.schedule?.let { s -> vm.markRun(s.id, it.date.toString(), -1) } })
            }
            // 전체
            if (r.schedules.isNotEmpty()) {
                item { Section("정기·반복 ${r.schedules.size}개") }
                items(r.schedules, key = { "s${it.id}" }) { s ->
                    ListRow(icons[(if (s.kind == Kind.INCOME) "1:" else "0:") + s.category.substringBefore(" › ")] ?: "", s.category.substringBefore(" › "), s.kind,
                        s.name + if (!s.enabled) " (멈춤)" else "", Recur.label(s.freq, s.anchor) + " · " + if (s.mode == ScheduleMode.AUTO) "자동 입력" else "확인하고 입력",
                        (if (s.mode == ScheduleMode.CONFIRM) "약 " else "") + num(s.amount)) { onSchedule(s) }
                }
            }
            if (r.installments.isNotEmpty()) {
                item { Section("할부 ${r.installments.size}건") }
                items(r.installments, key = { "i${it.id}" }) { i ->
                    val done = PlanCalc.doneCount(i, r)
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable { onInstallment(i) }.padding(14.dp)
                        .semantics { contentDescription = "${i.name} 할부 ${i.months}개월 중 ${done}회, 남은 ${won(PlanCalc.remaining(i, r))}" }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(i.name, color = if (i.closed) c.mut else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("${num(i.total)}원 · ${i.months}개월" + if (i.closed) " · 끝" else "", color = c.sub, fontSize = 12.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("월 ${num(Recur.partAmount(i.total, i.months, 2))}", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                Text("남은 ${num(PlanCalc.remaining(i, r))}", color = c.sub, fontSize = 11.sp)
                            }
                        }
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.card2)) {
                                Box(Modifier.fillMaxWidth((done.toFloat() / i.months).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (i.closed) c.mut else c.pri))
                            }
                            Text("$done/${i.months}회", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            if (r.favorites.isNotEmpty()) {
                item { Section("즐겨찾기 ${r.favorites.size}개 · 입력 화면 위에 보여요") }
                items(r.favorites, key = { "f${it.id}" }) { f ->
                    ListRow(icons[(if (f.kind == Kind.INCOME) "1:" else "0:") + f.category.substringBefore(" › ")] ?: "", f.category.substringBefore(" › "), f.kind,
                        f.name, listOf(f.category, f.account).filter { it.isNotBlank() }.joinToString(" · "), if (f.amount > 0) num(f.amount) else "") { fav = f }
                }
            }
        }
    }

    if (adding) ModalBottomSheet(onDismissRequest = { adding = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text("무엇을 추가할까요?", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            AddRow("정기지출 · 반복 내역", "통신비 · 구독료 · 적금 · 용돈처럼 돌아오는 것") { adding = false; onSchedule(null) }
            AddRow("할부", "내역 추가에서 카드 지출을 넣고 \"할부\"에서 개월 수를 골라요") { adding = false; onNewEntry() }
            AddRow("즐겨찾기", "내역 추가 화면 아래 \"즐겨찾기\"로 지금 내용을 저장해요") { adding = false; onNewEntry() }
        }
    }
    fav?.let { f ->
        AlertDialog(onDismissRequest = { fav = null }, title = { Text(f.name) }, text = { Text("입력 화면 위 즐겨찾기에서 빼요. 이미 입력한 내역은 그대로예요.") },
            confirmButton = { TextButton({ vm.deleteFavorite(f); fav = null }) { Text("즐겨찾기 삭제", color = c.pri) } },
            dismissButton = { TextButton({ fav = null }) { Text("닫기") } })
    }
}

@Composable
private fun Section(t: String) {
    val c = LocalAppColors.current
    Text(t, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 2.dp))
}

@Composable
private fun AddRow(t: String, sub: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Chevron, c.mut, 16.dp)
    }
}

@Composable
private fun ListRow(icon: String, root: String, kind: Int, title: String, sub: String, amount: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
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
    val (label, bg, fg) = when (p.status) {
        PlanStatus.AUTO_DONE -> Triple("자동 입력됨", c.incSoft, c.incInk)
        PlanStatus.DONE -> Triple("입력됨", c.incSoft, c.incInk)
        PlanStatus.CONFIRM -> Triple("확인 필요", c.priSoft, c.priInk)
        PlanStatus.SKIPPED -> Triple("건너뜀", c.card2, c.mut)
        PlanStatus.TODAY -> Triple("오늘", c.priSoft, c.priInk)
        PlanStatus.SOON -> Triple("${p.daysLeft}일 남음", c.card2, c.sub)
        PlanStatus.LATER -> Triple("예정", c.card2, c.sub)
    }
    val amountColor = when { p.status == PlanStatus.SKIPPED -> c.mut; p.kind == Kind.INCOME -> c.inc; p.kind == Kind.TRANSFER -> c.transfer; else -> c.pri }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)
        .semantics { contentDescription = "${p.date.dayOfMonth}일 ${p.title} ${won(p.amount)}, $label" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${p.date.dayOfMonth}", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text("일", color = c.mut, fontSize = 10.sp)
            }
            CategoryBadge(root, icons[(if (p.kind == Kind.INCOME) "1:" else "0:") + root] ?: "", p.kind, 38.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(p.title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.sub, color = c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text((if (p.approx) "약 " else "") + (if (p.kind == Kind.INCOME) "+" else if (p.kind == Kind.TRANSFER) "" else "-") + num(p.amount), color = amountColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Box(Modifier.padding(top = 3.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        if (p.status == PlanStatus.CONFIRM || (p.status == PlanStatus.TODAY && p.schedule?.mode == ScheduleMode.CONFIRM)) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1.4f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(c.pri).clickable(role = Role.Button, onClick = onConfirm)
                    .semantics { contentDescription = "${p.title} 금액 확인하고 입력" }, contentAlignment = Alignment.Center) {
                    Text("금액 확인하고 입력", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(c.card2).clickable(role = Role.Button, onClick = onSkip)
                    .semantics { contentDescription = "${p.title} 이번엔 건너뛰기" }, contentAlignment = Alignment.Center) {
                    Text("이번엔 건너뛰기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
