package kr.co.chagok.ui.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.stateDescription
import kr.co.chagok.ui.recur.PlanCalc
import kr.co.chagok.ui.recur.Fixed
import kr.co.chagok.ui.recur.FixedState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.heading
import kr.co.chagok.data.Insights
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.YearMonth

/*
 * 분류 색: 늘 같은 순서 5가지 + 기타(회색). 색약에서도 이웃 색이 구분되는지 검사함
 * (dataviz validate_palette: 라이트·다크 모두 통과). 색만으로 구분하지 않게 이름 · % 를 늘 같이 씀.
 */
private val SERIES_LIGHT = listOf(Color(0xFF257DE0), Color(0xFFF47230), Color(0xFF00B894), Color(0xFFF2A600), Color(0xFFEE7FAC))
private val SERIES_DARK = listOf(Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888), Color(0xFFD28E05), Color(0xFFE24D8B))

/** 통계 탭 (시안 T-1 한 장 요약) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: LedgerViewModel, bottom: PaddingValues, onRecur: () -> Unit = {}, onEdit: (EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    val recur by vm.recur.collectAsStateWithLifecycle()
    val month = view.month
    val fixed = remember(recur, data.entries, month, vm.periods) { PlanCalc.fixed(recur, data.entries, vm.periods.start(month), vm.periods.end(month)) }
    val fixedBefore = remember(recur, data.entries, month, vm.periods) { PlanCalc.fixed(recur, data.entries, vm.periods.start(month.minusMonths(1)), vm.periods.end(month.minusMonths(1))) }
    var fixedOpen by remember { mutableStateOf(vm.settings.statsFixedOpen) }
    // 이번 달은 오늘까지 쓴 돈만 셈. 앞날짜로 미리 적은 건 '예정'으로 따로 (홈 · 달력과 같은 숫자, 0.50.0)
    val todayKey = LocalDate.now().toString()
    val nowEnd = vm.periods.end(vm.periods.period(LocalDate.now())).toString()
    val seen = remember(data.entries, todayKey, nowEnd) { data.entries.filter { !(it.date > todayKey && it.date <= nowEnd) } }
    val ahead = remember(data.entries, todayKey, nowEnd) { data.entries.filter { it.date > todayKey && it.date <= nowEnd }.sumOf { it.expenseAmount } }
    val now = remember(seen, month, vm.periods) { vm.inPeriod(seen, month) }
    val before = remember(seen, month, vm.periods) { vm.inPeriod(seen, month.minusMonths(1)) }
    val rows = remember(now) { StatsCalc.byRoot(now) }
    val prevRows = remember(before) { StatsCalc.byRoot(before).toMap() }
    val total = rows.sumOf { it.second }
    val prevTotal = prevRows.values.sum()
    val icons = remember(data.categories) { data.categories.filter { it.isRoot && !it.income }.associate { it.name to it.icon } }
    var open by remember { mutableStateOf<String?>(null) }
    var who by remember { mutableStateOf<String?>(null) } // 사람별 내역 창 (uid, "" = 그 외)
    val series = if (c.dark) SERIES_DARK else SERIES_LIGHT
    val other = if (c.dark) Color(0xFF80868F) else Color(0xFF9AA0AA)
    val top = StatsCalc.topWithOther(rows)
    var sameDay by remember { mutableStateOf(vm.settings.statsSameDay) }
    val cmp = remember(seen, month, vm.periods, sameDay) {
        Insights.compare(seen, month, { vm.periods.start(it) to vm.periods.end(it) }, StatsCalc::rootOf, LocalDate.now(), sameDay)
    }
    val colorOf = { i: Int, name: String -> if (name == StatsCalc.OTHER && i == top.lastIndex && rows.size > top.size) other else series.getOrElse(i) { other } }

    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = bottom.calculateBottomPadding() + 96.dp)) {
        item {
            Text("소비 분석", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 16.dp).semantics { heading() })
        }
        item { MonthHeader(vm, month) }
        // 지금 달 vs 이전 완료 달 평균 (명세 3.3). 기본은 달 전체, "같은 날짜까지"는 월 중간 비교
        item {
            val current = month == vm.periods.period(LocalDate.now())
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(16.dp)) {
                ModeTabs(sameDay, current) { sameDay = it; vm.settings.statsSameDay = it }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Min)) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(if (current) "이번 달 지출" else "${month.monthValue}월 지출", color = c.sub, fontSize = 13.sp)
                        Text(won(cmp.now), color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                        if (current && ahead > 0) Text("예정 ${num(ahead)}원 제외", color = c.mut, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                    }
                    Box(Modifier.padding(horizontal = 12.dp).width(1.dp).fillMaxHeight().background(c.line))
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(if (cmp.months > 0) "이전 ${cmp.months}개월 평균" else "이전 평균", color = c.sub, fontSize = 13.sp)
                        Text(if (cmp.months > 0) won(cmp.avg) else "기록 없음", color = if (cmp.months > 0) c.ink else c.mut, fontSize = 22.sp, fontWeight = FontWeight.Black,
                            maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (cmp.months > 0) {
                    val tone = when { cmp.diff > 0 -> c.pri; cmp.diff < 0 -> c.save; else -> c.sub }
                    val arrow = when { cmp.diff > 0 -> "↗ "; cmp.diff < 0 -> "↘ "; else -> "" }
                    val sign = when { cmp.diff > 0 -> "+"; cmp.diff < 0 -> "-"; else -> "" }
                    Text(arrow + Insights.pctLabel(cmp.pct, cmp.now > 0 && cmp.avg == 0L) + "  (" + sign + won(kotlin.math.abs(cmp.diff)) + ")", color = tone, fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center)
                    Text(cmp.used.let { u -> "${u.first().monthValue}월~${u.last().monthValue}월 " } + (cmp.sameDays?.let { "각 달 ${it}일째까지" } ?: "달 전체") + " 기준 · 기록 시작 전 달 제외 평균",
                        color = c.mut, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
                } else Text("비교할 지난 기록이 없어요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                val saved = StatsCalc.points(now)
                if (saved > 0) Text("포인트 · 할인으로 ${num(saved)}원 아꼈어요", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                if (total > 0L) ShareBar(top, colorOf)
            }
        }
        // 누가 썼나요 (0.50.0): 가족이 두 명 이상일 때만
        item { MemberCard(now) { who = it } }
        // 분류별 지출 비교: 지금(코랄)과 평균(회색) 막대를 같은 눈금으로
        if (cmp.rows.isNotEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("분류별 지출 비교", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).semantics { heading() })
                    Legend(c.pri, "이번 달"); Spacer(Modifier.width(10.dp)); Legend(c.compare, if (cmp.months > 0) "${cmp.months}개월 평균" else "평균")
                }
                val scale = cmp.rows.maxOf { maxOf(it.now, it.avg) }.coerceAtLeast(1)
                cmp.rows.forEach { r -> CompareRow(r, icons[r.name] ?: "", scale, cmp.months > 0) { open = r.name } }
            }
        }
        // 정기지출 (정기 일정에 등록한 지출만, 눌러서 펴고 접기)
        item {
            FixedCard(fixed, fixedBefore.total, icons, fixedOpen, onToggle = { fixedOpen = !fixedOpen; vm.settings.statsFixedOpen = fixedOpen }, onRecur = onRecur)
        }
        // 최근 6달
        item {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(16.dp)) {
                Text("최근 6달", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                val months = (5 downTo 0).map { month.minusMonths(it.toLong()) }
                val sums = months.map { m -> vm.inPeriod(seen, m).sumOf { it.expenseAmount } }
                MonthBars(months, sums, month) { vm.showMonth(it) }
            }
        }
    }

    who?.let { uid -> MemberSheet(uid, now, onDismiss = { who = null }, onEdit = { who = null; onEdit(it) }) }
    open?.let { root -> CategorySheet(root, icons[root] ?: "", now, before, onDismiss = { open = null }, onEdit = { open = null; onEdit(it) }) }
}

/** 정기지출 카드: 머리(이름 · 지난달 비교 · 펴기/접기)와 금액 · 막대는 늘 보이고, 항목 목록만 펴고 접음 */
@Composable
private fun FixedCard(fixed: Fixed, before: Long, icons: Map<String, String>, open: Boolean, onToggle: () -> Unit, onRecur: () -> Unit) {
    val c = LocalAppColors.current
    val purple = if (c.dark) Color(0xFF9B7BFF) else Color(0xFF7A5AF0)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c)) {
        val d = fixed.total - before
        val compare = when { fixed.items.isEmpty() -> ""; before == 0L -> "지난달 없음"; d > 0 -> "지난달보다 ${num(d)}원 많음"; d < 0 -> "지난달보다 ${num(-d)}원 적음"; else -> "지난달과 동일" }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                contentDescription = "정기지출 ${won(fixed.total)}, 완료 ${won(fixed.done)}, 예정 ${won(fixed.planned)}" + (if (compare.isNotEmpty()) ", $compare" else "")
                stateDescription = if (open) "펼침" else "접힘"
            }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("정기지출", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                if (compare.isNotEmpty()) Text(compare, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
                Box(Modifier.rotate(if (open) 270f else 90f)) { Icon(Icons.Chevron, c.mut, 16.dp) }
            }
            if (fixed.items.isEmpty()) {
                Text("정기지출이 없어요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            } else {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Text(won(fixed.total), color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("완료 ${num(fixed.done)} · 예정 ${num(fixed.planned)}", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
                }
                Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.card2)) {
                    if (fixed.total > 0) Box(Modifier.fillMaxWidth((fixed.done.toFloat() / fixed.total).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(purple))
                }
            }
        }
        AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp)) {
                fixed.items.forEach { it ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${it.date.dayOfMonth}", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text("일", color = c.mut, fontSize = 11.sp)
                        }
                        Box(Modifier.padding(start = 8.dp)) { CategoryBadge(it.category.substringBefore(" › "), icons[it.category.substringBefore(" › ")] ?: "", Kind.EXPENSE, 34.dp) }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(it.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (it.category.isNotEmpty()) Text(it.category, color = c.mut, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                        }
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                            Text((if (it.approx) "약 " else "") + num(it.amount), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            val (label, bg, fg) = when (it.state) {
                                FixedState.DONE -> Triple("완료", c.incSoft, c.incInk)
                                FixedState.CONFIRM -> Triple("확인 필요", c.priSoft, c.priInk)
                                FixedState.PLANNED -> Triple("예정", c.card2, c.sub)
                            }
                            Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(7.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onRecur).padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("정기 일정 관리", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp)); Icon(Icons.Chevron, c.mut, 14.dp)
                }
            }
        }
    }
}

