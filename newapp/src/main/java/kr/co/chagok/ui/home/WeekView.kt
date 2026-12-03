package kr.co.chagok.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Periods
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

data class WeekDay(val date: LocalDate, val expense: Long, val income: Long)

data class WeekStats(val start: LocalDate, val days: List<WeekDay>, val lastExpense: Long) {
    val end: LocalDate get() = start.plusDays(6)
    val expense: Long get() = days.sumOf { it.expense }
    val income: Long get() = days.sumOf { it.income }
    val max: Long get() = days.maxOf { it.expense }
    /** 하루 평균 (이번 주면 오늘까지 지난 날로 나눔) */
    fun average(today: LocalDate): Long {
        val n = when { today.isBefore(start) -> 0; today.isAfter(end) -> 7; else -> (today.toEpochDay() - start.toEpochDay() + 1).toInt() }
        return if (n == 0) 0 else expense / n
    }
}

/** 주간 보기 계산 (시안 ⑤) */
object WeekCalc {
    fun stats(entries: List<EntryEntity>, p: Periods, any: LocalDate): WeekStats {
        val start = p.weekStartOf(any)
        val from = start.minusDays(7).toString(); val to = start.plusDays(6).toString()
        val byDay = entries.filter { it.date in from..to }.groupBy { it.date }
        val days = (0L until 7L).map { i ->
            val d = start.plusDays(i)
            val l = byDay[d.toString()].orEmpty()
            WeekDay(d, l.sumOf { it.expenseAmount }, l.sumOf { it.incomeAmount })
        }
        val last = (1L..7L).sumOf { i -> byDay[start.minusDays(i).toString()].orEmpty().sumOf { it.expenseAmount } }
        return WeekStats(start, days, last)
    }

    /** "12월 1주": 주 가운데 날이 속한 달 · 그 달 몇째 주 */
    fun label(start: LocalDate): String {
        val mid = start.plusDays(3)
        return "${mid.monthValue}월 ${(mid.dayOfMonth - 1) / 7 + 1}주"
    }

    fun range(s: WeekStats): String = "${s.start.monthValue}.${s.start.dayOfMonth} ~ ${s.end.monthValue}.${s.end.dayOfMonth}"

    /** 지난주와 비교 문구 */
    fun compare(s: WeekStats): String = when {
        s.lastExpense == 0L && s.expense == 0L -> "지난주도 지출 없음"
        s.lastExpense == 0L -> "지난주는 지출 없음"
        s.expense == s.lastExpense -> "지난주와 같아요"
        s.expense < s.lastExpense -> "지난주보다 ${num(s.lastExpense - s.expense)}원 덜 썼어요"
        else -> "지난주보다 ${num(s.expense - s.lastExpense)}원 더 썼어요"
    }
}

/** 달력 탭 위 "달력 | 주간" 고르기 */
@Composable
fun CalendarModeToggle(week: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Row(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.card).padding(3.dp)) {
            listOf(false to "달력", true to "주간").forEach { (w, label) ->
                val on = w == week
                Box(Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.ink else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onChange(w) }.padding(horizontal = 14.dp)
                    .semantics { contentDescription = "$label 보기" + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.bg else c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** 주간 보기 카드: 한 주 막대 · 합계 · 지난주와 비교. 막대를 누르면 그날 내역 */
@Composable
fun WeekCard(vm: LedgerViewModel, all: List<EntryEntity>, selected: LocalDate, today: LocalDate = LocalDate.now()) {
    val c = LocalAppColors.current
    val p = vm.periods
    val s = remember(all, selected, p) { WeekCalc.stats(all, p, selected) }
    val names = listOf("일", "월", "화", "수", "목", "금", "토")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { vm.select(selected.minusDays(7)) }
                .semantics { contentDescription = "지난주" }, contentAlignment = Alignment.Center) { Icon(Icons.Left, c.ink, 19.dp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(WeekCalc.label(s.start), color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(WeekCalc.range(s), color = c.mut, fontSize = 11.sp)
            }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { vm.select(selected.plusDays(7)) }
                .semantics { contentDescription = "다음 주" }, contentAlignment = Alignment.Center) { Icon(Icons.Right, c.ink, 19.dp) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("이번 주 지출", color = c.sub, fontSize = 12.sp)
                Text(won(s.expense), color = c.pri, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (s.income > 0) Text("수입 +${num(s.income)}", color = c.inc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val avg = s.average(today)
                if (avg > 0) Text("하루 평균 ${num(avg)}", color = c.sub, fontSize = 12.sp)
            }
        }
        val better = s.expense <= s.lastExpense
        Text(WeekCalc.compare(s), color = if (s.lastExpense == 0L) c.sub else if (better) c.inc else c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 12.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            s.days.forEach { d ->
                val sel = d.date == selected
                val dow = d.date.dayOfWeek.value % 7
                val frac = if (s.max > 0) d.expense.toFloat() / s.max else 0f
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) c.priSoft else Color.Transparent)
                    .clickable(role = Role.Button) { vm.select(d.date) }.padding(vertical = 6.dp)
                    .semantics { contentDescription = "${d.date.monthValue}월 ${d.date.dayOfMonth}일 " + (if (d.expense > 0) "지출 ${won(d.expense)}" else "지출 없음") },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (d.expense > 0) shortWon(d.expense) else "", color = if (sel) c.priInk else c.sub, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
                    Box(Modifier.padding(top = 4.dp).height(76.dp).width(18.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().height(if (d.expense > 0) (76 * frac).coerceAtLeast(4f).dp else 3.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (d.expense == 0L) c.line else if (sel) c.pri else c.pri.copy(alpha = 0.38f)))
                    }
                    Text(names[dow], color = when (dow) { 0 -> c.sunday; 6 -> c.saturday; else -> c.sub }, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    Box(Modifier.padding(top = 2.dp).size(24.dp).clip(CircleShape).background(if (sel) c.pri else Color.Transparent), contentAlignment = Alignment.Center) {
                        Text("${d.date.dayOfMonth}", color = if (sel) c.onPri else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.padding(top = 2.dp).size(4.dp).clip(CircleShape).background(if (d.date == today) c.pri else Color.Transparent))
                }
            }
        }
    }
}

/** 막대 위 짧은 금액: 12,000 → 1.2만 · 950 → 950 */
internal fun shortWon(v: Long): String = when {
    v >= 100_000_000 -> String.format(java.util.Locale.US, "%.1f억", v / 100_000_000.0).replace(".0억", "억")
    v >= 10_000 -> String.format(java.util.Locale.US, "%.1f만", v / 10_000.0).replace(".0만", "만")
    else -> num(v)
}
