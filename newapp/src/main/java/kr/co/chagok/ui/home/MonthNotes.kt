package kr.co.chagok.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.NoteEntity
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.YearMonth

/** 월 메모 (시안 ④): 결산 · 달력 탭 아래. 기존 앱 메모도 그대로 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthNotes(vm: LedgerViewModel, month: YearMonth) {
    val c = LocalAppColors.current
    val all by vm.notes.collectAsStateWithLifecycle()
    val list = all.filter { it.month == month.toString() }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Note, c.ink, 18.dp)
            Text("${month.monthValue}월 메모", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 6.dp))
            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { editing = NoteEntity(0, month.toString(), "") }
                .semantics { contentDescription = "${month.monthValue}월 메모 쓰기" }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text("＋ 쓰기", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (list.isEmpty()) Text("이번 달 다짐 · 할 일 · 카드 혜택을 적어 두세요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp, end = 8.dp))
        list.forEachIndexed { i, n ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(end = 8.dp).height(1.dp).background(c.line))
            Text(n.body, color = c.ink, fontSize = 14.sp, lineHeight = 21.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { editing = n }
                    .semantics { contentDescription = "메모 ${n.body.take(30)}, 눌러서 고치기" }.padding(top = 10.dp, bottom = 10.dp, end = 8.dp))
        }
    }
    editing?.let { n ->
        var text by remember(n.id) { mutableStateOf(n.body) }
        ModalBottomSheet(onDismissRequest = { editing = null }, containerColor = c.card, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
                Text(if (n.id == 0L) "${month.monthValue}월 메모 쓰기" else "${month.monthValue}월 메모", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
                OutlinedTextField(text, { text = it.take(1000) }, Modifier.fillMaxWidth().heightIn(min = 140.dp).semantics { contentDescription = "메모 내용" },
                    placeholder = { Text("예) 자동차 보험 갱신 12/10, 견적 받아두기") },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.pri, cursorColor = c.pri))
                Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                    if (n.id != 0L) {
                        Box(Modifier.height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).clickable(role = Role.Button) { vm.deleteNote(n); editing = null }
                            .padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text("삭제", color = c.sub, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(8.dp))
                    }
                    Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (text.isBlank()) c.card2 else c.pri)
                        .clickable(enabled = text.isNotBlank(), role = Role.Button) { vm.saveNote(month, n.id, text); editing = null }, contentAlignment = Alignment.Center) {
                        Text("저장", color = if (text.isBlank()) c.mut else c.onPri, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
