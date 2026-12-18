package kr.co.chagok.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.EmptyNote
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.LocalAssetNames
import kr.co.chagok.ui.common.MoneyCommas
import kr.co.chagok.ui.common.Segmented
import kr.co.chagok.ui.common.assetLabel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.rowTitle
import kr.co.chagok.ui.common.rowNote
import kr.co.chagok.ui.common.AmountWithNote
import kr.co.chagok.ui.common.signed
import kr.co.chagok.ui.entry.AssetPicker
import kr.co.chagok.ui.entry.CategoryPicker
import kr.co.chagok.ui.home.netColor
import kr.co.chagok.ui.theme.AppColors
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.YearMonth

/** 검색 (시안 S-1 + S-2의 최근 찾은 것) */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: LedgerViewModel, onBack: () -> Unit, onEdit: (EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val q by vm.search.collectAsStateWithLifecycle()
    var recent by remember { mutableStateOf(vm.settings.recentSearches) }
    var sheet by remember { mutableStateOf("") } // period | category | account | amount
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val names = LocalAssetNames.current
    BackHandler(onBack = onBack)
    // 처음 열 때만 바로 입력 (내역 고치고 돌아올 땐 키보드 안 띄움)
    LaunchedEffect(Unit) { if (!q.active) runCatching { focus.requestFocus() } }

    val result = remember(data.entries, q, vm.periods, names) { if (q.active) SearchCalc.search(data.entries, q, vm.periods, { names[it] ?: it }) else null }
    val icons = remember(data.categories) { data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon } }
    fun keep() { if (q.text.isNotBlank()) { recent = SearchCalc.remember(recent, q.text); vm.settings.recentSearches = recent } }
    fun set(n: SearchQuery) { vm.search.value = n }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.card)
                .border(if (focused) 2.dp else 0.dp, if (focused) c.pri else c.card, RoundedCornerShape(24.dp)).padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Search, c.sub, 20.dp)
                Box(Modifier.weight(1f).padding(start = 10.dp)) {
                    if (q.text.isEmpty()) Text("내용 · 지출처 · 메모 · 금액", color = c.mut, fontSize = 16.sp)
                    BasicTextField(q.text, { set(q.copy(text = it)) }, Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = "찾을 말" },
                        singleLine = true, textStyle = TextStyle(color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(c.pri),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keep(); focusManager.clearFocus() }))
                }
                if (q.text.isNotEmpty()) IconButton(Icons.Close, "지우기", { set(q.copy(text = "")) }, tint = c.mut, size = 36.dp)
            }
        }
        // 필터 칩
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                FilterChip(q.period.label, q.period != SearchPeriod.ALL, true) { sheet = "period" }
                DropdownMenu(sheet == "period", { sheet = "" }) {
                    SearchPeriod.entries.forEach { p -> DropdownMenuItem({ Text(p.label, fontWeight = if (p == q.period) FontWeight.Bold else FontWeight.Normal) }, { set(q.copy(period = p)); sheet = "" }) }
                }
            }
            FilterChip(if (q.category.isEmpty()) "분류" else q.category.replace(" › ", " · "), q.category.isNotEmpty(), true) { sheet = "category" }
            FilterChip(if (q.account.isEmpty()) "자산" else assetLabel(q.account), q.account.isNotEmpty(), true) { sheet = "account" }
            FilterChip(amountLabel(q), q.minAmount > 0 || q.maxAmount > 0, true) { sheet = "amount" }
            FilterChip("지출만", q.kind == Kind.EXPENSE, false) { set(q.copy(kind = if (q.kind == Kind.EXPENSE) -1 else Kind.EXPENSE)) }
            FilterChip("수입만", q.kind == Kind.INCOME, false) { set(q.copy(kind = if (q.kind == Kind.INCOME) -1 else Kind.INCOME)) }
        }
        if (result == null) {
            Start(recent, onPick = { set(q.copy(text = it)); recent = SearchCalc.remember(recent, it); vm.settings.recentSearches = recent; focusManager.clearFocus() },
                onRemove = { t -> recent = recent - t; vm.settings.recentSearches = recent }, onClear = { recent = emptyList(); vm.settings.recentSearches = recent })
        } else {
            val tokens = q.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && !it.contains('~') && !it.startsWith("#") }
            val byMonth = remember(result) { result.hits.groupBy { vm.periods.period(LocalDate.parse(it.entry.date)) }.toList() }
            val thisYear = LocalDate.now().year
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { Summary(c, result) }
                if (result.hits.isEmpty()) item { Spacer(Modifier.height(10.dp)); EmptyNote("찾은 내역이 없어요", "다른 말로 찾거나 위의 칩을 풀어보세요.") }
                byMonth.forEach { (m, hits) ->
                    item(key = "m$m") {
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (m.year == thisYear) "${m.monthValue}월" else "${m.year}년 ${m.monthValue}월", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                                val net = hits.sumOf { it.entry.incomeAmount - it.entry.expenseAmount }
                                Text("${hits.size}건 · ${signed(net)}", color = c.sub, fontSize = 12.sp)
                            }
                            hits.forEachIndexed { i, h ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                                HitRow(h, tokens, icons) { keep(); onEdit(h.entry) }
                            }
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        "category" -> ModalBottomSheet(onDismissRequest = { sheet = "" }, containerColor = c.card) {
            var income by remember { mutableStateOf(q.categoryIncome) }
            Segmented(listOf("지출 분류", "수입 분류"), if (income) 1 else 0, { income = it == 1 }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            CategoryPicker(data.categories.filter { it.income == income && !it.archived }, if (income) Kind.INCOME else Kind.EXPENSE) {
                set(q.copy(category = it, categoryIncome = income)); sheet = ""
            }
            if (q.category.isNotEmpty()) TextButton({ set(q.copy(category = "")); sheet = "" }, Modifier.padding(start = 12.dp, bottom = 16.dp)) { Text("분류 상관없이 찾기", color = c.sub) }
        }
        "account" -> ModalBottomSheet(onDismissRequest = { sheet = "" }, containerColor = c.card) {
            AssetPicker(data.assets.filter { !it.archived }, data.groups.sortedBy { it.position }.map { it.name }, q.account, others = true) { set(q.copy(account = it)); sheet = "" }
            if (q.account.isNotEmpty()) TextButton({ set(q.copy(account = "")); sheet = "" }, Modifier.padding(start = 12.dp, bottom = 16.dp)) { Text("자산 상관없이 찾기", color = c.sub) }
        }
        "amount" -> AmountRangeDialog(q.minAmount, q.maxAmount, onDismiss = { sheet = "" }) { lo, hi -> set(q.copy(minAmount = lo, maxAmount = hi)); sheet = "" }
    }
}

