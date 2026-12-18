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
import kr.co.chagok.data.EntryEntity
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
 * 정기지출 회차 창 (0.46.0): 홈 '지출 예정' 줄을 누르면.
 * 맞을 만한 알림과 연결 · 이대로 입력 · 금액 고치기(입력 화면) · 이번 달 건너뛰기. 웹 OccurrenceSheet 와 같은 구성
 * 0.48.0: 정기·할부 일정 줄에서도 열림. 이미 적은 내역과 연결 · 입력된 회차는 연결 풀기 · 건너뛴 회차는 건너뛰기 취소
 */
@Composable
fun OccurrenceSheet(
    vm: LedgerViewModel, s: ScheduleEntity, date: LocalDate,
    onLinked: (String) -> Unit, onEdit: () -> Unit, onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    val pending by vm.pendingInbox.collectAsStateWithLifecycle()
    val d by vm.data.collectAsStateWithLifecycle()
    val r by vm.recur.collectAsStateWithLifecycle()
    val cands = remember(pending, s, date) { vm.occurrenceCandidates(s, date.toString(), pending) }
    val written = remember(d.entries, r.runs, r.parts, s, date) { vm.entryCandidates(s, date.toString(), d, r) }
    val run = r.runs.firstOrNull { it.scheduleId == s.id && it.date == date.toString() }
    val linked = run?.entryId?.takeIf { it > 0 }?.let { id -> d.entries.firstOrNull { it.id == id } }
    val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
    val when_ = when { days < 0 -> "${-days}일 지남"; days == 0L -> "오늘"; else -> "D-$days" }
    val who = kr.co.chagok.ui.common.LocalOwnership.current.scheduleOwner(s)
    val state = when { run == null || run.entryId == 0L -> null; run.entryId < 0 -> "건너뜀"; else -> "입력됨" }
    val sub = listOf("${date.monthValue}월 ${date.dayOfMonth}일 ($when_)", num(s.amount) + "원", s.account.takeIf { it.isNotBlank() && it != "미지정" }, who, state)
        .filterNotNull().joinToString(" · ")
    BudSheet(onDismiss, s.name, sub) {
        if (run != null && run.entryId > 0) {
            Label("연결된 내역")
            if (linked != null) EntryRow(linked, null, "연결 풀기", primary = false) { vm.unlinkRun(s, date.toString(), linked.id) { onLinked("연결을 풀었어요") } }
            else {
                Text("연결된 내역을 찾지 못했어요", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                SheetTextButton("다시 확인 대기로") { vm.unlinkRun(s, date.toString(), 0) { onLinked("확인 대기로 바꿨어요") } }
            }
        } else {
        if (written.isNotEmpty()) Label("기존 내역")
        written.take(3).forEach { cand ->
            EntryRow(cand.item, cand.why, "연결", primary = true) { vm.linkEntry(s, date.toString(), cand.item) { onLinked("기존 내역과 연결했어요") } }
        }
        Label("맞을 만한 알림")
        if (cands.isEmpty()) Text("앞뒤 7일 안에 맞을 만한 알림이 없어요", color = c.mut, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
        cands.take(4).forEach { cand ->
            CandRow(cand.item, cand.why) {
                vm.linkOccurrence(cand.item, s, date.toString()) { ok -> onLinked(if (ok) "알림과 연결했어요" else "이미 처리한 알림이에요") }
            }
        }
        val past = remember(r.runs, d.entries, s, date) { pastAmounts(s, date, r.runs, d.entries) }
        if (past.isNotEmpty()) {
            Label("최근 ${past.size}회 금액")
            past.forEach { (pd, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("${pd.monthValue}월", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(num(v) + "원", color = c.ink, fontSize = 14.sp)
                }
            }
        }
        SheetButtons("이대로 입력", onConfirm = { vm.enterOccurrence(s, date.toString()) { onLinked("${num(s.amount)}원을 입력했어요") } },
            onCancel = onEdit, cancel = "금액 수정")
        if (run != null && run.entryId < 0) SheetTextButton("건너뛰기 취소") { vm.unskipRun(s, date.toString()) { onLinked("건너뛰기를 취소했어요") } }
        else {
            val skip = "이번 회차 건너뛰기"
            SheetTextButton(skip) { vm.skipOccurrence(s, date.toString()); onLinked("이번 회차를 건너뛰었어요") }
        }
        }
    }
}

@Composable
private fun Label(t: String) {
    Text(t, color = LocalAppColors.current.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
}

private val WEEK = listOf("월", "화", "수", "목", "금", "토", "일")
/** 12.10. 목 */
private fun shortDay(date: String) = runCatching { LocalDate.parse(date) }.getOrNull()?.let { "${it.monthValue}.${it.dayOfMonth}. ${WEEK[it.dayOfWeek.value - 1]}" } ?: date

/** 이미 적은 내역 한 줄 ('내역' 표시 · 날짜 · 이름 · 금액 · 이유) */
@Composable
private fun EntryRow(e: EntryEntity, why: String?, action: String, primary: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val title = e.note.ifBlank { e.counterparty.ifBlank { e.category.substringAfterLast(" › ").ifBlank { "내역" } } }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("내역", color = c.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.card).padding(horizontal = 6.dp, vertical = 2.dp))
                Text(shortDay(e.date), color = c.mut, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
            }
            Text("$title · ${num(e.amount)}원", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            if (why != null) Text(why, color = c.sub, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Text(action, color = if (primary) c.onPri else c.sub, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(if (primary) c.pri else c.card).clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (primary) "이 내역과 연결" else "이 내역과 $action" }.padding(horizontal = 16.dp, vertical = 10.dp))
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

/** 이 일정의 지난 회차 금액 (date 이전, 최근 3회, 오래된 것부터). 입력 화면 · 회차 창에서 보여 줌 */
fun pastAmounts(s: ScheduleEntity, date: LocalDate, runs: List<kr.co.chagok.data.ScheduleRunEntity>, entries: List<EntryEntity>): List<Pair<LocalDate, Long>> {
    val byId = entries.associateBy { it.id }
    val key = date.toString()
    return runs.filter { it.scheduleId == s.id && it.entryId > 0 && it.date < key }
        .sortedByDescending { it.date }
        .mapNotNull { r -> byId[r.entryId]?.let { e -> runCatching { LocalDate.parse(r.date) }.getOrNull()?.let { it to e.amount } } }
        .take(3).reversed()
}
