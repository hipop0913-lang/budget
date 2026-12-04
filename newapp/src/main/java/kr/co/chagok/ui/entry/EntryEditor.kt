package kr.co.chagok.ui.entry

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
    var active by remember { mutableStateOf(if (original == null) Field.AMOUNT else Field.NONE) }
    var picker by remember { mutableStateOf("") } // "category" | "account" | "to" | "date"
    var error by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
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
    val balances = vm.balances(data).associate { it.asset.id to it.balance }
    val focus = LocalFocusManager.current
    val accent = when (kind) { Kind.INCOME -> c.inc; Kind.TRANSFER -> c.transfer; else -> c.pri }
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
        return EntryEntity(
            id = original?.id ?: 0, kind = kind, amount = a,
            category = if (kind == Kind.TRANSFER) "" else category,
            note = note.trim(), date = date, account = account.ifBlank { "미지정" },
            toAccount = if (kind == Kind.TRANSFER) toAccount else "",
            counterparty = if (kind == Kind.TRANSFER) "" else party.trim(),
            fee = if (kind == Kind.TRANSFER) Calc.eval(fee) ?: 0 else 0,
            memo = memo.trim(), remark = original?.remark ?: "", photoUri = photos,
            time = seed?.time ?: "", tags = original?.tags ?: "", autoDebit = original?.autoDebit ?: false,
            createdAt = original?.createdAt ?: System.currentTimeMillis(),
            uid = seed?.uid ?: "", createdBy = original?.createdBy ?: "", updatedBy = original?.updatedBy ?: "",
        )
    }

    BackHandler { if (active != Field.NONE) active = Field.NONE else onClose() }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "입력 닫기", onClose)
            Text(if (original != null) "내역 수정" else if (draft != null) "알림 내역 저장" else "내역 추가", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (original != null) IconButton(Icons.Trash, "내역 삭제", { confirmDelete = true }, tint = c.sub)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf("지출", "수입", "이체"), kind, { k -> if (k != kind) { kind = k; category = "" } }, Modifier.padding(top = 4.dp),
                colors = listOf(c.pri, c.inc, c.transfer))
            // 즐겨찾기: 누르면 한 번에 채움
            if (fresh && recurData.favorites.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Star, c.sub, 16.dp)
                    recurData.favorites.forEach { f ->
                        val root = f.category.substringBefore(" › ")
                        val ic = data.categories.firstOrNull { it.isRoot && it.name == root && it.income == (f.kind == Kind.INCOME) }?.icon ?: ""
                        Row(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.card).clickable {
                            kind = f.kind; if (f.amount > 0) amount = f.amount.toString(); category = f.category
                            if (f.account.isNotBlank() && data.assets.any { it.name == f.account }) account = f.account
                            toAccount = f.toAccount; note = f.note; party = f.counterparty; fee = f.fee.takeIf { it > 0 }?.toString() ?: ""; months = 1; error = ""
                            active = if (f.amount > 0) Field.NONE else Field.AMOUNT
                        }.padding(horizontal = 12.dp).semantics { contentDescription = "즐겨찾기 ${f.name}" }, verticalAlignment = Alignment.CenterVertically) {
                            if (ic.isNotEmpty()) Text(ic, fontSize = 14.sp, modifier = Modifier.padding(end = 4.dp))
                            Text(f.name, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            if (f.amount > 0) Text(" " + num(f.amount), color = c.mut, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().card(c)) {
                Row1("일시", onClick = { focus.clearFocus(); active = Field.NONE; picker = "date" }) {
                    Text(dateLabel(LocalDate.parse(date)), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Divider()
                Row1("금액", height = if (Calc.hasOp(amount)) 72.dp else 60.dp, onClick = { focus.clearFocus(); active = Field.AMOUNT }) {
                    MoneyText(amount, active == Field.AMOUNT, accent, 22.sp)
                }
                Divider(if (active == Field.AMOUNT) accent else null)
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
                        Text("할부", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(58.dp))
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 3, 6, 12, 0).forEach { m ->
                                val on = if (m == 0) months !in listOf(1, 3, 6, 12) else months == m
                                Box(Modifier.height(32.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                                    .clickable(role = Role.RadioButton) { if (m == 0) askMonths = true else months = m }.padding(horizontal = 10.dp)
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
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(3f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(accent)
                    .clickable(role = Role.Button) {
                        build()?.let { e ->
                            if (split > 1) vm.createInstallment(e, split, replace = original) { id -> if (id > 0) onSaved(id) } else vm.save(e) { id -> onSaved(id) }
                            onClose()
                        }
                    }, contentAlignment = Alignment.Center) {
                    Text("저장하기", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (original == null && draft == null) {
                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.card)
                        .clickable(role = Role.Button) {
                            build()?.let { e ->
                                if (split > 1) vm.createInstallment(e, split) else vm.save(e)
                                amount = ""; fee = ""; note = ""; party = ""; memo = ""; photos = ""; error = ""; months = 1; active = Field.AMOUNT
                            }
                        }.semantics { contentDescription = "저장하고 이어서 입력" }, contentAlignment = Alignment.Center) {
                        Text("계속", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    // 지금 내용을 즐겨찾기로
                    Box(Modifier.width(52.dp).height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.card)
                        .clickable(role = Role.Button) {
                            val a = Calc.eval(amount) ?: 0
                            if (kind != Kind.TRANSFER && category.isBlank()) { error = "분류를 고른 뒤 즐겨찾기에 넣을 수 있어요"; return@clickable }
                            val nm = note.ifBlank { party.ifBlank { category.substringAfterLast(" › ").ifBlank { "이체" } } }
                            vm.saveFavorite(kr.co.chagok.data.FavoriteEntity(name = nm.take(20), kind = kind, amount = a, category = if (kind == Kind.TRANSFER) "" else category,
                                account = account, toAccount = if (kind == Kind.TRANSFER) toAccount else "", note = note.trim(), counterparty = party.trim(), fee = if (kind == Kind.TRANSFER) Calc.eval(fee) ?: 0 else 0)) { ok ->
                                android.widget.Toast.makeText(context, if (ok) "즐겨찾기에 \"$nm\"을 넣었어요" else "이미 같은 즐겨찾기가 있어요", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }.semantics { contentDescription = "지금 내용을 즐겨찾기에 추가" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Star, c.ink, 22.dp)
                    }
                }
            }
        }
        AnimatedVisibility(active != Field.NONE, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            NumberPad(
                title = if (active == Field.FEE) "수수료" else "금액", accent = accent,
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
            )
        }
    }

    when (picker) {
        "date" -> DayPickerDialog(LocalDate.parse(date), vm.periods.weekStart, onDismiss = { picker = "" }) { d -> date = d.toString(); picker = "" }
        "category" -> ModalBottomSheet(onDismissRequest = { picker = "" }, containerColor = c.card) {
            CategoryPicker(data.categories.filter { it.income == (kind == Kind.INCOME) && !it.archived }, kind, onManage = { picker = ""; manageCategories = true }) { category = it; picker = "" }
        }
        "account", "to" -> ModalBottomSheet(onDismissRequest = { picker = "" }, containerColor = c.card) {
            AssetPicker(data.assets.filter { !it.archived && !it.hidden }, balances, data.groups.sortedBy { it.position }.map { it.name }, if (picker == "to") toAccount else account,
                onAdd = { assetTarget = picker; knownAssets = data.assets.map { it.name }.toSet(); picker = ""; assetNew = true },
                onEdit = { a -> assetTarget = picker; picker = ""; assetEdit = a }) {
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
        var v by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { askMonths = false }, title = { Text("할부 개월") }, text = {
            androidx.compose.material3.OutlinedTextField(v, { x -> v = x.filter { it.isDigit() }.take(3) }, singleLine = true, label = { Text("2 ~ 60개월") },
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
        }, confirmButton = { TextButton({ v.toIntOrNull()?.takeIf { it in 2..60 }?.let { months = it }; askMonths = false }) { Text("확인", color = c.pri) } },
            dismissButton = { TextButton({ askMonths = false }) { Text("취소") } })
    }
    if (confirmDelete && original != null) {
        AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("이 내역을 삭제할까요?") }, text = { Text("삭제한 내역은 되돌릴 수 없어요.") },
            confirmButton = { TextButton({ vm.delete(original); confirmDelete = false; onClose() }) { Text("삭제", color = c.pri) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("취소") } })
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
        Text("금액은 비어 있을 때만 채워요", color = c.mut, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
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
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp).height(if (single) 50.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 13.sp, modifier = Modifier.width(58.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = c.mut, fontSize = 15.sp)
            BasicTextField(
                value, onChange, singleLine = single, maxLines = if (single) 1 else 3,
                textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard),
                cursorBrush = SolidColor(c.pri),
                keyboardOptions = KeyboardOptions(imeAction = if (single) ImeAction.Next else ImeAction.Default),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) }.semantics { contentDescription = label },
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            val v = if (calc) Calc.eval(expr) else expr.toLongOrNull()
            Text(
                when { expr.isEmpty() -> "0원"; v == null -> "= ?"; calc -> "= " + num(v) + "원"; else -> num(v) + "원" },
                color = if (expr.isEmpty()) c.mut else c.ink, fontSize = size, fontWeight = FontWeight.ExtraBold,
            )
            if (focused && !calc) Box(Modifier.padding(start = 3.dp).width(2.dp).height((size.value + 2).dp).background(accent))
        }
    }
}

/** 앱 숫자 키패드 + 계산기: 누르는 순간 키보드 진동(휴대폰 설정 따름) */
@Composable
private fun NumberPad(title: String, accent: Color, onKey: (String) -> Unit, onDone: () -> Unit, onClose: () -> Unit) {
    val c = LocalAppColors.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val rows = listOf(
        listOf("/", "*", "-", "+"),
        listOf("1", "2", "3", "⌫"), listOf("4", "5", "6", "C"), listOf("7", "8", "9", "="), listOf("00", "0", "완료"),
    )
    val labels = mapOf("/" to "÷", "*" to "×", "-" to "−", "+" to "+")
    val names = mapOf("/" to "나누기", "*" to "곱하기", "-" to "빼기", "+" to "더하기", "=" to "계산", "C" to "모두 지우기", "⌫" to "지우기", "완료" to "완료")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(c.card).padding(start = 9.dp, end = 9.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 9.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("계산도 돼요", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp).weight(1f))
            IconButton(Icons.Close, "키패드 닫기", onClose, tint = c.sub)
        }
        rows.forEachIndexed { ri, row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { k ->
                    val bs = k == "⌫"
                    val done = k == "완료"
                    val op = ri == 0
                    val side = k == "C" || k == "=" || bs
                    Box(
                        Modifier.weight(if (done) 2f else 1f).height(if (op) 44.dp else 52.dp).padding(3.dp).clip(RoundedCornerShape(14.dp))
                            .background(when { done -> accent; op -> c.priSoft; side -> c.card2; else -> Color.Transparent })
                            .pointerInput(k) {
                                detectTapGestures(onPress = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    if (bs) {
                                        // 꾹 누르면 0.4초 뒤부터 연속으로 지움
                                        var repeated = false
                                        val job = scope.launch {
                                            delay(400)
                                            while (true) {
                                                repeated = true
                                                onKey("⌫")
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                delay(55)
                                            }
                                        }
                                        val released = tryAwaitRelease()
                                        job.cancel()
                                        if (released && !repeated) onKey(k)
                                    } else if (tryAwaitRelease()) {
                                        if (done) onDone() else onKey(k)
                                    }
                                })
                            }.semantics { contentDescription = names[k] ?: "숫자 $k" },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            bs -> Icon(Icons.Backspace, c.ink, 22.dp)
                            else -> Text(labels[k] ?: k, color = when { done -> Color.White; op -> c.priInk; else -> c.ink },
                                fontSize = when { done -> 16.sp; op -> 22.sp; k == "C" || k == "=" -> 20.sp; else -> 22.sp },
                                fontWeight = if (done || op) FontWeight.ExtraBold else FontWeight.SemiBold)
                        }
                    }
                }
            }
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

/** 자산 고르기 (시안 P-1): 앞에 아이콘(카드는 카드 모양, 은행은 은행 이름, 현금은 "현금"), 오른쪽에 지금 잔액 */
@Composable
internal fun AssetPicker(
    list: List<AssetEntity>, balances: Map<Long, Long>, groupOrder: List<String>, current: String,
    onAdd: (() -> Unit)? = null, onEdit: ((AssetEntity) -> Unit)? = null, onPick: (String) -> Unit,
) {
    val c = LocalAppColors.current
    var editing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (editing) "고칠 자산을 누르세요" else "자산", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (onEdit != null) { SheetAction(if (editing) "완료" else "편집") { editing = !editing }; Spacer(Modifier.width(6.dp)) }
            if (onAdd != null && !editing) SheetAction("＋ 추가", strong = true, onClick = onAdd)
        }
        list.groupBy { it.groupName }.toList().sortedBy { (g, _) -> groupOrder.indexOf(g).let { if (it < 0) 999 else it } }.forEach { (group, items) ->
            Text(group, color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp))
            items.sortedBy { it.position }.forEach { a ->
                val on = a.name == current
                val bal = balances[a.id] ?: 0L
                Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.priSoft else Color.Transparent)
                    .clickable { if (editing && onEdit != null) onEdit(a) else onPick(a.name) }.padding(horizontal = 12.dp)
                    .semantics { contentDescription = "${a.display} ${num(bal)}원" + if (on) ", 선택됨" else "" }, verticalAlignment = Alignment.CenterVertically) {
                    if (a.kind == kr.co.chagok.data.AssetKind.CARD) kr.co.chagok.ui.assets.MiniCard(a) else kr.co.chagok.ui.assets.BankPill(a)
                    Text(a.name, color = if (on) c.priInk else c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Text(num(bal), color = if (bal < 0) c.pri else c.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (editing) Box(Modifier.padding(start = 8.dp)) { Icon(Icons.Pen, c.sub, 18.dp) }
                    else if (on) Text("✓", color = c.pri, fontSize = 16.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
