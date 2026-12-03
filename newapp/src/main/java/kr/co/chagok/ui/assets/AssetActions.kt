package kr.co.chagok.ui.assets

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

/** 자산 표시 머리(카드면 작은 카드, 아니면 은행 이름) */
@Composable
fun AssetLead(a: AssetEntity) { if (a.kind == AssetKind.CARD) MiniCard(a) else BankPill(a) }

/** ① 자산 상세 창: 카드·잔액·결제 예정 + 수정 / 숨기기 / 삭제 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailSheet(vm: LedgerViewModel, asset: AssetEntity, onEdit: (AssetEntity) -> Unit, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val data by vm.data.collectAsStateWithLifecycle()
    val a = data.assets.firstOrNull { it.id == asset.id } ?: asset
    val balance = vm.balances(data).firstOrNull { it.asset.id == a.id }?.balance ?: a.openingBalance
    val used = vm.monthUsage(data, a.name)
    val count = vm.entriesOf(data, a.name).size
    var flipped by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.card, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            if (a.kind == AssetKind.CARD) {
                FlipCard(a, flipped, { flipped = !flipped }, Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                    CardSecretPanel(a) { l4 -> vm.saveAsset(a, a.copy(last4 = l4)) {} }
                }
                Text(if (flipped) "카드를 누르면 앞면" else "카드를 누르면 뒷면(카드번호·유효기간·CVC)", color = c.mut, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BankPill(a, 36.dp)
                    Text(a.name, color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("현재 잔액", color = c.sub, fontSize = 12.sp)
                    Text(won(balance), color = if (balance < 0) c.pri else c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (a.kind == AssetKind.CARD && (a.payDay > 0 || a.payAccount.isNotBlank())) {
                        Text("결제 예정", color = c.sub, fontSize = 12.sp)
                        val pay = data.assets.firstOrNull { it.name == a.payAccount }?.display ?: a.payAccount
                        Text(listOfNotNull(a.payDay.takeIf { it > 0 }?.let { "${it}일" }, pay.takeIf { it.isNotBlank() }).joinToString(" · "),
                            color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    } else {
                        Text("이번 달 사용", color = c.sub, fontSize = 12.sp)
                        Text(won(used), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            UsageRow(if (a.kind == AssetKind.CARD) "이번 달 사용 ${num(used)}원" else if (a.hidden) "숨긴 자산" else "내역", count) { history = true }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("수정", Icons.Pen, c.pri, Color.White, Modifier.weight(1f)) { onDismiss(); onEdit(a) }
                ActionButton(if (a.hidden) "숨김 해제" else "숨기기", Icons.Eye, c.card2, c.sub, Modifier.weight(1f)) {
                    vm.setAssetHidden(a, !a.hidden)
                    Toast.makeText(context, if (a.hidden) "다시 보이게 했어요" else "숨겼어요. 자산 화면 맨 아래에서 다시 볼 수 있어요", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
                ActionButton("삭제", Icons.Trash, c.card2, c.pri, Modifier.weight(1f)) { deleting = true }
            }
        }
    }
    if (deleting) AssetDeleteFlow(vm, a, onCancel = { deleting = false }, onDone = { deleting = false; onDismiss() })
    if (history) AssetHistorySheet(vm, a) { history = false }
}

/** 이 자산을 쓴 내역 건수 + 내역 보기 */
@Composable
fun UsageRow(title: String, count: Int, onHistory: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).clickable(enabled = count > 0, onClick = onHistory)
        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(if (count > 0) "이 자산을 쓴 내역 ${num(count.toLong())}건" else "아직 이 자산을 쓴 내역이 없어요", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (count > 0) Text("내역 보기 ›", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, bg: Color, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, ink, 18.dp)
        Text(label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 5.dp))
    }
}

