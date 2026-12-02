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

/** 자산 화면. 설정의 "자산 화면"에 따라 A-1 카드 넘기기 / A-2 목록형 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssetsScreen(vm: LedgerViewModel, bottom: PaddingValues, cardsView: Boolean, onEdit: (AssetEntity?) -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    var showHidden by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<AssetEntity?>(null) }
    var deleting by remember { mutableStateOf<AssetEntity?>(null) }
    androidx.activity.compose.BackHandler(editMode) { editMode = false }
    val all = vm.balances(data)
    val visible = all.filter { !it.asset.hidden }
    val hidden = all.filter { it.asset.hidden }
    val total = visible.sumOf { it.balance }
    val month = remember(data.entries, vm.periods) { vm.inPeriod(data.entries, vm.periods.period(LocalDate.now())) }
    val used = remember(month) {
        val m = HashMap<String, Long>()
        month.forEach { e -> if (e.kind == Kind.EXPENSE) m[e.account] = (m[e.account] ?: 0) + e.amount }
        m
    }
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
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(18.dp)) {
                Text("순자산", color = c.sub, fontSize = 13.sp)
                Text(won(total), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (editMode) {
            item {
                Text("≡ 를 끌어서 순서 바꾸기 · − 로 삭제 · 줄을 누르면 수정", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, top = 12.dp))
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
            if (cards.isNotEmpty()) item { CardCarousel(cards, used) { detail = it } }
            if (others.isNotEmpty()) item {
                Header("은행 · 현금", null)
                ListCard(others, used) { detail = it }
            }
        } else {
            visible.groupBy { it.asset.groupName }.toList()
                .sortedBy { (g, _) -> groupOrder.indexOf(g).let { if (it < 0) 999 else it } }
                .forEach { (group, items) ->
                    item {
                        Header(group, won(items.sumOf { it.balance }))
                        ListCard(items.sortedBy { it.asset.position }, used) { detail = it }
                    }
                }
        }
        if (visible.isEmpty() && !editMode) item {
            Text("자산이 없어요. 오른쪽 위 \"추가\"로 통장·카드를 넣어보세요.", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
        }
        if (hidden.isNotEmpty() && !editMode) item {
            Text(if (showHidden) "숨긴 자산 접기" else "숨긴 자산 ${hidden.size}개 보기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, top = 16.dp).clip(RoundedCornerShape(8.dp)).clickable { showHidden = !showHidden }.padding(6.dp))
            if (showHidden) ListCard(order(hidden), used) { detail = it }
        }
    }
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
private fun ListCard(items: List<AssetBalance>, used: Map<String, Long>, onOpen: (AssetEntity) -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(vertical = 4.dp)) {
        items.forEach { b ->
            val a = b.asset
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(a) }.padding(horizontal = 16.dp, vertical = 11.dp).semantics { contentDescription = "${a.display} ${won(b.balance)}, 자세히" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (a.kind == AssetKind.CARD) MiniCard(a) else BankPill(a)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(a.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        a.kind == AssetKind.CARD -> listOfNotNull(
                            a.bankName.takeIf { it.isNotBlank() },
                            (used[a.name] ?: 0).takeIf { it > 0 }?.let { "이번 달 ${num(it)}원" },
                            a.payDay.takeIf { it > 0 }?.let { "${it}일 결제" },
                        ).joinToString(" · ")
                        a.kind == AssetKind.BANK && a.bankName.isBlank() -> ""
                        else -> ""
                    }
                    if (sub.isNotEmpty()) Text(sub, color = c.sub, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
                }
                Text(won(b.balance), color = if (b.balance < 0) c.pri else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A-1 카드 넘기기: 누르면 뒤집혀서 뒷면(CVC) */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardCarousel(cards: List<AssetBalance>, used: Map<String, Long>, onOpen: (AssetEntity) -> Unit) {
    val c = LocalAppColors.current
    val pager = rememberPagerState { cards.size }
    val flipped = remember { mutableStateMapOf<Long, Boolean>() }
    val totalUsed = cards.sumOf { used[it.asset.name] ?: 0 }
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("카드", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        Text("  이번 달 사용 ${num(totalUsed)}원", color = c.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("눌러서 뒤집기 · 꾹 눌러 자세히", color = c.mut, fontSize = 12.sp)
    }
    HorizontalPager(pager, contentPadding = PaddingValues(start = 16.dp, end = 48.dp), pageSpacing = 12.dp) { i ->
        val a = cards[i].asset
        FlipCard(a, flipped[a.id] == true, { flipped[a.id] = flipped[a.id] != true }, Modifier.fillMaxWidth().padding(vertical = 6.dp), onLongClick = { onOpen(a) }) { CardSecretPanel(a) }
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
            Text(
                listOfNotNull("이번 달 ${num(used[cur.asset.name] ?: 0)}원", cur.asset.payDay.takeIf { it > 0 }?.let { "${it}일 결제" }, cur.asset.payAccount.takeIf { it.isNotBlank() }?.let { "$it 출금" }).joinToString(" · "),
                color = c.sub, fontSize = 12.sp, maxLines = 1,
            )
        }
        Text(won(cur.balance), color = if (cur.balance < 0) c.pri else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.card2).clickable(role = Role.Button) { onOpen(cur.asset) }.padding(horizontal = 12.dp)
            .semantics { contentDescription = "${cur.asset.name} 자세히" }, contentAlignment = Alignment.Center) {
            Text("자세히", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
