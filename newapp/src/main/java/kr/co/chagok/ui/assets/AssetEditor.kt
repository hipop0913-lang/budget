package kr.co.chagok.ui.assets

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
import androidx.compose.foundation.layout.heightIn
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
    // 현재 잔액으로 입력: 기존 내역과 상관없이 지금 잔액을 넣으면 시작 잔액을 거꾸로 맞춘다
    val flow = original?.let { o -> (vm.balances(data).firstOrNull { it.asset.id == o.id }?.balance ?: o.openingBalance) - o.openingBalance } ?: 0L
    var balance by rememberSaveable { mutableStateOf(((original?.openingBalance ?: 0L) + flow).takeIf { it != 0L }?.toString() ?: "") }
    var hidden by rememberSaveable { mutableStateOf(original?.hidden ?: false) }
    var flipped by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var pickPay by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var bankSheet by remember { mutableStateOf(false) }

    val preview = (original ?: AssetEntity(name = "", groupName = "")).copy(
        kind = kind, name = name.trim(), bankName = if (kind == AssetKind.CASH) "" else bank.trim(), color = color, border = border, last4 = last4,
        payDay = payDay.toIntOrNull()?.coerceIn(0, 31) ?: 0, payAccount = if (kind == AssetKind.CARD) payAccount else "",
        openingBalance = (balance.toLongOrNull() ?: 0L) - flow, hidden = hidden,
    )

    fun save() {
        error = ""
        if (balance.isNotEmpty() && balance != "-" && balance.toLongOrNull() == null) { error = "현재 잔액을 확인해주세요"; return }
        vm.saveAsset(original, preview) { e -> if (e == null) onClose() else error = e }
    }

    BackHandler { if (flipped) flipped = false else onClose() }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "닫기", onClose)
            Text(if (original == null) "자산 추가" else "자산 수정", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (original == null) {
                // ③ 추가: 종류를 큰 타일로 먼저 고르기
                Text("어떤 자산을 추가할까요?", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 10.dp))
                KindTiles(kind) { kind = it; flipped = false }
            } else {
                Segmented(listOf("현금", "은행", "카드"), KINDS.indexOf(kind).coerceAtLeast(0), { kind = KINDS[it]; flipped = false }, Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            if (kind == AssetKind.CARD) {
                FlipCard(preview, flipped, { flipped = !flipped }, Modifier.fillMaxWidth().padding(horizontal = 18.dp)) { CardSecretPanel(preview) { l4 -> last4 = l4; if (original != null) vm.saveAsset(original, original.copy(last4 = l4)) {} } }
                Text(if (flipped) "카드를 누르면 앞면으로 돌아가요" else "카드를 누르면 뒷면(카드번호·유효기간·CVC)이 보여요", color = c.mut, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            // 이름 줄: [은행·카드사 (누르면 고르기)] [이름 바로 입력]
            Row(Modifier.fillMaxWidth().card(c).padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable(enabled = kind != AssetKind.CASH, role = Role.Button) { bankSheet = true }
                    .semantics { contentDescription = if (kind == AssetKind.CASH) "현금" else (if (kind == AssetKind.CARD) "카드사 " else "은행 ") + bank.ifBlank { "고르기" } + ", 눌러서 바꾸기" }) {
                    if (kind != AssetKind.CASH && bank.isBlank()) {
                        Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).border(1.5.dp, c.pri, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(if (kind == AssetKind.CARD) "카드사 ▾" else "은행 ▾", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else BankPill(preview, 36.dp)
                }
                Box(Modifier.weight(1f).padding(start = 12.dp)) {
                    if (name.isEmpty()) Text(if (kind == AssetKind.CARD) "카드 이름 (예: 생활 신용카드)" else if (kind == AssetKind.BANK) "통장 이름 (예: 월급통장)" else "이름 (예: 지갑)", color = c.mut, fontSize = 16.sp)
                    BasicTextField(name, { name = it.take(30) }, singleLine = true,
                        textStyle = TextStyle(color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Pretendard), cursorBrush = SolidColor(c.pri),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "이름" })
                }
            }
            if (kind != AssetKind.CASH) Text(if (kind == AssetKind.CARD) "카드사 표시를 누르면 카드사 · 카드 색 · 테두리를 바꿔요" else "은행 표시를 누르면 은행 · 표시 색을 바꿔요",
                color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().card(c)) {
                if (kind == AssetKind.CARD) {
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
                    Line()
                }
                Field("현재 잔액", balance, { v ->
                    val neg = v.startsWith("-"); val d = v.filter { it.isDigit() }.trimStart('0').take(12)
                    balance = (if (neg) "-" else "") + d
                }, "0", KeyboardType.Number, suffix = if (balance.isNotEmpty()) "원" else "", money = true)
            }
            Text(
                if (kind == AssetKind.CARD) "지금 이 카드에 쌓인 금액을 넣어요. 쓴 돈은 -로 (예: -412,300). 앞으로의 내역은 여기서부터 더하고 빼요."
                else "지금 들어 있는 돈을 넣으면 예전 내역과 상관없이 그 금액으로 맞춰요. 앞으로의 내역은 여기서부터 더하고 빼요. 마이너스 통장은 -로.",
                color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
            if (original != null) {
                val used = vm.monthUsage(data, original.name)
                UsageRow(if (kind == AssetKind.CARD || used > 0) "이번 달 사용 ${num(used)}원" else "내역", vm.entriesOf(data, original.name).size) { history = true }
            }
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            if (original != null) {
                // ④ 숨기기 · 삭제를 아래 버튼으로
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(role = Role.Button) {
                        vm.saveAsset(original, preview.copy(hidden = !hidden)) { e -> if (e == null) onClose() else error = e }
                    }.semantics { contentDescription = if (hidden) "숨김 해제" else "숨기기" }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Eye, c.sub, 18.dp)
                        Text(if (hidden) "숨김 해제" else "숨기기", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp))
                    }
                    Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(role = Role.Button) { deleting = true }
                        .semantics { contentDescription = "자산 삭제" }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Trash, c.pri, 18.dp)
                        Text("삭제", color = c.pri, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = if (original != null) 8.dp else 16.dp, bottom = 24.dp).height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.pri)
                .clickable(role = Role.Button) { save() }, contentAlignment = Alignment.Center) {
                Text("저장하기", color = c.onPri, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }

    // 은행 · 카드 모두 같은 방식: 표시를 누르면 이 창에서 은행/카드사 + 색 (+ 카드는 테두리)
    if (bankSheet) ModalBottomSheet(onDismissRequest = { bankSheet = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().heightIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (kind == AssetKind.CARD) CardFront(preview.copy(bankName = bank.trim()), Modifier.width(60.dp), compact = true) else BankPill(preview.copy(bankName = bank.trim()), 34.dp)
                Text(if (kind == AssetKind.CARD) "카드사 · 꾸미기" else "은행 · 색 고르기", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 12.dp))
            }
            Spacer(Modifier.height(14.dp))
            PresetChips(if (kind == AssetKind.CARD) CARD_PRESETS else BANK_PRESETS, bank) { bank = it }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("직접 입력", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(70.dp))
                Box(Modifier.weight(1f)) {
                    if (bank.isEmpty()) Text("목록에 없으면 여기에", color = c.mut, fontSize = 15.sp)
                    BasicTextField(bank, { bank = it.replace("(", "").replace(")", "").take(10) }, singleLine = true,
                        textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard), cursorBrush = SolidColor(c.pri),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "은행 이름 직접 입력" })
                }
            }
            if (kind == AssetKind.BANK) {
                Text("표시 색", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
                Swatches(color) { color = it }
            } else if (kind == AssetKind.CARD) {
                Spacer(Modifier.height(16.dp))
                CardDesign(color, border, { color = it }, { border = it })
            }
            Box(Modifier.fillMaxWidth().padding(top = 18.dp).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.pri).clickable(role = Role.Button) { bankSheet = false },
                contentAlignment = Alignment.Center) { Text("완료", color = c.onPri, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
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

    if (deleting && original != null) AssetDeleteFlow(vm, original, onCancel = { deleting = false }, onDone = { deleting = false; onClose() })
    if (history && original != null) AssetHistorySheet(vm, original) { history = false }
}

private val BANK_PRESETS = listOf("농협", "국민", "신한", "우리", "하나", "기업", "카카오뱅크", "토스뱅크", "케이뱅크", "SC제일", "우체국", "새마을", "수협", "부산", "대구")
private val CARD_PRESETS = listOf("국민", "신한", "삼성", "현대", "롯데", "우리", "하나", "BC", "농협", "카카오뱅크", "토스")

@Composable
private fun KindTiles(kind: String, onPick: (String) -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Triple(AssetKind.CASH, "현금", "지갑·용돈"), Triple(AssetKind.BANK, "은행", "통장·계좌"), Triple(AssetKind.CARD, "카드", "신용·체크")).forEach { (k, name, sub) ->
            val on = k == kind
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) c.priSoft else c.card)
                    .border(2.dp, if (on) c.pri else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable(role = Role.RadioButton) { onPick(k) }.padding(vertical = 16.dp)
                    .semantics { contentDescription = "$name, $sub" + if (on) ", 선택됨" else "" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (k == AssetKind.BANK) Icons.Book else Icons.Wallet, if (on) c.priInk else c.sub, 26.dp)
                Text(name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                Text(sub, color = c.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** 은행·카드사 빠른 선택. 목록에 없으면 아래 칸에 직접 입력 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PresetChips(items: List<String>, current: String, onPick: (String) -> Unit) {
    val c = LocalAppColors.current
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val list = if (current.isNotBlank() && current !in items) listOf(current) + items else items
        list.forEach { name ->
            val on = name == current
            Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) c.pri else c.card2)
                .clickable(role = Role.RadioButton) { onPick(if (on) "" else name) }.padding(horizontal = 14.dp)
                .semantics { contentDescription = name + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                Text(name, color = if (on) c.onPri else c.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
            }
        }
    }
}

/** 카드 꾸미기: 색 · 테두리 굵기 · 테두리 색 */
@Composable
private fun CardDesign(color: Int, border: Int, onColor: (Int) -> Unit, onBorder: (Int) -> Unit) {
    val c = LocalAppColors.current
    val style = borderStyle(border); val bcol = borderColorIndex(border)
    Column(Modifier.fillMaxWidth()) {
        Text("카드 색", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
        Swatches(color, onColor)
        Text("테두리", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("없음", "얇게", "보통", "굵게").forEachIndexed { i, label ->
                val on = i == style
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.pri else c.card2)
                    .clickable(role = Role.RadioButton) { onBorder(encodeBorder(i, if (i == 0) 0 else bcol)) }
                    .semantics { contentDescription = "테두리 $label" + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.onPri else c.ink, fontSize = 13.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
                }
            }
        }
        if (style > 0) {
            Text("테두리 색", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
            BorderSwatches(bcol, color) { onBorder(encodeBorder(style, it)) }
        }
    }
}

@Composable
private fun Line() {
    val c = LocalAppColors.current
    Box(Modifier.fillMaxWidth().padding(start = 90.dp, end = 16.dp).height(1.dp).background(c.line))
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, hint: String, keyboard: KeyboardType = KeyboardType.Text, suffix: String = "", money: Boolean = false) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.sub, fontSize = 13.sp, modifier = Modifier.width(74.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = c.mut, fontSize = 15.sp)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard),
                cursorBrush = SolidColor(c.pri), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                visualTransformation = if (money) kr.co.chagok.ui.common.MoneyCommas else androidx.compose.ui.text.input.VisualTransformation.None,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        if (suffix.isNotEmpty()) Text(suffix, color = c.sub, fontSize = 15.sp)
    }
}
