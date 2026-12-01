package kr.co.chagok.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 날짜 고르기. 한 번 누르면 선택(코랄 원), 같은 날을 한 번 더 누르면 확정하고 닫힘.
 * 일요일 빨강 · 토요일 파랑, 한 주 시작 요일은 설정을 따름.
 */
@Composable
fun DayPickerDialog(initial: LocalDate, weekStart: Int, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val c = LocalAppColors.current
    var selected by remember { mutableStateOf(initial) }
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    val today = LocalDate.now()
    val names = listOf("일", "월", "화", "수", "목", "금", "토")
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.card).padding(bottom = 18.dp)) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 14.dp)) {
                Text("${selected.year}년", color = c.sub, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(selected.format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)), color = c.ink, fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 2.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${month.year}년 ${month.monthValue}월", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(Icons.Left, "이전 달", { month = month.minusMonths(1) }, tint = c.sub)
                IconButton(Icons.Right, "다음 달", { month = month.plusMonths(1) }, tint = c.sub)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                for (i in 0 until 7) {
                    val d = (weekStart + i) % 7
                    Text(names[d], Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = when (d) { 0 -> c.sunday; 6 -> c.saturday; else -> c.sub })
                }
            }
            val first = month.atDay(1)
            val offset = ((first.dayOfWeek.value % 7) - weekStart + 7) % 7
            val cells = offset + month.lengthOfMonth()
            val weeks = (cells + 6) / 7
            for (w in 0 until weeks) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    for (i in 0 until 7) {
                        val n = w * 7 + i - offset + 1
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                            if (n in 1..month.lengthOfMonth()) {
                                val day = month.atDay(n)
                                val dow = day.dayOfWeek.value % 7
                                val isSel = day == selected
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape)
                                        .background(if (isSel) c.pri else Color.Transparent)
                                        .clickable { if (isSel) onPick(day) else selected = day }
                                        .semantics { contentDescription = "${day.monthValue}월 ${day.dayOfMonth}일" + if (isSel) ", 선택됨, 한 번 더 누르면 확정" else "" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(n.toString(), fontSize = 16.sp,
                                        fontWeight = if (isSel || day == today) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = when { isSel -> c.onPri; dow == 0 -> c.sunday; dow == 6 -> c.saturday; else -> c.ink })
                                    if (!isSel && day == today) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp).clip(CircleShape).background(c.pri))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("고른 날짜를 한 번 더 누르면 선택돼요", color = c.mut, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
