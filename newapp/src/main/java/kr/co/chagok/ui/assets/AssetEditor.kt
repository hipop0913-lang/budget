package kr.co.chagok.ui.assets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.Segmented
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.theme.LocalAppColors
import kr.co.chagok.ui.theme.Pretendard

private val KINDS = listOf(AssetKind.CASH, AssetKind.BANK, AssetKind.CARD)

/** 자산 추가 · 수정 (시안 A-3) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetEditor(vm: LedgerViewModel, original: AssetEntity?, onClose: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(original?.kind ?: AssetKind.BANK) }
    var name by rememberSaveable { mutableStateOf(original?.name ?: "") }
    var bank by rememberSaveable { mutableStateOf(original?.bankName ?: "") }
    var color by rememberSaveable { mutableIntStateOf(original?.color ?: 0) }
    var border by rememberSaveable { mutableIntStateOf(original?.border ?: 0) }
    var last4 by rememberSaveable { mutableStateOf(original?.last4 ?: "") }
    var payDay by rememberSaveable { mutableStateOf(original?.payDay?.takeIf { it > 0 }?.toString() ?: "") }
    var payAccount by rememberSaveable { mutableStateOf(original?.payAccount ?: "") }
    var opening by rememberSaveable { mutableStateOf(original?.openingBalance?.takeIf { it != 0L }?.toString() ?: "") }
    var hidden by rememberSaveable { mutableStateOf(original?.hidden ?: false) }
    var flipped by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var pickPay by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Int?>(null) } // 쓴 내역 수
    var moving by remember { mutableStateOf(false) }

    val preview = (original ?: AssetEntity(name = "", groupName = "")).copy(
        kind = kind, name = name.trim(), bankName = bank.trim(), color = color, border = border, last4 = last4,
        payDay = payDay.toIntOrNull()?.coerceIn(0, 31) ?: 0, payAccount = if (kind == AssetKind.CARD) payAccount else "",
        openingBalance = opening.toLongOrNull() ?: 0, hidden = hidden,
    )

    fun save() {
        error = ""
        if (opening.isNotEmpty() && opening != "-" && opening.toLongOrNull() == null) { error = "시작 잔액을 확인해주세요"; return }
        vm.saveAsset(original, preview) { e -> if (e == null) onClose() else error = e }
    }

    BackHandler { if (flipped) flipped = false else onClose() }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "닫기", onClose)
            Text(if (original == null) "자산 추가" else "자산 수정", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (original != null) IconButton(Icons.Trash, "자산 삭제", { scope.launch { deleting = vm.assetUsage(original.name) } }, tint = c.sub)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf("현금", "은행", "카드"), KINDS.indexOf(kind).coerceAtLeast(0), { kind = KINDS[it]; flipped = false }, Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            when (kind) {
                AssetKind.CARD -> {
                    FlipCard(preview, flipped, { flipped = !flipped }, Modifier.fillMaxWidth().padding(horizontal = 18.dp)) { CardSecretPanel(preview) { l4 -> last4 = l4; if (original != null) vm.saveAsset(original, original.copy(last4 = l4)) {} } }
                    Text(if (flipped) "카드를 누르면 앞면으로 돌아가요" else "카드를 누르면 뒷면(카드번호·CVC)이 보여요", color = c.mut, fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                else -> Row(Modifier.fillMaxWidth().card(c).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    BankPill(preview, 34.dp)
                    Text(preview.display.ifBlank { "이름을 입력하세요" }, color = if (name.isBlank()) c.mut else c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
                }
            }
            if (kind != AssetKind.CASH) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().card(c).padding(16.dp)) {
                    Text(if (kind == AssetKind.CARD) "카드 색" else "은행 표시 색", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
                    Swatches(color) { color = it }
                    if (kind == AssetKind.CARD) {
                        Text("테두리", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BORDER_NAMES.forEachIndexed { i, label ->
                                val on = i == border
                                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                                    .clickable(role = Role.RadioButton) { border = i }.semantics { contentDescription = "테두리 $label" + if (on) ", 선택됨" else "" },
                                    contentAlignment = Alignment.Center) {
                                    Text(label, color = if (on) c.onPri else c.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().card(c)) {
                Field("이름", name, { name = it.take(30) }, if (kind == AssetKind.CARD) "예: 생활 신용카드" else if (kind == AssetKind.BANK) "예: 생활비통장" else "예: 지갑")
                if (kind != AssetKind.CASH) {
                    Line()
                    Field(if (kind == AssetKind.CARD) "카드사" else "은행", bank, { bank = it.replace("(", "").replace(")", "").take(10) }, if (kind == AssetKind.CARD) "예: 국민" else "예: 농협")
                }
                if (kind == AssetKind.CARD) {
                    Line()
                    Field("뒤 4자리", last4, { v -> last4 = v.filter { it.isDigit() }.take(4) }, "선택", KeyboardType.Number)
                    Line()
                    Field("결제일", payDay, { v -> payDay = v.filter { it.isDigit() }.take(2).let { if ((it.toIntOrNull() ?: 0) > 31) "31" else it } }, "매월 며칠", KeyboardType.Number, suffix = if (payDay.isNotEmpty()) "일" else "")
                    Line()
                    Row(Modifier.fillMaxWidth().height(50.dp).clickable { pickPay = true }.padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("출금 계좌", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(74.dp))
                        Text(payAccount.ifBlank { "선택" }.let { n -> data.assets.firstOrNull { it.name == n }?.display ?: n }, color = if (payAccount.isBlank()) c.mut else c.ink,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(Icons.Chevron, c.mut, 16.dp)
                    }
                }
                Line()
                Field(if (kind == AssetKind.CARD) "시작 금액" else "시작 잔액", opening, { v ->
                    val neg = v.startsWith("-"); val d = v.filter { it.isDigit() }.trimStart('0').take(12)
                    opening = (if (neg) "-" else "") + d
                }, "0", KeyboardType.Number, suffix = if (opening.isNotEmpty()) "원" else "")
            }
            Text(
                if (kind == AssetKind.CARD) "카드 사용은 지출로 쌓여 마이너스로 보여요. 시작 금액은 미리 써둔 금액이 있으면 -로 넣어요." else "가계부를 시작할 때 들어 있던 돈이에요. 마이너스 통장은 -로 넣어요.",
                color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
            if (original != null) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).card(c).clickable { hidden = !hidden }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("숨기기", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("입력할 때 목록에서 빼요. 내역과 잔액은 그대로예요", color = c.sub, fontSize = 12.sp)
                    }
                    Box(Modifier.width(46.dp).height(28.dp).clip(RoundedCornerShape(14.dp)).background(if (hidden) c.pri else c.line), contentAlignment = if (hidden) Alignment.CenterEnd else Alignment.CenterStart) {
                        Box(Modifier.padding(3.dp).width(22.dp).height(22.dp).clip(RoundedCornerShape(11.dp)).background(Color.White))
                    }
                }
            }
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            Box(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp).height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.pri)
                .clickable(role = Role.Button) { save() }, contentAlignment = Alignment.Center) {
                Text("저장하기", color = c.onPri, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }

    if (pickPay) ModalBottomSheet(onDismissRequest = { pickPay = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text("카드 대금 출금 계좌", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            (listOf<AssetEntity?>(null) + data.assets.filter { it.kind != AssetKind.CARD && !it.archived && it.name != original?.name }).forEach { a ->
                val on = (a?.name ?: "") == payAccount
                Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.priSoft else Color.Transparent)
                    .clickable { payAccount = a?.name ?: ""; pickPay = false }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (a != null) BankPill(a, 26.dp)
                    Text(a?.display ?: "없음", color = if (on) c.priInk else c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = if (a != null) 10.dp else 0.dp))
                }
            }
        }
    }

    val count = deleting
    if (count != null && original != null) {
        if (count == 0) AlertDialog(onDismissRequest = { deleting = null }, title = { Text("${original.display} 삭제") }, text = { Text("이 자산을 쓴 내역이 없어요. 삭제할까요?") },
            confirmButton = { TextButton({ vm.deleteAsset(original, null); deleting = null; onClose() }) { Text("삭제", color = c.pri) } },
            dismissButton = { TextButton({ deleting = null }) { Text("취소") } })
        else AlertDialog(onDismissRequest = { deleting = null }, title = { Text("${original.display} 삭제") },
            text = { Text("이 자산을 쓴 내역이 ${num(count.toLong())}건 있어요.\n\n내역을 지키려면 숨기기를 권해요. 지우려면 내역을 다른 자산으로 옮긴 뒤 삭제해요.") },
            confirmButton = { TextButton({ deleting = null; vm.saveAsset(original, original.copy(hidden = true)) { onClose() } }) { Text("숨기기", color = c.pri) } },
            dismissButton = {
                Row {
                    TextButton({ deleting = null; moving = true }) { Text("옮기고 삭제") }
                    TextButton({ deleting = null }) { Text("취소") }
                }
            })
    }
    if (moving && original != null) ModalBottomSheet(onDismissRequest = { moving = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text("내역을 옮길 자산", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            data.assets.filter { it.id != original.id && !it.archived }.forEach { a ->
                Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).clickable { moving = false; vm.deleteAsset(original, a.name); onClose() }
                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (a.kind == AssetKind.CARD) MiniCard(a) else BankPill(a, 26.dp)
                    Text(a.display, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun Line() {
    val c = LocalAppColors.current
    Box(Modifier.fillMaxWidth().padding(start = 90.dp, end = 16.dp).height(1.dp).background(c.line))
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, hint: String, keyboard: KeyboardType = KeyboardType.Text, suffix: String = "") {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 13.sp, modifier = Modifier.width(74.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = c.mut, fontSize = 15.sp)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard),
                cursorBrush = SolidColor(c.pri), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        if (suffix.isNotEmpty()) Text(suffix, color = c.sub, fontSize = 15.sp)
    }
}
