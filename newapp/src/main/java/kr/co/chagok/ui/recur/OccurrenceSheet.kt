package kr.co.chagok.ui.recur

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import kr.co.chagok.data.Freq
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.NotificationParser
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.BudSheet
import kr.co.chagok.ui.common.SheetButtons
import kr.co.chagok.ui.common.SheetTextButton
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.inbox.AppPill
import kr.co.chagok.ui.inbox.whenLabel
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 정기지출 회차 창 (0.46.0): 홈의 '다가오는 정기지출' 줄을 누르면.
 * 맞을 만한 알림과 연결 · 이대로 입력 · 금액 고치기(입력 화면) · 이번 달 건너뛰기. 웹 OccurrenceSheet 와 같은 구성
 */
@Composable
fun OccurrenceSheet(
    vm: LedgerViewModel, s: ScheduleEntity, date: LocalDate,
    onLinked: (String) -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    val pending by vm.pendingInbox.collectAsStateWithLifecycle()
    val cands = remember(pending, s, date) { vm.occurrenceCandidates(s, date.toString(), pending) }
    val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
    val when_ = when { days < 0 -> "${-days}일 지남"; days == 0L -> "오늘"; else -> "D-$days" }
    val who = kr.co.chagok.ui.common.LocalOwnership.current.scheduleOwner(s)
    val sub = listOf("${date.monthValue}월 ${date.dayOfMonth}일 ($when_)", num(s.amount) + "원", s.account.takeIf { it.isNotBlank() && it != "미지정" }, who)
        .filterNotNull().joinToString(" · ")
    BudSheet(onDismiss, s.name, sub) {
        Text("맞을 만한 알림", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
        if (cands.isEmpty()) Text("앞뒤 7일 안에 맞을 만한 알림이 없어요", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
        cands.take(4).forEach { cand ->
            CandRow(cand.item, cand.why) {
                vm.linkOccurrence(cand.item, s, date.toString()) { ok -> onLinked(if (ok) "알림과 연결했어요" else "이미 처리한 알림이에요") }
            }
        }
        SheetButtons("이대로 입력", onConfirm = { vm.enterOccurrence(s, date.toString()) { onLinked("${num(s.amount)}원을 입력했어요") } },
            onCancel = onEdit, cancel = "금액 고치기")
        val skip = if (s.freq == Freq.MONTHLY) "이번 달 건너뛰기" else "이번 회차 건너뛰기"
        SheetTextButton(skip) { vm.skipOccurrence(s, date.toString()); onLinked("이번에는 건너뛰어요") }
    }
}

@Composable
private fun CandRow(item: InboxEntity, why: String, onLink: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppPill(item)
                Text(whenLabel(item.postedAt), color = c.mut, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
            }
            Text(item.party.ifBlank { NotificationParser.label(item.kind) } + " · ${num(item.amount)}원", color = c.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            Text(why, color = c.sub, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Text("연결", color = c.onPri, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(c.pri).clickable(role = Role.Button, onClick = onLink)
                .semantics { contentDescription = "이 알림과 연결" }.padding(horizontal = 16.dp, vertical = 10.dp))
    }
}