private fun amountLabel(q: SearchQuery): String = when {
    q.minAmount > 0 && q.maxAmount > 0 -> "${short(q.minAmount)}~${short(q.maxAmount)}"
    q.minAmount > 0 -> "${short(q.minAmount)} 이상"
    q.maxAmount > 0 -> "${short(q.maxAmount)} 이하"
    else -> "금액"
}

/** 칩에 쓰는 짧은 금액: 12,000 → 1.2만 */
private fun short(v: Long): String = when {
    v >= 10_000 && v % 1_000 == 0L -> (v / 1_000).let { k -> if (k % 10 == 0L) "${k / 10}만" else "${k / 10}.${k % 10}만" }
    else -> num(v)
}

@Composable
private fun FilterChip(label: String, on: Boolean, menu: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (on) c.pri else c.card).clickable(role = Role.Button, onClick = onClick)
        .padding(start = 14.dp, end = if (menu) 10.dp else 14.dp).semantics { contentDescription = label + if (on) ", 켜짐" else "" },
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (on) c.onPri else c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (menu) Text(" ▾", color = if (on) c.onPri else c.sub, fontSize = 11.sp)
    }
}

@Composable
private fun Summary(c: AppColors, r: SearchResult) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).card(c).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("찾은 내역 ${num(r.hits.size.toLong())}건", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (r.hits.isNotEmpty()) Text(signed(r.net) + "원", color = netColor(c, r.net), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        }
        if (r.months >= 2 && r.topMonth != null) {
            val label = if (r.expense > 0) "최대 지출 월" else "최대 수입 월"
            Text("월 평균 ${num(r.monthlyAverage)}원 · $label ${r.topMonth.monthValue}월 (${num(r.topMonthAmount)}원)", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        } else if (r.income > 0 && r.expense > 0) {
            Text("지출 ${num(r.expense)}원 · 수입 ${num(r.income)}원", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun HitRow(h: SearchHit, tokens: List<String>, icons: Map<String, String>, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val e = h.entry
    val d = LocalDate.parse(e.date)
    val title = rowTitle(e, e.category.substringAfterLast(" › "))
    val note = rowNote(e)
    val sub = buildList {
        add(e.category.substringAfterLast(" › "))
        when (h.field) {
            "", "분류", "금액" -> {}
            "내용" -> if (note.isEmpty() && h.value != title) add("내용 ${h.value.take(18)}")
            "자산" -> add(assetLabel(e.account))
            "메모", "비고" -> add("${h.field} \"${h.value.take(18)}\"")
            else -> if (h.value != title) add("${h.field} ${h.value.take(18)}") else add(h.field)
        }
    }.joinToString(" · ")
    val amountColor = when (e.kind) { Kind.EXPENSE -> c.pri; Kind.INCOME -> c.inc; else -> c.transfer }
    val sign = when (e.kind) { Kind.EXPENSE -> "-"; Kind.INCOME -> "+"; else -> "" }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 11.dp)
        .semantics { contentDescription = "${d.monthValue}월 ${d.dayOfMonth}일 $title $sign${num(e.amount)}원" }, verticalAlignment = Alignment.CenterVertically) {
        Text("${d.monthValue}.${d.dayOfMonth}", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(50.dp))
        Column(Modifier.weight(1f)) {
            Text(highlight(title, tokens, c), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        AmountWithNote(note, sign + num(e.amount), amountColor, Modifier.padding(start = 8.dp))
    }
}

/** 찾은 말을 코랄로 */
private fun highlight(text: String, tokens: List<String>, c: AppColors): AnnotatedString = buildAnnotatedString {
    val marks = BooleanArray(text.length)
    for (t in tokens) {
        var i = text.indexOf(t, ignoreCase = true)
        while (i >= 0 && t.isNotEmpty()) { for (k in i until i + t.length) marks[k] = true; i = text.indexOf(t, i + t.length, ignoreCase = true) }
    }
    var i = 0
    while (i < text.length) {
        val on = marks[i]; var j = i
        while (j < text.length && marks[j] == on) j++
        if (on) withStyle(SpanStyle(color = c.pri, fontWeight = FontWeight.ExtraBold)) { append(text.substring(i, j)) } else append(text.substring(i, j))
        i = j
    }
}

/** 입력 전: 최근 찾은 것 + 찾는 법 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Start(recent: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth()) {
        if (recent.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("최근 찾은 것", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClear).padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Text("지우기", color = c.mut, fontSize = 13.sp)
                }
            }
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { t ->
                    Row(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.card2), verticalAlignment = Alignment.CenterVertically) {
                        Text(t, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onPick(t) }.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp))
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onRemove(t) }.semantics { contentDescription = "$t 지우기" },
                            contentAlignment = Alignment.Center) { Icon(Icons.Close, c.mut, 14.dp) }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(16.dp)) {
            Text("이렇게 찾아보세요", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            listOf(
                "스타벅스" to "내용 · 지출처 · 메모 · 분류 · 자산 이름",
                "5600" to "금액 (반점 없이)",
                "10000~50000" to "금액 범위",
                "#회의" to "태그 · 메모",
            ).forEach { (ex, what) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(ex) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ex, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(132.dp))
                    Text(what, color = c.sub, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun AmountRangeDialog(min: Long, max: Long, onDismiss: () -> Unit, onSave: (Long, Long) -> Unit) {
    val c = LocalAppColors.current
    var lo by remember { mutableStateOf(if (min > 0) min.toString() else "") }
    var hi by remember { mutableStateOf(if (max > 0) max.toString() else "") }
    var editHi by remember { mutableStateOf(false) }
    kr.co.chagok.ui.common.BudSheet(onDismiss, "금액으로 좁히기", "한 칸만 써도 돼요") {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "이상", true to "이하").forEach { (h, label) ->
                val v = if (h) hi else lo
                val on = editHi == h
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(c.card2)
                    .then(if (on) Modifier.border(2.dp, c.pri, RoundedCornerShape(16.dp)) else Modifier)
                    .clickable { editHi = h }.semantics { contentDescription = "$label ${v.ifEmpty { "0" }}원" }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(label, color = c.sub, fontSize = 12.sp)
                    Text((v.toLongOrNull()?.let { num(it) } ?: "0") + "원", color = if (v.isEmpty()) c.mut else c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
        }
        if (min > 0 || max > 0) Text("범위 풀기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { onSave(0, 0) }.padding(6.dp))
        Spacer(Modifier.height(12.dp))
        kr.co.chagok.ui.common.NumberPad(c.pri, ops = false, doneLabel = "적용", onClose = null, onKey = { k ->
            val cur = if (editHi) hi else lo
            val next = when (k) { "C" -> ""; "⌫" -> cur.dropLast(1); else -> (cur + k).trimStart('0').take(12) }
            if (editHi) hi = next else lo = next
        }, onDone = {
            val a = lo.toLongOrNull() ?: 0; val b = hi.toLongOrNull() ?: 0
            if (a > 0 && b > 0 && a > b) onSave(b, a) else onSave(a, b)
        })
    }
}