/** ⑤ 삭제 확인. 내역이 있으면 숨기기 / 옮기고 삭제 / 내역도 함께 삭제 중에서 고른다 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDeleteFlow(vm: LedgerViewModel, a: AssetEntity, onCancel: () -> Unit, onDone: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val count = vm.entriesOf(data, a.name).size
    var choice by remember { mutableIntStateOf(0) } // 0 숨기기 · 1 옮기고 삭제 · 2 내역도 삭제
    var step by remember { mutableStateOf("ask") } // ask | move | sure

    when {
        count == 0 && step == "ask" -> AlertDialog(onDismissRequest = onCancel, title = { Text("${a.display} 삭제") },
            text = { Text("이 자산을 쓴 내역이 없어요. 삭제할까요?") },
            confirmButton = { TextButton({ vm.deleteAsset(a, null); onDone() }) { Text("삭제", color = c.pri) } },
            dismissButton = { TextButton(onCancel) { Text("취소") } })
        step == "ask" -> AlertDialog(onDismissRequest = onCancel, title = { Text("${a.display} 삭제") },
            text = {
                Column {
                    Text("이 자산으로 쓴 내역이 ${num(count.toLong())}건 있어요. 어떻게 할까요?", color = c.sub, fontSize = 14.sp)
                    listOf(
                        Triple("숨기기", "내역과 잔액은 그대로, 목록에서만 빼요 (추천)", c.ink),
                        Triple("다른 자산으로 옮기고 삭제", "${num(count.toLong())}건을 고른 자산으로 옮겨요", c.ink),
                        Triple("내역도 함께 삭제", "${num(count.toLong())}건이 지워져요 · 되돌릴 수 없어요", c.pri),
                    ).forEachIndexed { i, (t, s, col) ->
                        val on = i == choice
                        Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.priSoft else c.card2)
                            .then(if (on) Modifier.border(2.dp, c.pri, RoundedCornerShape(14.dp)) else Modifier)
                            .clickable(role = Role.RadioButton) { choice = i }.padding(horizontal = 14.dp, vertical = 11.dp)
                            .semantics { contentDescription = "$t, $s" + if (on) ", 선택됨" else "" }) {
                            Text(t, color = col, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Text(s, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({
                    when (choice) {
                        0 -> { vm.setAssetHidden(a, true); onDone() }
                        1 -> step = "move"
                        else -> step = "sure"
                    }
                }) { Text(listOf("숨기기", "옮길 자산 고르기", "다음")[choice], color = c.pri, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onCancel) { Text("취소") } })
        step == "sure" -> AlertDialog(onDismissRequest = { step = "ask" }, title = { Text("정말 내역까지 지울까요?") },
            text = { Text("${a.display}와 이 자산으로 쓴 내역 ${num(count.toLong())}건(이체 포함)이 모두 지워져요.\n지운 뒤에는 되돌릴 수 없어요. 걱정되면 먼저 더보기 → 백업 파일로 저장을 해두세요.") },
            confirmButton = { TextButton({ vm.deleteAssetWithEntries(a); onDone() }) { Text("${num(count.toLong())}건과 함께 삭제", color = c.pri, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ step = "ask" }) { Text("뒤로") } })
        step == "move" -> ModalBottomSheet(onDismissRequest = { step = "ask" }, containerColor = c.card) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
                Text("${num(count.toLong())}건을 옮길 자산", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(data.assets.filter { it.id != a.id && !it.archived }.sortedBy { it.position }) { t ->
                        Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).clickable { vm.deleteAsset(a, t.name); onDone() }
                            .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AssetLead(t)
                            Text(t.display, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 이 자산을 쓴 내역 목록 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetHistorySheet(vm: LedgerViewModel, a: AssetEntity, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val list = vm.entriesOf(data, a.name)
    val names = data.assets.associate { it.name to it.display }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            Text("${a.display} 내역 ${num(list.size.toLong())}건", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                items(list, key = { it.id }) { e -> HistoryRow(e, a.name, names) }
            }
        }
    }
}

@Composable
private fun HistoryRow(e: EntryEntity, me: String, names: Map<String, String>) {
    val c = LocalAppColors.current
    val d = LocalDate.parse(e.date)
    val title = e.note.ifBlank { e.counterparty.ifBlank { if (e.kind == Kind.TRANSFER) "이체" else e.category.ifBlank { "미분류" } } }
    val sub = when (e.kind) {
        Kind.TRANSFER -> if (e.account == me) "→ ${names[e.toAccount] ?: e.toAccount}" else "← ${names[e.account] ?: e.account}"
        else -> e.category.ifBlank { "미분류" }
    }
    // 이 자산 기준 들어오고 나간 돈
    val delta = when (e.kind) {
        Kind.INCOME -> e.amount
        Kind.EXPENSE -> -e.amount
        else -> if (e.account == me) -(e.amount + e.fee) else e.amount
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${d.monthValue}.${d.dayOfMonth}", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(50.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = c.sub, fontSize = 12.sp, maxLines = 1)
        }
        Text((if (delta > 0) "+" else "-") + num(kotlin.math.abs(delta)), color = if (delta > 0) c.inc else c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** ② 편집 모드: 그룹 안에서 ⋮⋮ 끌어 순서, − 로 삭제, 줄을 누르면 수정 */
