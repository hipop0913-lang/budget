package kr.co.chagok.ui.assets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.AssetBalance
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

private const val UNASSIGNED = "미지정"

/** 자산 화면. 설정의 "자산 화면"에 따라 A-1 카드 넘기기 / A-2 목록형 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssetsScreen(vm: LedgerViewModel, bottom: PaddingValues, cardsView: Boolean, onEntry: (kr.co.chagok.data.EntryEntity) -> Unit = {}, onEdit: (AssetEntity?) -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    var showHidden by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<AssetEntity?>(null) }
    var deleting by remember { mutableStateOf<AssetEntity?>(null) }
    androidx.activity.compose.BackHandler(editMode) { editMode = false }
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    val everything = vm.balances(data)
    // 가족 공통 · 내 것은 위에, 다른 사람 것은 맨 아래 "엄마 것"에 (보기만)
    val all = everything.filter { own.mine(it.asset) }
    val theirs = everything.filter { !own.mine(it.asset) && !it.asset.hidden }
    // '미지정'은 자산을 안 고른 내역이 쓰는 칸이라 목록에서 빼고, 그런 내역이 있을 때만 맨 아래 한 줄로 (0.51.0)
    val unassigned = all.firstOrNull { it.asset.name == UNASSIGNED }
    val unassignedCount = if (unassigned == null) 0 else vm.entriesOf(data, UNASSIGNED).size
    var unassignedOpen by remember { mutableStateOf(false) }
    val visible = all.filter { !it.asset.hidden && it.asset.name != UNASSIGNED }
    val hidden = all.filter { it.asset.hidden }
    val groupOrder = data.groups.sortedBy { it.position }.map { it.name }
    fun order(list: List<AssetBalance>) = list.sortedWith(compareBy<AssetBalance>({ groupOrder.indexOf(it.asset.groupName).let { i -> if (i < 0) 999 else i } }, { it.asset.position }))

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = bottom.calculateBottomPadding() + 96.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("자산", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Box(Modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).clickable(role = Role.Button) { editMode = !editMode }.padding(horizontal = 12.dp)
                    .semantics { contentDescription = if (editMode) "편집 끝내기" else "자산 편집" }, contentAlignment = Alignment.Center) {
                    Text(if (editMode) "완료" else "편집", color = if (editMode) c.priInk else c.sub, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (!editMode) Row(
                    Modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).background(c.card).clickable(role = Role.Button) { onEdit(null) }
                        .padding(horizontal = 14.dp).semantics { contentDescription = "자산 추가" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Plus, c.ink, 16.dp)
                    Text("추가", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
        if (editMode) {
            item {
            }
            all.map { it.asset }.groupBy { it.groupName }.toList()
                .sortedBy { (g, _) -> groupOrder.indexOf(g).let { if (it < 0) 999 else it } }
                .forEach { (group, items) ->
                    item(key = "edit-$group") { AssetReorderGroup(vm, group, items.sortedBy { it.position }, onEdit = { onEdit(it) }, onDelete = { deleting = it }) }
                }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).height(52.dp).clip(RoundedCornerShape(16.dp))
                    .border(2.dp, c.pri, RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onEdit(null) }.semantics { contentDescription = "자산 추가" },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Plus, c.priInk, 18.dp)
                    Text("자산 추가", color = c.priInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp))
                }
            }
        } else if (cardsView) {
            val cards = order(visible.filter { it.asset.kind == AssetKind.CARD })
            val others = order(visible.filter { it.asset.kind != AssetKind.CARD })
            if (cards.isNotEmpty()) item { CardCarousel(cards, { kr.co.chagok.data.CardInfo.of(it, data.entries, data.assets) }, { a, l4 -> vm.saveAsset(a, a.copy(last4 = l4)) {} }) { detail = it } }
            if (others.isNotEmpty()) item {
                Header("은행 · 현금", null)
                ListCard(others) { detail = it }
            }
        } else {
            visible.groupBy { it.asset.groupName }.toList()
                .sortedBy { (g, _) -> groupOrder.indexOf(g).let { if (it < 0) 999 else it } }
                .forEach { (group, items) ->
                    item {
                        Header(group, null)
                        ListCard(items.sortedBy { it.asset.position }) { detail = it }
                    }
                }
        }
        if (!editMode) theirs.groupBy { own.ownerName(it.asset) ?: "" }.forEach { (who, items) ->
            item(key = "theirs-$who") {
                Header("$who 소유", "보기만")
                ListCard(order(items)) { detail = it }
            }
        }
        if (visible.isEmpty() && !editMode) item {
            Text("자산이 없어요", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
        }
        if (!editMode && unassigned != null && unassignedCount > 0) item(key = "unassigned") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).card(c).clickable { unassignedOpen = true }
                .padding(horizontal = 18.dp, vertical = 14.dp).semantics { contentDescription = "자산 미지정 내역 ${unassignedCount}건, 보기" },
                verticalAlignment = Alignment.CenterVertically) {
                Text("자산 미지정 내역", color = c.sub, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${unassignedCount}건 ›", color = c.mut, fontSize = 13.sp)
            }
        }
        if (hidden.isNotEmpty() && !editMode) item {
            Text(if (showHidden) "숨긴 자산 접기" else "숨긴 자산 ${hidden.size}개 보기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp).clip(RoundedCornerShape(8.dp)).clickable { showHidden = !showHidden }.padding(6.dp))
            if (showHidden) ListCard(order(hidden)) { detail = it }
        }
    }
    if (unassignedOpen && unassigned != null) AssetHistorySheet(vm, unassigned.asset, onEntry = { unassignedOpen = false; onEntry(it) }) { unassignedOpen = false }
    detail?.let { d -> AssetDetailSheet(vm, d, onEdit = { onEdit(it) }) { detail = null } }
    deleting?.let { d -> AssetDeleteFlow(vm, d, onCancel = { deleting = null }, onDone = { deleting = null }) }
}

@Composable
private fun Header(title: String, right: String?) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 6.dp)) {
        Text(title, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right != null) Text(right, color = c.sub, fontSize = 13.sp)
    }
}

@Composable
private fun ListCard(items: List<AssetBalance>, onOpen: (AssetEntity) -> Unit) {
    val c = LocalAppColors.current
    val own = kr.co.chagok.ui.common.LocalOwnership.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(vertical = 2.dp)) {
        items.forEach { b ->
            val a = b.asset
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(a) }.padding(horizontal = 16.dp, vertical = 7.dp).semantics { contentDescription = "${a.display}, 자세히" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (a.kind == AssetKind.CARD) MiniCard(a) else BankPill(a)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(a.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        a.kind == AssetKind.CARD -> listOfNotNull(
                            a.bankName.takeIf { it.isNotBlank() },
                            a.payDay.takeIf { it > 0 }?.let { "${it}일 결제" },
                        ).joinToString(" · ")
                        a.kind == AssetKind.BANK && a.bankName.isBlank() -> ""
                        else -> ""
                    }
                    if (sub.isNotEmpty()) Text(sub, color = c.sub, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
                }
                if (own.onlyMe(a)) Text("나만", color = c.mut, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                Icon(Icons.Chevron, c.mut, 16.dp)
            }
        }
    }
}

/** A-1 카드 넘기기: 누르면 뒤집혀서 뒷면(이번 달 사용 · 결제) */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardCarousel(cards: List<AssetBalance>, info: (AssetEntity) -> kr.co.chagok.data.CardInfo, onLast4: (AssetEntity, String) -> Unit, onOpen: (AssetEntity) -> Unit) {
    val c = LocalAppColors.current
    val pager = rememberPagerState { cards.size }
    val flipped = remember { mutableStateMapOf<Long, Boolean>() }
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("카드", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
    }
    HorizontalPager(pager, contentPadding = PaddingValues(start = 16.dp, end = 48.dp), pageSpacing = 12.dp) { i ->
        val a = cards[i].asset
        FlipCard(a, flipped[a.id] == true, { flipped[a.id] = flipped[a.id] != true }, Modifier.fillMaxWidth().padding(vertical = 6.dp), onLongClick = { onOpen(a) }) { CardSecretPanel(a, info(a)) { l4 -> onLast4(a, l4) } }
    }
    val cur = cards.getOrNull(pager.currentPage) ?: return
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
        cards.indices.forEach { i ->
            Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 16.dp else 6.dp, 6.dp).clip(CircleShape).background(if (i == pager.currentPage) c.pri else c.line))
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).card(c).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(cur.asset.display, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = listOfNotNull(cur.asset.payDay.takeIf { it > 0 }?.let { "${it}일 결제" }, cur.asset.payAccount.takeIf { it.isNotBlank() }?.let { "$it 출금" }).joinToString(" · ")
            if (info.isNotEmpty()) Text(info, color = c.sub, fontSize = 12.sp, maxLines = 1)
        }
        Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.card2).clickable(role = Role.Button) { onOpen(cur.asset) }.padding(horizontal = 12.dp)
            .semantics { contentDescription = "${cur.asset.name} 자세히" }, contentAlignment = Alignment.Center) {
            Text("자세히", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
