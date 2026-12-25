package kr.co.chagok.ui.entry

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.DayPickerDialog
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.Segmented
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.theme.LocalAppColors
import kr.co.chagok.ui.theme.Pretendard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Field { NONE, AMOUNT, FEE }

/** 내역 입력 · 수정 (시안 E-1 폼 카드) */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntryEditor(vm: LedgerViewModel, original: EntryEntity?, defaultDate: LocalDate, draft: EntryEntity? = null, onSaved: (Long) -> Unit = {}, onClose: () -> Unit) {
    // draft: 알림 등에서 미리 채운 새 내역 (저장하면 onSaved 로 새 번호)
    val seed = original ?: draft
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf(seed?.kind ?: Kind.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(seed?.amount?.takeIf { it > 0 }?.toString() ?: "") }
    var fee by rememberSaveable { mutableStateOf(seed?.fee?.takeIf { it > 0 }?.toString() ?: "") }
    var date by rememberSaveable { mutableStateOf(seed?.date ?: defaultDate.toString()) }
    var category by rememberSaveable { mutableStateOf(seed?.category ?: "") }
    var account by rememberSaveable { mutableStateOf(seed?.account ?: lastAccount(data.entries)) }
    var toAccount by rememberSaveable { mutableStateOf(seed?.toAccount ?: "") }
    var note by rememberSaveable { mutableStateOf(seed?.note ?: "") }
    var party by rememberSaveable { mutableStateOf(seed?.counterparty ?: "") }
    var memo by rememberSaveable { mutableStateOf(seed?.memo ?: "") }
    var photos by rememberSaveable { mutableStateOf(seed?.photoUri ?: "") } // 영수증 사진 (줄바꿈으로 여러 장)
    // 구성원 (0.49.9): 이미 적은 내역을 고칠 때, 가족을 만든 사람만 누가 쓴 건지 바꿀 수 있음
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    val canReassign = original != null && own.canReassign
    var author by rememberSaveable { mutableStateOf(original?.createdBy ?: "") }
    var active by remember { mutableStateOf(if (original == null) Field.AMOUNT else Field.NONE) }
    var picker by remember { mutableStateOf("") } // "category" | "account" | "to" | "date"
    var error by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var favOpen by remember { mutableStateOf(false) }
    // 고르는 창에서 바로 추가 · 수정 (입력 중인 내용은 그대로)
    var manageCategories by remember { mutableStateOf(false) }
    var assetNew by remember { mutableStateOf(false) }
    var assetEdit by remember { mutableStateOf<AssetEntity?>(null) }
    var assetTarget by remember { mutableStateOf("account") }
    var knownAssets by remember { mutableStateOf<Set<String>?>(null) }
    var renamed by remember { mutableStateOf<Pair<Long, String>?>(null) } // 고친 자산 번호 → 어느 칸(account/to)
    val recurData by vm.recur.collectAsStateWithLifecycle()
    val fresh = original == null && draft == null
    var months by rememberSaveable { mutableStateOf(1) } // 할부 개월 (1 = 일시불)
    var askMonths by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var typing by remember { mutableStateOf("") } // 지금 글자 입력 중인 칸: "note" | "party"
    var offer by remember { mutableStateOf<EntryEntity?>(null) } // S-3 지난번 기록
    val assetNames = data.assets.associate { it.name to it.display }
    val focus = LocalFocusManager.current
    val accent = when (kind) { Kind.INCOME -> c.inc; Kind.TRANSFER -> c.transfer; else -> c.pri }
    // 다크 모드 강조색은 밝은 편이라 글자는 어둡게
    val onAccent = if (c.dark) Color(0xFF141416) else Color.White
    // 금액이 0보다 커야 저장 버튼이 켜짐. 저장 중엔 다시 못 누름
    val valid = (Calc.eval(amount) ?: 0) > 0
    var saving by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(original?.memo?.isNotBlank() == true || original?.photoUri?.isNotBlank() == true || draft?.memo?.isNotBlank() == true) }
    // 할부: 새 내역 · 알림 내역 · 일시불로 저장했던 카드 내역에서 고를 수 있음. 이미 할부 회차인 내역은 안내만
    val partOf = original?.let { o -> recurData.parts.firstOrNull { it.entryId == o.id && it.entryId > 0 } }
    val partPlan = partOf?.let { p -> recurData.installments.firstOrNull { it.id == p.installmentId } }
    val isCard = data.assets.firstOrNull { it.name == account }?.kind == kr.co.chagok.data.AssetKind.CARD
    val canSplit = partOf == null && kind == Kind.EXPENSE && isCard
    val split = if (canSplit) months else 1

    fun build(): EntryEntity? {
        val a = Calc.eval(amount) ?: 0
        if (a <= 0) { error = if (Calc.hasOp(amount)) "계산 결과를 확인해주세요" else "금액을 입력해주세요"; return null }
        if (kind != Kind.TRANSFER && category.isBlank()) { error = "분류를 골라주세요"; return null }
        if (kind == Kind.TRANSFER && (toAccount.isBlank() || toAccount == account)) { error = "입금 자산을 출금과 다르게 골라주세요"; return null }
        if (kind != Kind.INCOME && Calc.hasOp(fee) && Calc.eval(fee) == null) { error = "계산 결과를 확인해주세요"; return null }
        return EntryEntity(
            id = original?.id ?: 0, kind = kind, amount = a,
            category = if (kind == Kind.TRANSFER) "" else category,
            note = kr.co.chagok.data.oneSpace(note), date = date, account = account.ifBlank { "미지정" },
            toAccount = if (kind == Kind.TRANSFER) toAccount else "",
            counterparty = if (kind == Kind.TRANSFER) "" else kr.co.chagok.data.oneSpace(party),
            fee = if (kind == Kind.INCOME) 0 else Calc.eval(fee) ?: 0,
            memo = memo.trim(), remark = original?.remark ?: "", photoUri = photos,
            time = seed?.time ?: "", tags = original?.tags ?: "", autoDebit = original?.autoDebit ?: false,
            createdAt = original?.createdAt ?: System.currentTimeMillis(),
            uid = seed?.uid ?: "", createdBy = if (canReassign && author.isNotEmpty()) author else original?.createdBy ?: seed?.createdBy ?: "", updatedBy = original?.updatedBy ?: "",
        )
    }

    BackHandler { if (active != Field.NONE) active = Field.NONE else onClose() }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "입력 닫기", onClose)
            Text(if (original != null) "내역 수정" else if (draft != null) "알림 내역 저장" else "내역 추가", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            IconButton(Icons.Star, "즐겨찾기", { focus.clearFocus(); active = Field.NONE; favOpen = true }, tint = c.sub)
            if (original != null) IconButton(Icons.Trash, "내역 삭제", { confirmDelete = true }, tint = c.sub)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf("지출", "수입", "이체"), kind, { k -> if (k != kind) { kind = k; category = ""; fee = "" } }, Modifier.padding(top = 4.dp),
                colors = listOf(c.pri, c.inc, c.transfer))
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().card(c)) {
                Row1("일시", onClick = { focus.clearFocus(); active = Field.NONE; picker = "date" }) {
                    Text(dateLabel(LocalDate.parse(date)), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Divider()
                // 지출: 포인트 · 할인 칸은 처음엔 접혀 있고 금액 줄 오른쪽 "+ 포인트"로 펼침
                val showPoints = kind == Kind.EXPENSE && (fee.isNotEmpty() || active == Field.FEE)
                Row1("금액", height = if (Calc.hasOp(amount)) 70.dp else 54.dp, onClick = { focus.clearFocus(); active = Field.AMOUNT },
                    trailing = if (kind == Kind.EXPENSE && !showPoints) {
                        {
                            Box(Modifier.padding(end = 4.dp).height(32.dp).clip(RoundedCornerShape(12.dp)).background(c.card2)
                                .clickable(role = Role.Button) { focus.clearFocus(); active = Field.FEE }.padding(horizontal = 10.dp)
                                .semantics { contentDescription = "포인트 · 할인 넣기" }, contentAlignment = Alignment.Center) {
                                Text("+ 포인트", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else null) {
                    MoneyText(amount, active == Field.AMOUNT, accent, 20.sp)
                }
                Divider(if (active == Field.AMOUNT) accent else null)
                if (showPoints) {
                    val paid = Calc.eval(amount) ?: 0
                    val used = Calc.eval(fee) ?: 0
                    val sum = paid > 0 && used > 0
                    Row1("포인트", height = (if (Calc.hasOp(fee)) 64.dp else 50.dp) + (if (sum) 14.dp else 0.dp), onClick = { focus.clearFocus(); active = Field.FEE }) {
                        Column {
                            MoneyText(fee, active == Field.FEE, accent, 15.sp)
                            if (sum) Text("총액 ${num(paid + used)}원 (결제액 + 포인트)", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
                        }
                    }
                    Divider(if (active == Field.FEE) accent else null)
                }
                if (kind != Kind.TRANSFER) {
                    Row1("분류", onClick = { focus.clearFocus(); active = Field.NONE; picker = "category" }) {
                        if (category.isEmpty()) Text("분류 고르기", color = c.mut, fontSize = 15.sp)
                        else Row(verticalAlignment = Alignment.CenterVertically) {
                            val root = category.substringBefore(" › ")
                            val icon = data.categories.firstOrNull { it.isRoot && it.name == root && it.income == (kind == Kind.INCOME) }?.icon ?: ""
                            CategoryBadge(root, icon, kind, 26.dp)
                            Text(category, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    Divider()
                }
                Row1(if (kind == Kind.TRANSFER) "출금" else "자산", onClick = { focus.clearFocus(); active = Field.NONE; picker = "account" }) {
                    AssetValue(data.assets.firstOrNull { it.name == account }, account.ifBlank { "미지정" })
                }
                Divider()
                // 카드 지출이면 할부
                if (partOf != null) {
                    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("할부", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(58.dp))
                        Text(if (partPlan != null) "${partPlan.months}개월 중 ${partOf.number}회차 · 전체 ${num(partPlan.total)}원" else "${partOf.number}회차",
                            color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                    Divider()
                }
                if (canSplit) {
                    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        // 다섯 칩이 한 줄에 다 들어가게 이름 칸 · 칩 간격을 줄임 ('직접'이 잘려 보였음, 0.49.10)
                        Text("할부", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(44.dp))
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(1, 3, 6, 12, 0).forEach { m ->
                                val on = if (m == 0) months !in listOf(1, 3, 6, 12) else months == m
                                Box(Modifier.height(32.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                                    .clickable(role = Role.RadioButton) { if (m == 0) askMonths = true else months = m }.padding(horizontal = 8.dp)
                                    .semantics { contentDescription = (if (m == 1) "일시불" else if (m == 0) "할부 개월 직접 입력" else "${m}개월") + if (on) ", 선택됨" else "" },
                                    contentAlignment = Alignment.Center) {
                                    Text(when { m == 1 -> "일시불"; m == 0 -> if (on) "${months}개월" else "직접"; else -> "${m}개월" }, color = if (on) c.onPri else c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                    Divider()
                }
                if (kind == Kind.TRANSFER) {
                    Row1("입금", onClick = { focus.clearFocus(); active = Field.NONE; picker = "to" }, trailing = {
                        IconButton(Icons.Swap, "출금 입금 바꾸기", { val t = account; account = toAccount; toAccount = t }, tint = c.sub, size = 36.dp)
                    }) {
                        if (toAccount.isEmpty()) Text("입금 자산 고르기", color = c.mut, fontSize = 15.sp)
                        else AssetValue(data.assets.firstOrNull { it.name == toAccount }, toAccount)
                    }
                    Divider()
                    Row1("수수료", height = if (Calc.hasOp(fee)) 64.dp else 50.dp, onClick = { focus.clearFocus(); active = Field.FEE }) {
                        MoneyText(fee, active == Field.FEE, accent, 15.sp)
                    }
                    Divider(if (active == Field.FEE) accent else null)
                }
                TextRow("내용", note, { note = it; offer = null }, "선택", onFocus = { f -> if (f) { active = Field.NONE; typing = "note" } else if (typing == "note") typing = "" })
                if (typing == "note") SuggestList(suggestions(data.entries, kind, note) { it.note }, note, data) { sg ->
                    note = sg.value; typing = ""; focus.clearFocus(); if (original == null) offer = sg.last
                }
                if (kind != Kind.TRANSFER) {
                    Divider()
                    TextRow(if (kind == Kind.INCOME) "수입처" else "지출처", party, { party = it; offer = null }, "선택",
                        onFocus = { f -> if (f) { active = Field.NONE; typing = "party" } else if (typing == "party") typing = "" })
                    if (typing == "party") SuggestList(suggestions(data.entries, kind, party) { it.counterparty }, party, data) { sg ->
                        party = sg.value; typing = ""; focus.clearFocus(); if (original == null) offer = sg.last
                    }
                }
            }
            offer?.let { last ->
                LastRecordCard(last, if (last.counterparty == party && party.isNotBlank()) party else note, data, assetNames, accent,
                    onFill = {
                        if (last.kind == kind) {
                            if (kind != Kind.TRANSFER && data.categories.any { it.name == last.category && it.income == (kind == Kind.INCOME) }) category = last.category
                            if (data.assets.any { it.name == last.account }) account = last.account
                            if (kind == Kind.TRANSFER && data.assets.any { it.name == last.toAccount }) toAccount = last.toAccount
                        }
                        if (note.isBlank()) note = last.note
                        if (party.isBlank() && kind != Kind.TRANSFER) party = last.counterparty
                        if (amount.isEmpty()) amount = last.amount.toString()
                        offer = null; error = ""
                    },
                    onDismiss = { offer = null })
            }
            // 할부 미리보기
            val total = Calc.eval(amount) ?: 0
            if (split > 1 && total > 0) {
                val d0 = LocalDate.parse(date)
                Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(c.priSoft).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("매월 ${num(kr.co.chagok.data.Recur.partAmount(total, months, 2))}원 × ${months}회 · ${d0.year}년 ${d0.monthValue}월 ~ " +
                        kr.co.chagok.data.Recur.partDate(d0, months).let { "${it.year}년 ${it.monthValue}월" }, color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text((if (original != null) "저장하면 이 내역 대신 할부로 나눠 들어가요" else "매달 이날 그 달 몫이 자동으로 들어가요") +
                        if (total % months != 0L) " (첫 달 ${num(kr.co.chagok.data.Recur.partAmount(total, months, 1))}원)" else "",
                        color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (canReassign) AuthorChips(own, author) { author = it }
            // 추가 옵션 (메모 · 영수증 사진 · 적은 사람): 처음엔 접고, 이미 적힌 게 있으면 펴 둠 (명세 3.4)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(c.card)
                .clickable(role = Role.Button) { details = !details }.padding(horizontal = 16.dp)
                .semantics { contentDescription = "추가 옵션 (메모 · 영수증 사진), " + if (details) "접기" else "펼치기" }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.rotate(if (details) 270f else 90f)) { Icon(Icons.Chevron, c.sub, 18.dp) }
                Text("추가 옵션 (메모 · 영수증 사진)", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                if (!details && (memo.isNotBlank() || photos.isNotBlank())) Text("입력된 내용 있음", color = c.mut, fontSize = 12.sp)
            }
            if (details) Column {
    Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().card(c, 18.dp)) {
                    TextRow("메모", memo, { memo = it }, "메모 남기기", onFocus = { if (it) active = Field.NONE }, single = false)
                }
                ReceiptSection(kr.co.chagok.data.Receipts.list(photos)) { photos = kr.co.chagok.data.Receipts.join(it) }
                // 가족 가계부: 누가 적고 고쳤는지
                val authors = kr.co.chagok.ui.common.LocalAuthors.current
                val wrote = original?.let { authors[it.createdBy] }
                if (wrote != null) {
                    val fixed = authors[original.updatedBy]?.takeIf { original.updatedBy != original.createdBy }
                    val at = java.time.Instant.ofEpochMilli(original.createdAt).atZone(java.time.ZoneId.of("Asia/Seoul"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("M월 d일 a h:mm", java.util.Locale.KOREAN))
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        kr.co.chagok.ui.common.AuthorDot(wrote, size = 18.dp)
                        Text(kr.co.chagok.ui.family.josa(wrote.name, "이", "가") + " 적음 · " + at + (if (fixed != null) " · " + kr.co.chagok.ui.family.josa(fixed.name, "이", "가") + " 고침" else ""),
                            color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            if (original != null) RecurLinkRow(vm, original)
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            Spacer(Modifier.height(12.dp))
        }
        AnimatedVisibility(active != Field.NONE, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(c.card).padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) { kr.co.chagok.ui.common.NumberPad(
                accent = accent,
                onKey = { k ->
                    error = ""
                    val cur = if (active == Field.FEE) fee else amount
                    val next = Calc.press(cur, k)
                    if (k == "=" && next == cur && Calc.hasOp(cur)) error = "계산할 수 없는 식이에요"
                    if (active == Field.FEE) fee = next else amount = next
                },
                onDone = {
                    val cur = if (active == Field.FEE) fee else amount
                    if (Calc.hasOp(cur)) {
                        val r = Calc.eval(cur)
                        if (r == null) error = "계산할 수 없는 식이에요"
                        else if (active == Field.FEE) fee = r.toString() else amount = r.toString()
                    }
                    if (error.isEmpty()) {
                        active = if (active == Field.AMOUNT && original == null && kind != Kind.TRANSFER && category.isEmpty()) { picker = "category"; Field.NONE } else Field.NONE
                    }
                },
                onClose = { active = Field.NONE },
            ) }
        }
            Row(Modifier.fillMaxWidth().background(c.bg).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(3f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(if (valid) accent else c.card2)
                    .clickable(enabled = valid && !saving, role = Role.Button) {
                        if (saving) return@clickable
                        build()?.let { e ->
                            saving = true // 두 번 눌러도 한 번만 저장
                            if (split > 1) vm.createInstallment(e, split, replace = original) { id -> if (id > 0) onSaved(id) } else vm.save(e) { id -> onSaved(id) }
                            if (original == null && draft == null) vm.rememberEntryDate(e.date)
                            onClose()
                        }
                    }, contentAlignment = Alignment.Center) {
                    Text("저장하기", color = if (valid) onAccent else c.mut, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (original == null && draft == null) {
                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.card)
                        .clickable(enabled = valid && !saving, role = Role.Button) {
                            if (saving) return@clickable
                            build()?.let { e ->
                                saving = true
                                if (split > 1) vm.createInstallment(e, split, null) { saving = false } else vm.save(e) { saving = false }
                                vm.rememberEntryDate(e.date)
                                amount = ""; fee = ""; note = ""; party = ""; memo = ""; photos = ""; error = ""; months = 1; active = Field.AMOUNT
                            }
                        }.semantics { contentDescription = "저장하고 이어서 입력" }, contentAlignment = Alignment.Center) {
                        Text("계속", color = if (valid) c.ink else c.mut, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
    }

    when (picker) {
        "date" -> DayPickerDialog(LocalDate.parse(date), vm.periods.weekStart, onDismiss = { picker = "" }) { d -> date = d.toString(); picker = "" }
        "category" -> ModalBottomSheet(onDismissRequest = { picker = "" }, containerColor = c.card) {
            CategoryPicker(data.categories.filter { it.income == (kind == Kind.INCOME) && !it.archived }, kind, onManage = { picker = ""; manageCategories = true }) { category = it; picker = "" }
        }
        "account", "to" -> ModalBottomSheet(onDismissRequest = { picker = "" }, containerColor = c.card) {
            AssetPicker(data.assets.filter { !it.archived && !it.hidden }, data.groups.sortedBy { it.position }.map { it.name }, if (picker == "to") toAccount else account,
                onAdd = { assetTarget = picker; knownAssets = data.assets.map { it.name }.toSet(); picker = ""; assetNew = true },
                onEdit = { a -> assetTarget = picker; picker = ""; assetEdit = a }, others = true) {
                if (picker == "to") toAccount = it else account = it; picker = ""
            }
        }
    }
    // 새로 추가한 자산은 바로 고름
    LaunchedEffect(data.assets, assetNew) {
        val known = knownAssets
        if (!assetNew && known != null) {
            data.assets.firstOrNull { it.name !in known }?.let { if (assetTarget == "to") toAccount = it.name else account = it.name }
            knownAssets = null
        }
    }
    // 고친 자산 이름을 따라감 (지웠으면 미지정)
    LaunchedEffect(data.assets, renamed) {
        val (id, field) = renamed ?: return@LaunchedEffect
        val name = data.assets.firstOrNull { it.id == id && !it.archived }?.name ?: "미지정"
        if (field == "to") toAccount = name else account = name
        renamed = null
    }
    if (manageCategories) kr.co.chagok.ui.more.CategoryManager(vm) {
        manageCategories = false
        if (category.isNotBlank() && data.categories.none { it.name == category && it.income == (kind == Kind.INCOME) && !it.archived }) category = ""
        picker = "category"
    }
    if (assetNew || assetEdit != null) kr.co.chagok.ui.assets.AssetEditor(vm, assetEdit) {
        // 이름을 바꿨으면 고른 값도 따라감
        val old = assetEdit
        assetNew = false; assetEdit = null
        if (old != null) renamed = when (old.name) { account -> old.id to "account"; toAccount -> old.id to "to"; else -> null }
    }
    if (askMonths) {
        kr.co.chagok.ui.common.AmountSheet("할부 개월", "2 ~ 60개월", 0, onSave = { months = it.toInt(); askMonths = false }, onDismiss = { askMonths = false },
            money = false, suffix = "개월", maxDigits = 2, check = { if (it in 2..60) null else "2 ~ 60개월로 넣어 주세요" })
    }
    if (favOpen) FavoriteSheet(
        favorites = recurData.favorites.filter { it.kind == kind },
        kindName = listOf("지출", "수입", "이체")[kind.coerceIn(0, 2)],
        iconOf = { f -> val root = f.category.substringBefore(" › "); data.categories.firstOrNull { it.isRoot && it.name == root && it.income == (f.kind == Kind.INCOME) }?.icon ?: "" },
        onPick = { f ->
            kind = f.kind; if (f.amount > 0) amount = f.amount.toString(); category = f.category
            if (f.account.isNotBlank() && data.assets.any { it.name == f.account }) account = f.account
            toAccount = f.toAccount; note = f.note; party = f.counterparty; fee = f.fee.takeIf { it > 0 }?.toString() ?: ""; months = 1; error = ""
            active = if (f.amount > 0) Field.NONE else Field.AMOUNT
            favOpen = false
        },
        onAdd = {
            val a = Calc.eval(amount) ?: 0
            if (kind != Kind.TRANSFER && category.isBlank()) {
                android.widget.Toast.makeText(context, "분류를 고르면 넣을 수 있어요", android.widget.Toast.LENGTH_SHORT).show(); return@FavoriteSheet
            }
            val nm = note.ifBlank { party.ifBlank { category.substringAfterLast(" › ").ifBlank { "이체" } } }
            vm.saveFavorite(kr.co.chagok.data.FavoriteEntity(name = nm.trim().take(20), kind = kind, amount = a, category = if (kind == Kind.TRANSFER) "" else category,
                account = account, toAccount = if (kind == Kind.TRANSFER) toAccount else "", note = kr.co.chagok.data.oneSpace(note), counterparty = kr.co.chagok.data.oneSpace(party),
                fee = if (kind == Kind.TRANSFER) Calc.eval(fee) ?: 0 else 0)) { ok ->
                android.widget.Toast.makeText(context, if (ok) "즐겨찾기에 추가했어요" else "이미 같은 즐겨찾기가 있어요", android.widget.Toast.LENGTH_SHORT).show()
            }
        },
        onDelete = { vm.deleteFavorite(it) },
        onDismiss = { favOpen = false },
    )
    if (confirmDelete && original != null) {
        kr.co.chagok.ui.common.ConfirmSheet("이 내역을 삭제할까요?", "삭제한 내역은 되돌릴 수 없어요.", "삭제",
            onConfirm = { vm.delete(original); confirmDelete = false; onClose() }, onDismiss = { confirmDelete = false })
    }
}

/** 즐겨찾기 창: 맨 위 '지금 입력 넣기', 누르면 채움, ✕ 두 번 눌러 지우기 */
@Composable
private fun FavoriteSheet(
    favorites: List<kr.co.chagok.data.FavoriteEntity>, kindName: String, iconOf: (kr.co.chagok.data.FavoriteEntity) -> String,
    onPick: (kr.co.chagok.data.FavoriteEntity) -> Unit, onAdd: () -> Unit, onDelete: (kr.co.chagok.data.FavoriteEntity) -> Unit, onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    var deleting by remember { mutableStateOf(0L) }
    kr.co.chagok.ui.common.BudSheet(onDismiss, "$kindName 즐겨찾기") {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.card2)
            .clickable(role = Role.Button, onClick = onAdd).padding(horizontal = 14.dp).semantics(mergeDescendants = true) { contentDescription = "지금 입력을 즐겨찾기에 넣기" },
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Star, c.pri, 18.dp)
            Text("지금 입력 넣기", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        if (favorites.isEmpty()) Text("즐겨찾기가 없어요", color = c.sub, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        else Column(Modifier.padding(top = 8.dp).heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            favorites.forEach { f ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).clickable { onPick(f) }.padding(start = 4.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "즐겨찾기 ${f.name}" }, verticalAlignment = Alignment.CenterVertically) {
                    val ic = iconOf(f)
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(c.card2), contentAlignment = Alignment.Center) {
                        if (ic.isNotEmpty()) Text(ic, fontSize = 17.sp) else Icon(Icons.Star, c.sub, 16.dp)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        Text(f.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOf(f.category.substringAfterLast(" › "), f.account).filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (f.amount > 0) Text(num(f.amount) + "원", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    if (deleting == f.id) Box(Modifier.padding(start = 6.dp).height(32.dp).clip(RoundedCornerShape(10.dp)).background(c.priSoft)
                        .clickable(role = Role.Button) { onDelete(f); deleting = 0L }.padding(horizontal = 10.dp).semantics { contentDescription = "${f.name} 지우기" },
                        contentAlignment = Alignment.Center) { Text("지우기", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    else IconButton(Icons.Close, "${f.name} 지우기", { deleting = f.id }, tint = c.mut, size = 40.dp)
                }
            }
        }
    }
}

/** 예전에 저장한 내용·지출처 (같은 종류만, 자주 쓴 순 → 최근 순) */
internal data class Suggest(val value: String, val count: Int, val last: EntryEntity)

internal fun suggestions(entries: List<EntryEntity>, kind: Int, query: String, field: (EntryEntity) -> String): List<Suggest> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val map = LinkedHashMap<String, MutableList<EntryEntity>>() // entries 는 최근 순
    for (e in entries) {
        if (e.kind != kind) continue
        val v = field(e).trim()
        if (v.isEmpty() || v == q || !v.contains(q, ignoreCase = true)) continue
        map.getOrPut(v) { ArrayList() } += e
    }
    return map.entries.mapIndexed { i, (v, l) -> Triple(v, l, i) }
        .sortedWith(compareByDescending<Triple<String, MutableList<EntryEntity>, Int>> { it.second.size }.thenBy { it.third })
        .take(3).map { Suggest(it.first, it.second.size, it.second.first()) }
}

/** S-1 칸 아래 펼침 */
@Composable
private fun SuggestList(list: List<Suggest>, query: String, data: kr.co.chagok.ui.LedgerData, onPick: (Suggest) -> Unit) {
    if (list.isEmpty()) return
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(start = 74.dp, end = 12.dp, bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).padding(vertical = 4.dp)) {
        list.forEach { sg ->
            Row(Modifier.fillMaxWidth().clickable { onPick(sg) }.padding(horizontal = 14.dp, vertical = 9.dp).semantics { contentDescription = "추천 ${sg.value}" },
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(highlight(sg.value, query, c.pri), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    val cat = if (sg.last.kind == Kind.TRANSFER) "${sg.last.account} → ${sg.last.toAccount}" else sg.last.category.ifBlank { "미분류" }
                    Text("$cat · ${num(sg.last.amount)}원", color = c.sub, fontSize = 12.sp, maxLines = 1)
                }
                Text("${sg.count}회", color = c.mut, fontSize = 12.sp)
            }
        }
    }
}

private fun highlight(text: String, q: String, color: Color): androidx.compose.ui.text.AnnotatedString {
    val i = text.indexOf(q.trim(), ignoreCase = true)
    return androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        if (i >= 0 && q.isNotBlank()) addStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = FontWeight.ExtraBold), i, i + q.trim().length)
    }
}

/** S-3 고르면 나머지 채우기 */
@Composable
private fun LastRecordCard(last: EntryEntity, title: String, data: kr.co.chagok.ui.LedgerData, names: Map<String, String>, accent: Color, onFill: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(20.dp)).background(c.priSoft).padding(16.dp)) {
        Text("$title · 지난번 기록", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val root = last.category.substringBefore(" › ")
            val icon = data.categories.firstOrNull { it.isRoot && it.name == root && it.income == (last.kind == Kind.INCOME) }?.icon ?: ""
            CategoryBadge(root, icon, last.kind, 36.dp)
            Column(Modifier.padding(start = 10.dp)) {
                Text(if (last.kind == Kind.TRANSFER) "이체" else last.category.ifBlank { "미분류" }, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                val acc = if (last.kind == Kind.TRANSFER) "${names[last.account] ?: last.account} → ${names[last.toAccount] ?: last.toAccount}" else names[last.account] ?: last.account
                val extra = if (last.note.isNotBlank() && last.note != title) " · 내용 \"${last.note}\"" else ""
                Text("$acc$extra · ${num(last.amount)}원", color = c.sub, fontSize = 12.sp, maxLines = 2)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(2.3f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(accent).clickable(role = Role.Button, onClick = onFill),
                contentAlignment = Alignment.Center) { Text("그대로 채우기", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center) { Text("괜찮아요", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun lastAccount(entries: List<EntryEntity>): String = entries.firstOrNull { it.kind == Kind.EXPENSE }?.account ?: "미지정"

private fun dateLabel(d: LocalDate): String =
    d.format(DateTimeFormatter.ofPattern(if (d.year == LocalDate.now().year) "M월 d일 (E)" else "yyyy년 M월 d일 (E)", Locale.KOREAN))

@Composable
private fun Divider(color: Color? = null) {
    val c = LocalAppColors.current
    Box(Modifier.fillMaxWidth().padding(start = 74.dp, end = 16.dp).height(if (color != null) 2.dp else 1.dp).background(color ?: c.line))
}

@Composable
private fun Row1(label: String, height: Dp = 50.dp, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().height(height).clickable(onClick = onClick).padding(start = 16.dp, end = 10.dp).semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 13.sp, modifier = Modifier.width(58.dp))
        Box(Modifier.weight(1f)) { content() }
        if (trailing != null) trailing() else Icon(Icons.Chevron, c.mut, 16.dp)
    }
}

@Composable
private fun TextRow(label: String, value: String, onChange: (String) -> Unit, hint: String, onFocus: (Boolean) -> Unit, single: Boolean = true) {
    val c = LocalAppColors.current
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp).height(if (single) 50.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 13.sp, modifier = Modifier.width(58.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            // 누르면 입력 막대가 맨 앞에 서고 안내 글자는 그 뒤로 비켜남 (겹치지 않게). 글자 크기 · 굵기도 입력 글자와 같게
            if (value.isEmpty()) Text(hint, color = c.mut, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard,
                modifier = Modifier.padding(start = if (focused) 5.dp else 0.dp))
            BasicTextField(
                value, onChange, singleLine = single, maxLines = if (single) 1 else 3,
                textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard),
                cursorBrush = SolidColor(c.pri),
                keyboardOptions = KeyboardOptions(imeAction = if (single) ImeAction.Next else ImeAction.Default),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) }.semantics { contentDescription = label },
            )
        }
    }
}

/** 금액 표시: 식이 있으면 위에 식, 아래에 결과 미리보기 */
@Composable
private fun MoneyText(expr: String, focused: Boolean, accent: Color, size: androidx.compose.ui.unit.TextUnit) {
    val c = LocalAppColors.current
    val calc = Calc.hasOp(expr)
    Column {
        if (calc) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Calc.pretty(expr), color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (focused) Box(Modifier.padding(start = 2.dp).width(2.dp).height(15.dp).background(accent))
        }
        // 입력 막대는 다음 숫자가 들어갈 자리: 숫자 바로 뒤, "원" 앞. 비어 있으면 맨 앞
        Row(verticalAlignment = Alignment.CenterVertically) {
            val v = if (calc) Calc.eval(expr) else expr.toLongOrNull()
            val bar = @Composable { Box(Modifier.padding(horizontal = 1.dp).width(2.dp).height((size.value + 2).dp).background(accent)) }
            if (focused && expr.isEmpty()) bar()
            Text(
                when { expr.isEmpty() -> "0"; v == null -> "= ?"; calc -> "= " + num(v); else -> num(v) },
                color = if (expr.isEmpty()) c.mut else c.ink, fontSize = size, fontWeight = FontWeight.ExtraBold,
            )
            if (focused && !calc && expr.isNotEmpty()) bar()
            Text("원", color = if (expr.isEmpty()) c.mut else c.ink, fontSize = size, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** 입력 칸의 자산: 아이콘(카드 모양 · 은행 표시 · 현금) + 이름 */
@Composable
private fun AssetValue(a: AssetEntity?, fallback: String) {
    val c = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (a != null) { if (a.kind == kr.co.chagok.data.AssetKind.CARD) kr.co.chagok.ui.assets.MiniCard(a) else kr.co.chagok.ui.assets.BankPill(a, 26.dp) }
        Text(a?.name ?: fallback, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = if (a != null) 10.dp else 0.dp))
    }
}

/** 고르는 창 위쪽 작은 버튼 */
@Composable
private fun SheetAction(label: String, strong: Boolean = false, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(if (strong) c.priSoft else c.card2).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(label, color = if (strong) c.priInk else c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPicker(list: List<CategoryEntity>, kind: Int, onManage: (() -> Unit)? = null, onPick: (String) -> Unit) {
    val c = LocalAppColors.current
    var root by remember { mutableStateOf<CategoryEntity?>(null) }
    val roots = list.filter { it.isRoot }.sortedBy { it.position }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(root?.name ?: "분류", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (onManage != null) {
                SheetAction("편집", onClick = onManage)
                Spacer(Modifier.width(6.dp))
                SheetAction("＋ 추가", strong = true, onClick = onManage)
            }
        }
        val r = root
        if (r == null) {
            FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 4) {
                roots.forEach { cat ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable {
                            if (list.any { it.parent == cat.name && !it.isRoot }) root = cat else onPick(cat.name)
                        }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryBadge(cat.name, cat.icon, kind, 44.dp)
                        Text(cat.name, color = c.ink, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp), maxLines = 1)
                    }
                }
                repeat((4 - roots.size % 4) % 4) { Spacer(Modifier.weight(1f)) }
            }
        } else {
            val children = list.filter { !it.isRoot && it.parent == r.name }.sortedBy { it.position }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("${r.name} 전체", true) { onPick(r.name) }
                children.forEach { ch -> Chip(ch.leaf, false) { onPick(ch.name) } }
            }
            TextButton({ root = null }, Modifier.padding(top = 10.dp)) { Text("‹ 분류 다시 고르기", color = c.sub) }
        }
    }
}

@Composable
private fun Chip(label: String, strong: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (strong) c.priSoft else c.card2).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (strong) c.priInk else c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * 자산 고르기 (시안 P-1): 앞에 아이콘(카드는 카드 모양, 은행은 은행 이름, 현금은 "현금"). 잔액은 안 보여 줌.
 * 가족 공통 · 내 것을 위에. others 면 다른 구성원 것도 "엄마 소유" 아래에 (고를 수 있음, 수정 · 삭제는 소유자만).
 * 0.50.6: 입력 화면 · 정기 일정도 others (구성원이 등록한 카드로 쓴 내역도 적을 수 있게)
 */
@Composable
internal fun AssetPicker(
    list: List<AssetEntity>, groupOrder: List<String>, current: String,
    onAdd: (() -> Unit)? = null, onEdit: ((AssetEntity) -> Unit)? = null, others: Boolean = false, onPick: (String) -> Unit,
) {
    val c = LocalAppColors.current
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    var editing by remember { mutableStateOf(false) }
    val mine = list.filter { own.mine(it) || it.name == current }
    val theirs = if (others) list.filter { !own.mine(it) && it.name != current } else emptyList()
    @Composable fun Item(a: AssetEntity, editable: Boolean) {
        val on = a.name == current
        Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.priSoft else Color.Transparent)
            .clickable { if (editing && onEdit != null) { if (editable) onEdit(a) } else onPick(a.name) }.padding(horizontal = 12.dp)
            .semantics { contentDescription = a.display + (own.ownerName(a)?.let { ", ${it} 것" } ?: "") + if (on) ", 선택됨" else "" }, verticalAlignment = Alignment.CenterVertically) {
            if (a.kind == kr.co.chagok.data.AssetKind.CARD) kr.co.chagok.ui.assets.MiniCard(a) else kr.co.chagok.ui.assets.BankPill(a)
            Text(a.name, color = if (on) c.priInk else c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
            if (own.onlyMe(a) && !editing) Text("나만", color = c.mut, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
            if (editing) { if (editable) Box(Modifier.padding(start = 8.dp)) { Icon(Icons.Pen, c.sub, 18.dp) } }
            else if (on) Text("✓", color = c.pri, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 6.dp))
        }
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (editing) "고칠 자산을 누르세요" else "자산", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (onEdit != null) { SheetAction(if (editing) "완료" else "편집") { editing = !editing }; Spacer(Modifier.width(6.dp)) }
            if (onAdd != null && !editing) SheetAction("＋ 추가", strong = true, onClick = onAdd)
        }
        mine.groupBy { it.groupName }.toList().sortedBy { (g, _) -> groupOrder.indexOf(g).let { if (it < 0) 999 else it } }.forEach { (group, items) ->
            Text(group, color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp))
            items.sortedBy { it.position }.forEach { a -> Item(a, own.mine(a)) }
        }
        theirs.groupBy { own.ownerName(it) ?: "" }.forEach { (who, items) ->
            Text("$who 것", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp))
            items.sortedBy { it.position }.forEach { a -> Item(a, false) }
        }
    }
}

/** 구성원 고르기: 나 먼저. 가족을 만든 사람이 이미 적은 내역을 고칠 때만 보임 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AuthorChips(own: kr.co.chagok.data.Ownership, value: String, onPick: (String) -> Unit) {
    val c = LocalAppColors.current
    val people = own.names.entries.sortedBy { it.key != own.me }.map { it.key to (it.value.ifBlank { "이름 없음" } + if (it.key == own.me) " (나)" else "") }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).card(c).padding(16.dp)) {
        Text("구성원", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            people.forEach { (uid, label) ->
                val on = uid == value
                Box(Modifier.height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                    .clickable(role = Role.RadioButton) { onPick(uid) }.semantics { contentDescription = "구성원 $label" + if (on) ", 선택됨" else "" }
                    .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.onPri else c.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * 정기지출 줄 (0.57.0, 시안 ③): 저장된 지출 · 수입 내역. 묶였으면 어느 회차인지와 풀기,
 * 아니면 맞을 만한 회차가 있을 때 '연결하기 ›' → "어느 정기지출의 회차인가요?" (이름 · 금액이 맞는 첫 줄에 추천)
 */
@Composable
private fun RecurLinkRow(vm: LedgerViewModel, original: EntryEntity) {
    val c = LocalAppColors.current
    val d by vm.data.collectAsStateWithLifecycle()
    val r by vm.recur.collectAsStateWithLifecycle()
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val live = d.entries.firstOrNull { it.id == original.id } ?: original
    val link = remember(live, r) { vm.recurLinkOf(live.id, r) }
    val slots = remember(live, r, own) {
        if (link != null || (live.kind != Kind.EXPENSE && live.kind != Kind.INCOME)) emptyList() else vm.slotsFor(live, own.me, own.names.keys, r)
    }
    var open by remember { mutableStateOf(false) }
    if (link == null && slots.isEmpty()) return
    fun md(date: String) = runCatching { LocalDate.parse(date) }.getOrNull()?.let { "${it.monthValue}월 ${it.dayOfMonth}일" } ?: date
    fun toast(t: String) = android.widget.Toast.makeText(context, t, android.widget.Toast.LENGTH_SHORT).show()
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).card(c, 18.dp).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("정기지출", color = c.sub, fontSize = 15.sp)
        if (link != null) {
            Text("${link.first.name} · ${md(link.second)} 회차", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f).padding(start = 12.dp))
            if (!live.uid.startsWith("sch_")) Text("풀기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).background(c.card2)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.unlinkRun(link.first, link.second, live.id) { toast("연결을 풀었어요") } }
                    .semantics { contentDescription = "정기지출 연결 풀기" }.padding(horizontal = 10.dp, vertical = 6.dp))
        } else {
            Spacer(Modifier.weight(1f))
            Text("연결하기 ›", color = c.priInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button) { open = true }
                    .semantics { contentDescription = "정기지출과 연결하기" }.padding(4.dp))
        }
    }
    if (open) kr.co.chagok.ui.common.BudSheet({ open = false }, "어느 정기지출의 회차인가요?") {
        for (x in slots) {
            val skipped = r.runs.any { it.scheduleId == x.schedule.id && it.date == x.date && it.entryId < 0 }
            Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) {
                vm.linkEntry(x.schedule, x.date, live) { toast("'${x.schedule.name}' ${md(x.date)} 회차와 연결했어요") }; open = false
            }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(x.schedule.name, color = c.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(listOfNotNull("${md(x.date)} 회차", kr.co.chagok.ui.common.num(x.schedule.amount) + "원", x.why.ifBlank { null }, if (skipped) "건너뜀" else null).joinToString(" · "),
                        color = c.sub, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
                if (x.best) Text("추천", color = c.priInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.priSoft).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        Text("연결하면 그 회차가 '입력됨'이 되고 홈 지출 예정에서 빠져요.", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
    }
}
