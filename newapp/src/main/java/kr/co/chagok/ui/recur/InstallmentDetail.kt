package kr.co.chagok.ui.recur

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.assetLabel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

/** 할부 자세히 (시안 공통 C) */
@Composable
fun InstallmentDetail(vm: LedgerViewModel, installmentId: Long, onClose: () -> Unit, onEdit: (EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val r by vm.recur.collectAsStateWithLifecycle()
    val data by vm.data.collectAsStateWithLifecycle()
    val i = r.installments.firstOrNull { it.id == installmentId }
    var ask by remember { mutableStateOf("") } // payoff | delete
    BackHandler(onBack = onClose)
    if (i == null) { onClose(); return }
    val parts = r.parts.filter { it.installmentId == i.id }.associateBy { it.number }
    val done = parts.size
    val remaining = PlanCalc.remaining(i, r)
    val start = LocalDate.parse(i.startDate)
    val nextNumber = (1..i.months).firstOrNull { it !in parts }
    val icon = data.categories.firstOrNull { it.isRoot && !it.income && it.name == i.category.substringBefore(" › ") }?.icon ?: ""

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onClose)
            Text("${i.name} 할부", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 2.dp))
            IconButton(Icons.Trash, "할부 삭제", { ask = "delete" }, tint = c.sub)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).card(c).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryBadge(i.category.substringBefore(" › "), icon, Kind.EXPENSE, 44.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("${num(i.total)}원 · ${i.months}개월 · ${assetLabel(i.account)}", color = c.sub, fontSize = 13.sp)
                            Text(if (i.closed) "끝난 할부" else "남은 ${won(remaining)}", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.card2)) {
                            Box(Modifier.fillMaxWidth((done.toFloat() / i.months).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(c.pri))
                        }
                        Text("$done/${i.months}회", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            item { Text("회차", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, top = 16.dp, bottom = 4.dp)) }
            items((1..i.months).toList(), key = { it }) { n ->
                val part = parts[n]
                val entry = part?.entryId?.takeIf { it > 0 }?.let { id -> data.entries.firstOrNull { it.id == id } }
                val d = Recur.partDate(start, n)
                val (label, bg, fg) = when {
                    part != null -> Triple("입력됨", c.incSoft, c.incInk)
                    i.closed -> Triple("안 함", c.card2, c.mut)
                    n == nextNumber -> Triple("다음 차례", c.priSoft, c.priInk)
                    else -> Triple("예정", c.card2, c.sub)
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).card(c, 16.dp).clickable(enabled = entry != null) { entry?.let(onEdit) }
                    .padding(horizontal = 14.dp, vertical = 12.dp).semantics { contentDescription = "${n}회 ${d.year}년 ${d.monthValue}월 ${d.dayOfMonth}일 ${won(Recur.partAmount(i.total, i.months, n))}, $label" },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${n}회", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                    Text("${d.year}.${d.monthValue}.${d.dayOfMonth}", color = c.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(num(entry?.amount ?: Recur.partAmount(i.total, i.months, n)), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 10.dp))
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) { Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
            item {
                Text("입력된 회차를 누르면 그 내역을 고칠 수 있어요 (그 회차에만 반영)", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp))
                if (!i.closed && remaining > 0) Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.ink)
                    .clickable(role = Role.Button) { ask = "payoff" }, contentAlignment = Alignment.Center) {
                    Text("남은 ${num(remaining)}원 한 번에 정리", color = c.bg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
    when (ask) {
        "payoff" -> AlertDialog(onDismissRequest = { ask = "" }, title = { Text("남은 금액을 한 번에 정리할까요?") },
            text = { Text("오늘 날짜로 ${won(remaining)} 내역을 하나 넣고, 앞으로 회차는 더 들어가지 않아요.") },
            confirmButton = { TextButton({ vm.payOffInstallment(i, remaining); ask = "" }) { Text("정리하기", color = c.pri) } },
            dismissButton = { TextButton({ ask = "" }) { Text("취소") } })
        "delete" -> AlertDialog(onDismissRequest = { ask = "" }, title = { Text("${i.name} 할부") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• 멈추기: 앞으로 회차만 안 들어가요. 입력된 ${done}회 내역은 그대로", fontSize = 14.sp)
                    Text("• 내역까지 삭제: 할부와 입력된 회차 내역을 모두 지워요 (되돌릴 수 없음)", fontSize = 14.sp, color = c.pri)
                }
            },
            confirmButton = { TextButton({ vm.stopInstallment(i); ask = "" }) { Text("멈추기", color = c.pri) } },
            dismissButton = { Row { TextButton({ vm.deleteInstallment(i, true); ask = ""; onClose() }) { Text("내역까지 삭제") }; TextButton({ ask = "" }) { Text("취소") } } })
    }
}