/** 달 이동 (가계부 위쪽과 같은 모양: 올해면 "12월", 다른 해면 "2025년 12월") */
@Composable
private fun MonthHeader(vm: LedgerViewModel, month: YearMonth) {
    val c = LocalAppColors.current
    val label = if (month.year == LocalDate.now().year) "${month.monthValue}월" else "${month.year}년 ${month.monthValue}월"
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 8.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { vm.moveMonth(-1) }.semantics { contentDescription = "이전 달" }, contentAlignment = Alignment.Center) { Icon(Icons.Left, c.sub, 20.dp) }
        Text(label, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { vm.moveMonth(1) }.semantics { contentDescription = "다음 달" }, contentAlignment = Alignment.Center) { Icon(Icons.Right, c.sub, 20.dp) }
        Spacer(Modifier.weight(1f))
        if (month != vm.periods.period(LocalDate.now())) Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.card).clickable(role = Role.Button) { vm.goToday() }.padding(horizontal = 13.dp),
            contentAlignment = Alignment.Center) { Text("이번 달", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

/** 분류 비율 막대 (칸 사이 2dp 틈) + 이름 · % 범례 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareBar(top: List<Pair<String, Long>>, colorOf: (Int, String) -> Color) {
    val c = LocalAppColors.current
    val pct = StatsCalc.percents(top.map { it.second })
    val total = top.sumOf { it.second }.toFloat()
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).semantics {
        contentDescription = "분류 비율 " + top.mapIndexed { i, (n, _) -> "$n ${pct[i]}%" }.joinToString(", ")
    }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        top.forEachIndexed { i, (name, v) -> Box(Modifier.weight(maxOf(v / total, 0.004f)).fillMaxHeight().background(colorOf(i, name))) }
    }
    FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top.forEachIndexed { i, (name, _) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(colorOf(i, name)))
                Text(name, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 5.dp))
                Text(" ${pct[i]}%", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/** 달 전체 / 같은 날짜까지 */
@Composable
private fun ModeTabs(sameDay: Boolean, current: Boolean, onPick: (Boolean) -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card2).padding(3.dp)) {
        listOf(false to "달 전체 비교", true to (if (current) "오늘 날짜까지 비교" else "같은 날짜까지 비교")).forEach { (v, label) ->
            val on = v == sameDay
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).background(if (on) c.pri else Color.Transparent)
                .clickable(role = Role.Tab) { onPick(v) }.semantics { contentDescription = label + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                Text(label, color = if (on) c.onPri else c.sub, fontSize = 13.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    val c = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, color = c.sub, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

/** 분류 한 줄: 아이콘 · 이름 | 지금 막대 + 금액 / 평균 막대 + 금액 | 증감 (+는 코랄, -는 민트, 늘 부호) */
@Composable
private fun CompareRow(r: Insights.Row, icon: String, scale: Long, hasAvg: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val label = if (!hasAvg) "비교 없음" else Insights.pctLabel(r.pct, r.isNew)
    val tone = when { !hasAvg -> c.sub; r.isNew || r.diff > 0 -> c.pri; r.diff < 0 -> c.save; else -> c.sub }
    val arrow = when { !hasAvg || r.isNew -> ""; r.diff > 0 -> " ↑"; r.diff < 0 -> " ↓"; else -> "" }
    val diffText = when { !hasAvg -> ""; r.diff > 0 -> ", 평균보다 ${won(r.diff)} 많음"; r.diff < 0 -> ", 평균보다 ${won(-r.diff)} 적음"; else -> ", 평균과 같음" }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp)
        .semantics { contentDescription = "${r.name} 이번 달 ${won(r.now)}" + (if (hasAvg) ", 평균 ${won(r.avg)}, $label" else "") + diffText + ", 눌러서 자세히" },
        verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(r.name, icon, if (r.name == StatsCalc.FEE) Kind.TRANSFER else Kind.EXPENSE, 34.dp)
        Text(r.name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp,
            modifier = Modifier.width(72.dp).padding(start = 8.dp))
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Bar(r.now, scale, c.pri, c.ink)
            if (hasAvg) Bar(r.avg, scale, c.compare, c.sub, Modifier.padding(top = 5.dp))
        }
        Box(Modifier.padding(start = 8.dp).widthIn(min = 70.dp).clip(RoundedCornerShape(10.dp)).background(if (tone == c.sub) c.card2 else tone.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
            Text(label + arrow, color = tone, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

@Composable
private fun Bar(v: Long, scale: Long, color: Color, ink: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(10.dp)) {
            if (v > 0) Box(Modifier.fillMaxWidth((v.toFloat() / scale).coerceIn(0.03f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(color))
        }
        Text(num(v), color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(66.dp).padding(start = 4.dp))
    }
}

/** 이름 · 막대 · 금액 한 줄 (막대는 가장 큰 분류 기준) */
@Composable
private fun MeterRow(name: String, icon: String, amount: Long, max: Long, pct: Int, change: Int?, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val changeText = when { change == null -> "지난달 없음"; change > 0 -> "지난달 +$change%"; else -> "지난달 $change%" }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 9.dp)
        .semantics { contentDescription = "$name ${won(amount)}, $pct%, $changeText, 눌러서 자세히" }, verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(name, icon, if (name == StatsCalc.FEE) Kind.TRANSFER else Kind.EXPENSE, 38.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(won(amount), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.card2)) {
                    Box(Modifier.fillMaxWidth((amount.toFloat() / max).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(c.pri))
                }
                Text("$pct% · $changeText", color = c.sub, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** 최근 6달 막대: 고른 달은 진하게 + 금액, 누르면 그 달로 */
@Composable
private fun MonthBars(months: List<YearMonth>, sums: List<Long>, selected: YearMonth, onPick: (YearMonth) -> Unit) {
    val c = LocalAppColors.current
    val max = (sums.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(170.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        months.forEachIndexed { i, m ->
            val on = m == selected
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onPick(m) }
                .semantics { contentDescription = "${m.monthValue}월 ${won(sums[i])}" + if (on) ", 보고 있는 달" else "" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                if (on) Text(short(sums[i]), color = c.ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
                Box(Modifier.fillMaxWidth(0.7f).height((140f * (sums[i].toFloat() / max)).coerceAtLeast(2f).dp)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(c.pri).alpha(if (on) 1f else 0.35f))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        months.forEach { m ->
            val on = m == selected
            Text("${m.monthValue}월", color = if (on) c.ink else c.sub, fontSize = 11.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
}

private fun short(v: Long): String = when {
    v >= 100_000_000 -> String.format(java.util.Locale.US, "%.1f억", v / 1e8).replace(".0억", "억")
    v >= 10_000 -> "${v / 10_000}만"
    else -> num(v)
}

/** 분류를 누르면: 하위 분류별 + 이 달 내역 */
/** 누가 썼나요 (0.50.0): 이번 달 사람별 지출 막대 한 줄 + 사람마다 한 줄. 줄을 누르면 그 사람 내역 */
@Composable
private fun MemberCard(now: List<EntryEntity>, onOpen: (String) -> Unit) {
    val c = LocalAppColors.current
    val authors = kr.co.chagok.ui.common.LocalAuthors.current
    if (authors.size < 2) return
    val me = kr.co.chagok.ui.common.LocalOwnership.current.me
    val rows = remember(now, authors) { Insights.byMember(now, authors.keys.toList()) }
    val total = rows.sumOf { it.second }
    if (total <= 0) return
    val pct = StatsCalc.percents(rows.map { it.second })
    val other = if (c.dark) Color(0xFF80868F) else Color(0xFF9AA0AA)
    val nameOf = { uid: String -> if (uid.isEmpty()) "그 외" else (authors[uid]?.name?.ifBlank { null } ?: "이름 없음") + if (uid == me) " (나)" else "" }
    val colorOf = { uid: String -> authors[uid]?.color ?: other }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(16.dp)) {
        Text("구성원별 지출", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).semantics {
            contentDescription = "사람별 지출 " + rows.mapIndexed { i, (uid, _) -> "${nameOf(uid)} ${pct[i]}%" }.joinToString(", ")
        }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEach { (uid, v) -> Box(Modifier.weight(maxOf(v.toFloat() / total, 0.004f)).fillMaxHeight().background(colorOf(uid))) }
        }
        rows.forEachIndexed { i, (uid, v) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(uid) }.padding(vertical = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = "${nameOf(uid)} ${won(v)}, ${pct[i]}%, 눌러서 내역 보기" }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(colorOf(uid)), contentAlignment = Alignment.Center) {
                    Text(if (uid.isEmpty()) "?" else authors[uid]?.letter ?: "?", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(nameOf(uid), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
                Text(" · ${pct[i]}%", color = c.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(won(v), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberSheet(uid: String, now: List<EntryEntity>, onDismiss: () -> Unit, onEdit: (EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val authors = kr.co.chagok.ui.common.LocalAuthors.current
    val name = if (uid.isEmpty()) "그 외" else authors[uid]?.name?.ifBlank { null } ?: "이름 없음"
    val list = now.filter { it.expenseAmount > 0 && if (uid.isEmpty()) it.createdBy !in authors else it.createdBy == uid }
        .sortedWith(compareByDescending<EntryEntity> { it.date }.thenByDescending { it.id })
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text(won(list.sumOf { it.expenseAmount }), color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
            }
            Text("내역 ${list.size}건", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            list.forEach { e ->
                val d = LocalDate.parse(e.date)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onEdit(e) }.padding(vertical = 10.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${d.monthValue}.${d.dayOfMonth}", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        Text(kr.co.chagok.ui.common.rowTitle(e, e.subCategory.ifBlank { if (e.kind == Kind.TRANSFER) "이체 수수료" else e.category.ifBlank { "내역" } }),
                            color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (e.category.isNotBlank()) Text(e.category, color = c.sub, fontSize = 12.sp)
                    }
                    kr.co.chagok.ui.common.AmountWithNote(kr.co.chagok.ui.common.rowNote(e), "-" + num(e.expenseAmount), c.pri, Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(root: String, icon: String, now: List<EntryEntity>, before: List<EntryEntity>, onDismiss: () -> Unit, onEdit: (EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val subs = StatsCalc.bySub(now, root)
    val total = subs.sumOf { it.second }
    val prev = StatsCalc.byRoot(before).toMap()[root] ?: 0
    val list = now.filter { it.expenseAmount > 0 && StatsCalc.rootOf(it) == root }.sortedWith(compareByDescending<EntryEntity> { it.date }.thenByDescending { it.id })
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(root, icon, if (root == StatsCalc.FEE) Kind.TRANSFER else Kind.EXPENSE, 44.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(root, color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    val ch = StatsCalc.change(total, prev)
                    Text(if (ch == null) "지난달엔 없었어요" else if (ch >= 0) "지난달 ${won(prev)}보다 $ch% 늘었어요" else "지난달 ${won(prev)}보다 ${-ch}% 줄었어요", color = c.sub, fontSize = 12.sp)
                }
                Text(won(total), color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
            }
            if (subs.size > 1) {
                Text("하위 분류", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                val max = subs.first().second
                val pct = StatsCalc.percents(subs.map { it.second })
                subs.forEachIndexed { i, (name, v) ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
                        Row { Text(name, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text("${num(v)}원 · ${pct[i]}%", color = c.sub, fontSize = 13.sp) }
                        Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.card2)) {
                            Box(Modifier.fillMaxWidth((v.toFloat() / max).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(c.pri))
                        }
                    }
                }
            }
            Text("내역 ${list.size}건", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            list.forEach { e ->
                val d = LocalDate.parse(e.date)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onEdit(e) }.padding(vertical = 10.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${d.monthValue}.${d.dayOfMonth}", color = c.sub, fontSize = 13.sp, modifier = Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        Text(kr.co.chagok.ui.common.rowTitle(e, e.subCategory.ifBlank { if (e.kind == Kind.TRANSFER) "이체 수수료" else root }), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (e.subCategory.isNotBlank()) Text(e.subCategory, color = c.sub, fontSize = 12.sp)
                    }
                    kr.co.chagok.ui.common.AmountWithNote(kr.co.chagok.ui.common.rowNote(e), "-" + num(e.expenseAmount), c.pri, Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