@Composable
fun AssetReorderGroup(vm: LedgerViewModel, title: String, items: List<AssetEntity>, onEdit: (AssetEntity) -> Unit, onDelete: (AssetEntity) -> Unit) {
    val c = LocalAppColors.current
    val list = remember { mutableStateListOf<AssetEntity>() }
    LaunchedEffect(items) { list.clear(); list.addAll(items) }
    var dragging by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 60.dp.toPx() }
    fun commit() { vm.reorderAssets(list.toList()) }

    Text(title, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, top = 16.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)).background(c.card).padding(vertical = 4.dp)) {
        list.forEachIndexed { i, a -> androidx.compose.runtime.key(a.id) {
            val drag = dragging == a.id
            Row(
                Modifier.fillMaxWidth().height(60.dp).zIndex(if (drag) 1f else 0f).graphicsLayer { if (drag) { translationY = offset; shadowElevation = 12f } }
                    .background(if (drag) c.card2 else c.card).clickable { onEdit(a) }.padding(start = 12.dp)
                    .semantics {
                        contentDescription = "${a.display}, 눌러서 수정"
                        customActions = listOf(
                            CustomAccessibilityAction("위로") { if (i > 0) { list.add(i - 1, list.removeAt(i)); commit() }; true },
                            CustomAccessibilityAction("아래로") { if (i < list.size - 1) { list.add(i + 1, list.removeAt(i)); commit() }; true },
                            CustomAccessibilityAction("삭제") { onDelete(a); true },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { onDelete(a) }.semantics { contentDescription = "${a.name} 삭제" }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(c.pri), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(11.dp).height(2.5.dp).background(Color.White))
                    }
                }
                Spacer(Modifier.width(6.dp))
                AssetLead(a)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(a.name, color = if (a.hidden) c.mut else c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (a.hidden) Text("숨김", color = c.mut, fontSize = 12.sp)
                }
                Box(Modifier.size(48.dp, 60.dp).pointerInput(a.id) {
                    detectDragGestures(
                        onDragStart = { dragging = a.id; offset = 0f },
                        onDragEnd = { dragging = null; offset = 0f; commit() },
                        onDragCancel = { dragging = null; offset = 0f },
                        onDrag = { ch, amt ->
                            ch.consume(); offset += amt.y
                            val k = list.indexOfFirst { it.id == a.id }
                            if (offset > rowPx * 0.6f && k < list.size - 1) { list.add(k + 1, list.removeAt(k)); offset -= rowPx }
                            else if (offset < -rowPx * 0.6f && k > 0) { list.add(k - 1, list.removeAt(k)); offset += rowPx }
                        },
                    )
                }.semantics { contentDescription = "${a.name} 순서 바꾸기 손잡이" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Handle, if (drag) c.pri else c.mut, 22.dp)
                }
            }
        } }
    }
}

