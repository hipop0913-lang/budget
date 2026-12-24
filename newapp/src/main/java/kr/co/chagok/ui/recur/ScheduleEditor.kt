package kr.co.chagok.ui.recur

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.Freq
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.DayPickerDialog
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.MoneyCommas
import kr.co.chagok.ui.common.Segmented
import kr.co.chagok.ui.common.assetLabel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.entry.AssetPicker
import kr.co.chagok.ui.entry.CategoryPicker
import kr.co.chagok.ui.theme.LocalAppColors
import kr.co.chagok.ui.theme.Pretendard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FREQS = listOf(Freq.DAILY, Freq.WEEKLY, Freq.MONTHLY, Freq.YEARLY)

/** 정기지출 · 반복 내역 추가 · 수정 (시안 공통 B) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleEditor(vm: LedgerViewModel, original: ScheduleEntity?, onEditEntry: (kr.co.chagok.data.EntryEntity) -> Unit = {},
                   onConfirm: (ScheduleEntity, LocalDate) -> Unit = { _, _ -> }, onClose: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var name by rememberSaveable { mutableStateOf(original?.name ?: "") }
    // 알림 이름 (0.49.0): 알림 문자의 가게 이름. 처음 연결할 때 기억한 것을 보고 고치거나 지울 수 있게
    var party by rememberSaveable { mutableStateOf(original?.counterparty ?: "") }
    var kind by rememberSaveable { mutableIntStateOf(original?.kind ?: Kind.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(original?.amount?.toString() ?: "") }
    var category by rememberSaveable { mutableStateOf(original?.category ?: "") }
    var account by rememberSaveable { mutableStateOf(original?.account ?: "미지정") }
    var toAccount by rememberSaveable { mutableStateOf(original?.toAccount ?: "") }
    var freq by rememberSaveable { mutableStateOf(original?.freq ?: Freq.MONTHLY) }
    var start by rememberSaveable { mutableStateOf(original?.startDate ?: today.toString()) }
    var anchor by rememberSaveable { mutableIntStateOf(original?.anchor ?: today.dayOfMonth) }
    var mode by rememberSaveable { mutableStateOf(original?.mode ?: ScheduleMode.AUTO) }
    var enabled by rememberSaveable { mutableStateOf(original?.enabled ?: true) }
    // 누구 것 (0.47.0): 가족 공통 또는 구성원 한 사람 (보험료처럼 각자 내는 것)
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    var owner by rememberSaveable { mutableStateOf(original?.owner ?: "") }
    var picker by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf(false) }
    val icons = data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon }
    BackHandler(onBack = onClose)

    fun anchorFor(f: String, d: LocalDate) = when (f) { Freq.WEEKLY -> d.dayOfWeek.value; Freq.YEARLY -> d.monthValue * 100 + d.dayOfMonth; Freq.MONTHLY -> d.dayOfMonth; else -> 1 }

    fun save() {
        val a = amount.toLongOrNull() ?: 0
        when {
            name.isBlank() -> { error = "이름을 입력해주세요"; return }
            a <= 0 -> { error = "금액을 입력해주세요"; return }
            kind != Kind.TRANSFER && category.isBlank() -> { error = "분류를 골라주세요"; return }
            kind == Kind.TRANSFER && (toAccount.isBlank() || toAccount == account) -> { error = "입금 자산을 출금과 다르게 골라주세요"; return }
        }
        vm.saveSchedule((original ?: ScheduleEntity(name = "", amount = 0, startDate = start, nextDate = start)).copy(
            name = name.trim(), kind = kind, amount = a, category = if (kind == Kind.TRANSFER) "" else category, account = account, toAccount = if (kind == Kind.TRANSFER) toAccount else "",
            note = name.trim(), counterparty = party.trim(), freq = freq, anchor = anchor, startDate = start, mode = mode, enabled = enabled,
            owner = if (own.inFamily) owner else original?.owner ?: "",
        )) { onClose() }
    }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onClose)
            Text(if (original == null) "정기지출 · 반복 추가" else "정기지출 · 반복 수정", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 2.dp))
            if (original != null) IconButton(Icons.Trash, "일정 삭제", { askDelete = true }, tint = c.sub)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf("지출", "수입", "이체"), kind, { kind = it; category = "" }, Modifier.padding(top = 4.dp), colors = listOf(c.pri, c.inc, c.transfer))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).card(c).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val root = category.substringBefore(" › ")
                CategoryBadge(root, icons[(if (kind == Kind.INCOME) "1:" else "0:") + root] ?: "", kind, 44.dp)
                Box(Modifier.weight(1f).padding(start = 12.dp)) {
                    if (name.isEmpty()) Text("이름 (예: 통신비 · 넷플릭스 · 적금)", color = c.mut, fontSize = 17.sp)
                    BasicTextField(name, { name = it.take(30); error = "" }, singleLine = true, textStyle = TextStyle(color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Pretendard),
                        cursorBrush = SolidColor(c.pri), modifier = Modifier.fillMaxWidth().semantics { contentDescription = "일정 이름" })
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).card(c)) {
                Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("금액", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(64.dp))
                    Box(Modifier.weight(1f)) {
                        if (amount.isEmpty()) Text("0", color = c.mut, fontSize = 18.sp)
                        BasicTextField(amount, { v -> amount = v.filter { it.isDigit() }.trimStart('0').take(12); error = "" }, singleLine = true,
                            textStyle = TextStyle(color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Pretendard), cursorBrush = SolidColor(c.pri),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), visualTransformation = MoneyCommas,
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "금액" })
                    }
                    Text("원", color = c.sub, fontSize = 15.sp)
                }
                Line()
                if (kind != Kind.TRANSFER) {
                    PickRow("분류", category.ifBlank { "분류 고르기" }, category.isBlank()) { picker = "category" }
                    Line()
                }
                PickRow(if (kind == Kind.TRANSFER) "출금" else "자산", assetLabel(account)) { picker = "account" }
                if (kind == Kind.TRANSFER) { Line(); PickRow("입금", if (toAccount.isBlank()) "입금 자산 고르기" else assetLabel(toAccount), toAccount.isBlank()) { picker = "to" } }
                Line()
                Row(Modifier.fillMaxWidth().height(54.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("알림 이름", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(64.dp))
                    Box(Modifier.weight(1f)) {
                        if (party.isEmpty()) Text("문자에 찍히는 가게 이름", color = c.mut, fontSize = 15.sp)
                        BasicTextField(party, { party = it.take(30) }, singleLine = true, textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontFamily = Pretendard),
                            cursorBrush = SolidColor(c.pri), modifier = Modifier.fillMaxWidth().semantics { contentDescription = "알림 이름" })
                    }
                    if (party.isNotEmpty()) IconButton(Icons.Close, "알림 이름 지우기", { party = "" }, tint = c.mut)
                }
            }
            if (own.inFamily) OwnerChips(own, owner) { owner = it }
            // 반복
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).card(c).padding(16.dp)) {
                Text("반복", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("매일", "매주", "매월", "매년").forEachIndexed { i, label ->
                        val on = FREQS[i] == freq
                        Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                            .clickable(role = Role.RadioButton) { freq = FREQS[i]; anchor = anchorFor(FREQS[i], LocalDate.parse(start)) }
                            .semantics { contentDescription = label + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                            Text(label, color = if (on) c.onPri else c.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
                        }
                    }
                }
                when (freq) {
                    Freq.MONTHLY -> {
                        Text("매월 며칠", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                        for (w in 0 until 5) Row(Modifier.fillMaxWidth()) {
                            for (k in 0 until 7) {
                                val d = w * 7 + k + 1
                                val on = d == anchor
                                Box(Modifier.weight(1f).height(36.dp).padding(2.dp).clip(RoundedCornerShape(10.dp)).background(if (on) c.pri else Color.Transparent)
                                    .then(if (d <= 31) Modifier.clickable { anchor = d } else Modifier), contentAlignment = Alignment.Center) {
                                    if (d <= 31) Text(if (d == 31) "말일" else "$d", color = if (on) c.onPri else c.ink, fontSize = if (d == 31) 12.sp else 14.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                    Freq.WEEKLY -> Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("월", "화", "수", "목", "금", "토", "일").forEachIndexed { i, d ->
                            val on = anchor == i + 1
                            Box(Modifier.weight(1f).size(38.dp).clip(CircleShape).background(if (on) c.pri else c.card2).clickable { anchor = i + 1 }, contentAlignment = Alignment.Center) {
                                Text(d, color = if (on) c.onPri else c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    else -> {}
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).clickable { picker = "start" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (freq == Freq.YEARLY) "날짜 · 시작" else "시작", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(80.dp))
                    Text(LocalDate.parse(start).format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREAN)), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Icons.Chevron, c.mut, 16.dp)
                }
                Text("다음 날짜 · " + Recur.firstOnOrAfter(maxOf(LocalDate.parse(start), if (original == null) LocalDate.parse(start) else today), freq, anchor).format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)) +
                    " · " + Recur.label(freq, anchor), color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            // 그날이 오면
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).card(c).padding(16.dp)) {
                Text("그날이 오면", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                listOf(ScheduleMode.AUTO to ("자동으로 입력" to "그날 가계부에 바로 들어가요 (넷플릭스처럼 금액이 같을 때)"),
                    ScheduleMode.CONFIRM to ("확인하고 입력" to "정기·할부에 \"확인 필요\"로 알려주고 금액을 고쳐서 입력 (관리비처럼 금액이 바뀔 때)")).forEach { (m, t) ->
                    val on = m == mode
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton) { mode = m }.padding(vertical = 8.dp)
                        .semantics { contentDescription = t.first + if (on) ", 선택됨" else "" }, verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 2.dp).size(20.dp).clip(CircleShape).border(2.dp, if (on) c.pri else c.mut, CircleShape), contentAlignment = Alignment.Center) {
                            if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(c.pri))
                        }
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(t.first, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(t.second, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
            if (original != null) PastRuns(vm, original, onEditEntry, onConfirm)
            if (original != null) Row(Modifier.fillMaxWidth().padding(top = 12.dp).card(c).clickable { enabled = !enabled }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("잠시 멈추기", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(Modifier.width(46.dp).height(28.dp).clip(RoundedCornerShape(14.dp)).background(if (!enabled) c.pri else c.line), contentAlignment = if (!enabled) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.padding(3.dp).size(22.dp).clip(CircleShape).background(Color.White))
                }
            }
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            Box(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp).height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.pri).clickable(role = Role.Button) { save() },
                contentAlignment = Alignment.Center) { Text("저장하기", color = c.onPri, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
        }
    }

    when (picker) {
        "category" -> ModalBottomSheet(onDismissRequest = { picker = "" }, containerColor = c.card) {
            CategoryPicker(data.categories.filter { it.income == (kind == Kind.INCOME) && !it.archived }, kind) { category = it; if (name.isBlank()) name = it.substringAfterLast(" › "); picker = "" }
        }
        "account", "to" -> ModalBottomSheet(onDismissRequest = { picker = "" }, containerColor = c.card) {
            AssetPicker(data.assets.filter { !it.archived && !it.hidden },
                data.groups.sortedBy { it.position }.map { it.name }, if (picker == "to") toAccount else account,
                others = true) { if (picker == "to") toAccount = it else account = it; picker = "" }
        }
        "start" -> DayPickerDialog(LocalDate.parse(start), vm.periods.weekStart, onDismiss = { picker = "" }) { d ->
            start = d.toString(); anchor = anchorFor(freq, d).let { if (freq == Freq.MONTHLY && anchor in 1..31 && original != null) anchor else it }; picker = ""
        }
    }
    if (askDelete && original != null) kr.co.chagok.ui.common.ConfirmSheet("${original.name} 일정을 삭제할까요?", "앞으로 더 들어가지 않아요. 이미 가계부에 들어간 내역은 그대로예요.", "삭제",
        onConfirm = { vm.deleteSchedule(original); askDelete = false; onClose() }, onDismiss = { askDelete = false })
}

@Composable
private fun Line() {
    val c = LocalAppColors.current
    Box(Modifier.fillMaxWidth().padding(start = 80.dp, end = 16.dp).height(1.dp).background(c.line))
}

@Composable
private fun PickRow(label: String, value: String, muted: Boolean = false, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().height(50.dp).clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp).semantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 13.sp, modifier = Modifier.width(64.dp))
        Text(value, color = if (muted) c.mut else c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(Icons.Chevron, c.mut, 16.dp)
    }
}

/** 누구 것: 가족 공통 · 구성원 (나 먼저). 고른 사람 것이면 그 사람 폰에 온 알림하고만 맞춰 봐요 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun OwnerChips(own: kr.co.chagok.data.Ownership, owner: String, onPick: (String) -> Unit) {
    val c = LocalAppColors.current
    val people = listOf("" to "가족 공통") + own.names.entries.sortedBy { it.key != own.me }.map { it.key to (it.value.ifBlank { "이름 없음" } + if (it.key == own.me) " (나)" else "") }
    // 가족을 나간 사람 것은 공통으로 보여 줌
    val current = if (owner.isNotEmpty() && owner !in own.names) "" else owner
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).card(c).padding(16.dp)) {
        Text("소유자", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            people.forEach { (uid, label) ->
                val on = uid == current
                Box(Modifier.height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                    .clickable(role = Role.RadioButton) { onPick(uid) }.semantics { contentDescription = "소유자 $label" + if (on) ", 선택됨" else "" }
                    .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.onPri else c.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
                }
            }
        }
    }
}

/** 정기지출 '지난 내역' (0.57.0, 시안 ④): 최근 6회 · 회차마다 묶인 내역과 금액 차이, 건너뜀, 내역 없음 → 회차 창. 최근 6회 평균 */
@Composable
private fun PastRuns(vm: LedgerViewModel, sc: ScheduleEntity, onEditEntry: (kr.co.chagok.data.EntryEntity) -> Unit, onConfirm: (ScheduleEntity, LocalDate) -> Unit) {
    val c = LocalAppColors.current
    val d by vm.data.collectAsStateWithLifecycle()
    val r by vm.recur.collectAsStateWithLifecycle()
    val live = r.schedules.firstOrNull { it.id == sc.id } ?: sc
    val today = LocalDate.now()
    val rows = remember(live, r.runs, d.entries, today) { kr.co.chagok.collect.RecurMatch.history(live, r.runs, d.entries, today) }
    if (rows.isEmpty()) return
    val avg = kr.co.chagok.collect.RecurMatch.historyAverage(rows)
    var occ by remember { mutableStateOf<LocalDate?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val names = kr.co.chagok.ui.common.LocalAssetNames.current
    fun md(s: String) = runCatching { LocalDate.parse(s) }.getOrNull()?.let { "${it.monthValue}월 ${it.dayOfMonth}일" } ?: s
    Text("지난 내역", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, start = 4.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().card(c).padding(horizontal = 16.dp, vertical = 4.dp)) {
        rows.forEachIndexed { i, row ->
            val e = row.entry
            val label = "${md(row.date)} " + when { e != null -> kr.co.chagok.ui.common.num(e.amount) + "원"; row.state == kr.co.chagok.collect.RecurMatch.Past.SKIPPED -> "건너뜀"; else -> "내역 없음, 연결하기" }
            Row(Modifier.fillMaxWidth().clickable(enabled = row.state != kr.co.chagok.collect.RecurMatch.Past.SKIPPED, role = Role.Button) {
                if (e != null) onEditEntry(e) else occ = LocalDate.parse(row.date)
            }.semantics(mergeDescendants = true) { contentDescription = label }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${row.date.substring(5, 7).toInt()}월", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(38.dp))
                when {
                    e != null -> {
                        val diff = e.amount - live.amount
                        Text(md(e.date) + (e.account.takeIf { it.isNotBlank() && it != "미지정" }?.let { " · " + (names[it] ?: it) } ?: ""), color = c.sub, fontSize = 14.sp,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (diff != 0L) Text((if (diff > 0) "+" else "−") + kr.co.chagok.ui.common.num(kotlin.math.abs(diff)), color = if (diff > 0) c.priInk else c.sub,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                        Text(kr.co.chagok.ui.common.num(e.amount), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    row.state == kr.co.chagok.collect.RecurMatch.Past.SKIPPED -> Text("건너뜀", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    else -> Row(Modifier.weight(1f)) {
                        Text("내역 없음 · ", color = c.sub, fontSize = 14.sp)
                        Text("연결하기 ›", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            if (i < rows.lastIndex || avg > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        }
        if (avg > 0) Row(Modifier.fillMaxWidth().padding(vertical = 13.dp)) {
            Text("최근 ${rows.count { it.entry != null }}회 평균", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(kr.co.chagok.ui.common.num(avg) + "원", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
    occ?.let { at ->
        OccurrenceSheet(vm, live, at, onLinked = { t -> occ = null; android.widget.Toast.makeText(context, t, android.widget.Toast.LENGTH_SHORT).show() },
            onEdit = { occ = null; onConfirm(live, at) }, onDismiss = { occ = null })
    }
}
