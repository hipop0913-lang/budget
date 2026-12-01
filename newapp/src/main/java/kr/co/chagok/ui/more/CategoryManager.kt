package kr.co.chagok.ui.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.Segmented
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.theme.LocalAppColors
import kr.co.chagok.ui.theme.Pretendard

val CATEGORY_ICONS = listOf(
    "🍜", "☕", "🛒", "🚕", "🏠", "🎬", "💊", "👔", "🎁", "📙", "💵", "👶", "✈️", "🐶", "💡", "⛽",
    "📱", "💄", "🏋️", "🎮", "🍺", "🧾", "🏦", "💳", "📈", "🎓", "🚌", "🌱", "💰", "🍰", "🧸",
)

/** 편집 대상: 기존 분류이거나, 새 분류(부모 이름 또는 null=대분류) */
private data class EditTarget(val category: CategoryEntity?, val parent: String?)

/** 분류 관리 (시안 C-1) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManager(vm: LedgerViewModel, onClose: () -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    var income by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf("") }
    var edit by remember { mutableStateOf<EditTarget?>(null) }
    val all = data.categories.filter { it.income == income }
    val roots = remember { mutableStateListOf<CategoryEntity>() }
    LaunchedEffect(all) { roots.clear(); roots.addAll(all.filter { it.isRoot }.sortedBy { it.position }) }

    BackHandler { if (edit != null) edit = null else onClose() }

    // 끌어서 순서 바꾸기 (대분류)
    val listState = rememberLazyListState()
    var dragging by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 64.dp.toPx() }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Close, "닫기", onClose)
            Text("분류 관리", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Row(Modifier.padding(end = 6.dp).height(38.dp).clip(RoundedCornerShape(19.dp)).background(c.card).clickable(role = Role.Button) { edit = EditTarget(null, null) }
                .padding(horizontal = 14.dp).semantics { contentDescription = "대분류 추가" }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Plus, c.ink, 16.dp)
                Text("추가", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
            }
        }
        Segmented(listOf("지출", "수입"), if (income) 1 else 0, { income = it == 1; expanded = "" }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), colors = listOf(c.pri, c.inc))
        Text("꾹 누른 채 끌면 순서가 바뀌어요 · 누르면 수정", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, top = 6.dp, bottom = 4.dp))
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            itemsIndexed(roots, key = { _, r -> r.id }) { index, r ->
                val children = all.filter { !it.isRoot && it.parent == r.name }.sortedBy { it.position }
                val isDrag = dragging == r.id
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .graphicsLayer { if (isDrag) { translationY = dragOffset; scaleX = 1.02f; scaleY = 1.02f } }
                        .then(if (isDrag) Modifier.shadow(10.dp, RoundedCornerShape(20.dp)) else Modifier)
                        .card(c, 20.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).clickable { edit = EditTarget(r, null) }.padding(start = 12.dp)
                            .semantics {
                                contentDescription = r.name + (if (r.archived) ", 숨김" else "") + ", 하위 ${children.size}개"
                                customActions = listOf(
                                    CustomAccessibilityAction("위로") { if (index > 0) { roots.add(index - 1, roots.removeAt(index)); vm.reorderCategories(roots.toList()) }; true },
                                    CustomAccessibilityAction("아래로") { if (index < roots.size - 1) { roots.add(index + 1, roots.removeAt(index)); vm.reorderCategories(roots.toList()) }; true },
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(r.name, r.icon, if (income) Kind.INCOME else Kind.EXPENSE, 36.dp)
                        Text(r.name, color = if (r.archived) c.mut else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                        Text(if (r.archived) "  숨김" else if (children.isNotEmpty()) "  하위 ${children.size}" else "", color = c.mut, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable { expanded = if (expanded == r.name) "" else r.name }
                            .semantics { contentDescription = if (expanded == r.name) "하위 분류 접기" else "하위 분류 펼치기" }, contentAlignment = Alignment.Center) {
                            Text(if (expanded == r.name) "︿" else "﹀", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        // 끌기 손잡이
                        Box(Modifier.size(44.dp, 56.dp).pointerInput(r.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragging = r.id; dragOffset = 0f },
                                onDragEnd = { dragging = null; dragOffset = 0f; vm.reorderCategories(roots.toList()) },
                                onDragCancel = { dragging = null; dragOffset = 0f },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val i = roots.indexOfFirst { it.id == r.id }
                                    if (dragOffset > rowPx * 0.6f && i < roots.size - 1) { roots.add(i + 1, roots.removeAt(i)); dragOffset -= rowPx }
                                    else if (dragOffset < -rowPx * 0.6f && i > 0) { roots.add(i - 1, roots.removeAt(i)); dragOffset += rowPx }
                                },
                            )
                        }.semantics { contentDescription = "${r.name} 순서 바꾸기 손잡이" }, contentAlignment = Alignment.Center) {
                            Text("⋮⋮", color = c.mut, fontSize = 15.sp)
                        }
                    }
                    if (expanded == r.name) {
                        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(c.card2)) {
                            children.forEachIndexed { ci, ch ->
                                Row(Modifier.fillMaxWidth().height(46.dp).clickable { edit = EditTarget(ch, r.name) }.padding(horizontal = 14.dp)
                                    .semantics {
                                        contentDescription = ch.leaf + if (ch.archived) ", 숨김" else ""
                                        customActions = listOf(
                                            CustomAccessibilityAction("위로") { if (ci > 0) vm.reorderCategories(children.toMutableList().apply { add(ci - 1, removeAt(ci)) }); true },
                                            CustomAccessibilityAction("아래로") { if (ci < children.size - 1) vm.reorderCategories(children.toMutableList().apply { add(ci + 1, removeAt(ci)) }); true },
                                        )
                                    }, verticalAlignment = Alignment.CenterVertically) {
                                    Text(ch.leaf, color = if (ch.archived) c.mut else c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    if (ch.archived) Text("숨김", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
                                    if (ci > 0) Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable { vm.reorderCategories(children.toMutableList().apply { add(ci - 1, removeAt(ci)) }) }
                                        .semantics { contentDescription = "${ch.leaf} 위로" }, contentAlignment = Alignment.Center) { Text("↑", color = c.mut, fontSize = 14.sp) }
                                }
                            }
                            Row(Modifier.fillMaxWidth().height(46.dp).clickable { edit = EditTarget(null, r.name) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("＋ 하위 분류 추가", color = c.priInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    edit?.let { t -> CategorySheet(vm, t, income, all) { edit = null } }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CategorySheet(vm: LedgerViewModel, t: EditTarget, income: Boolean, all: List<CategoryEntity>, onDone: () -> Unit) {
    val c = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val old = t.category
    val isRoot = t.parent == null
    var name by remember { mutableStateOf(old?.leaf ?: "") }
    var icon by remember { mutableStateOf(old?.icon ?: "") }
    var archived by remember { mutableStateOf(old?.archived ?: false) }
    var error by remember { mutableStateOf("") }
    var usage by remember { mutableStateOf<Int?>(null) }
    var moving by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDone, containerColor = c.card, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            Text(
                when { old == null && isRoot -> "대분류 추가"; old == null -> "${t.parent} › 하위 분류 추가"; isRoot -> "분류 수정"; else -> "${t.parent} › 하위 분류 수정" },
                color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isRoot) CategoryBadge(name, icon, if (income) Kind.INCOME else Kind.EXPENSE, 46.dp)
                Column(Modifier.weight(1f).padding(start = if (isRoot) 12.dp else 0.dp)) {
                    Box {
                        if (name.isEmpty()) Text("이름", color = c.mut, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        BasicTextField(name, { name = it.replace("›", "").take(20); error = "" }, singleLine = true,
                            textStyle = TextStyle(color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Pretendard), cursorBrush = SolidColor(c.pri),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "분류 이름" })
                    }
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(2.dp).background(c.pri))
                }
            }
            if (isRoot) {
                Text("아이콘", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 8) {
                    (listOf("") + CATEGORY_ICONS).forEach { e ->
                        val on = e == icon
                        Box(Modifier.weight(1f).padding(3.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).background(if (on) c.priSoft else c.card2)
                            .then(if (on) Modifier.border(2.dp, c.pri, RoundedCornerShape(12.dp)) else Modifier)
                            .clickable(role = Role.RadioButton) { icon = e }.semantics { contentDescription = if (e.isEmpty()) "아이콘 없음(첫 글자)" else "아이콘 $e" },
                            contentAlignment = Alignment.Center) {
                            Text(if (e.isEmpty()) "가" else e, fontSize = if (e.isEmpty()) 14.sp else 18.sp, color = c.sub, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (old != null) {
                    Box(Modifier.weight(1.1f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).clickable(role = Role.Button) { archived = !archived },
                        contentAlignment = Alignment.Center) { Text(if (archived) "숨김 해제" else "숨기기", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.card2)
                        .clickable(role = Role.Button) { scope.launch { usage = vm.categoryUsage(old) } }, contentAlignment = Alignment.Center) {
                        Text("삭제", color = c.pri, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.weight(2f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.pri).clickable(role = Role.Button) {
                    vm.saveCategory(old, income, t.parent, name, if (isRoot) icon else old?.icon ?: "", archived) { e -> if (e == null) onDone() else error = e }
                }, contentAlignment = Alignment.Center) { Text("저장", color = c.onPri, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
            }
            if (old != null && archived != old.archived) Text(if (archived) "저장하면 입력할 때 목록에서 빠져요. 예전 내역은 그대로예요." else "저장하면 다시 목록에 보여요.",
                color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }

    val n = usage
    if (n != null && old != null) {
        val subs = if (old.isRoot) all.count { !it.isRoot && it.parent == old.name } else 0
        val subText = if (subs > 0) "\n하위 분류 ${subs}개도 같이 지워져요." else ""
        if (n == 0) AlertDialog(onDismissRequest = { usage = null }, title = { Text("${old.name} 삭제") }, text = { Text("이 분류를 쓴 내역이 없어요.$subText") },
            confirmButton = { TextButton({ vm.deleteCategory(old, null); usage = null; onDone() }) { Text("삭제", color = c.pri) } },
            dismissButton = { TextButton({ usage = null }) { Text("취소") } })
        else AlertDialog(onDismissRequest = { usage = null }, title = { Text("${old.name} 삭제") },
            text = { Text("이 분류를 쓴 내역이 ${num(n.toLong())}건 있어요.$subText\n\n내역을 지키려면 숨기기를 권해요. 지우려면 내역을 다른 분류로 옮긴 뒤 삭제해요.") },
            confirmButton = { TextButton({ usage = null; vm.saveCategory(old, income, t.parent, old.leaf, old.icon, true) { onDone() } }) { Text("숨기기", color = c.pri) } },
            dismissButton = { Row { TextButton({ usage = null; moving = true }) { Text("옮기고 삭제") }; TextButton({ usage = null }) { Text("취소") } } })
    }
    if (moving && old != null) ModalBottomSheet(onDismissRequest = { moving = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            Text("내역을 옮길 분류", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                val targets = all.filter { it.name != old.name && !it.name.startsWith(old.name + " › ") && !it.archived }
                    .sortedWith(compareBy({ r -> all.firstOrNull { it.isRoot && it.name == r.parent }?.position ?: 0 }, { if (it.isRoot) 0 else 1 }, { it.position }))
                itemsIndexed(targets) { _, ct ->
                    Row(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).clickable { moving = false; vm.deleteCategory(old, ct.name); onDone() }
                        .padding(start = if (ct.isRoot) 12.dp else 32.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (ct.isRoot) ct.name else ct.leaf, color = c.ink, fontSize = 15.sp, fontWeight = if (ct.isRoot) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
