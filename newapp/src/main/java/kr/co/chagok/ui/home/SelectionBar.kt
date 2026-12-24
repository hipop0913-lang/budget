package kr.co.chagok.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.signed
import kr.co.chagok.ui.theme.LocalAppColors

/** D-2 아래쪽 (시안 B-1 두 줄 카드): 위 줄 "n건 선택 · 합계", 아래 줄 [쓴 사람] [오늘로 복사] [삭제 n건] */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionBar(selected: List<EntryEntity>, onCopy: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier,
                 people: List<Pair<String, String>> = emptyList(), onReassign: (uid: String, name: String) -> Unit = { _, _ -> }, onMerge: () -> Unit = {}) {
    val c = LocalAppColors.current
    // 쓴 사람 한꺼번에 바꾸기 (0.50.0): people 은 가족을 만든 사람에게만 (uid, 보이는 이름)
    var who by remember { mutableStateOf(false) }
    val net = selected.sumOf { it.incomeAmount } - selected.sumOf { it.expenseAmount }
    Column(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
            .shadow(if (c.dark) 18.dp else 12.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp)).background(if (c.dark) c.card2 else c.card).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text("${selected.size}건 선택", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text("합계", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp, bottom = 2.dp))
            Text(signed(net) + "원", color = when { net > 0 -> c.inc; net < 0 -> c.pri; else -> c.ink }, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        if (people.isNotEmpty() && who) FlowRow(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((uid, label) in people) Box(Modifier.height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (c.dark) c.card else c.card2)
                .clickable(role = Role.Button) { onReassign(uid, label.removeSuffix(" (나)")) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(label, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (people.isNotEmpty()) Box(Modifier.weight(0.8f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (who) c.pri else c.priSoft)
                .clickable(role = Role.Button) { who = !who }.semantics { contentDescription = "작성자 변경" + if (who) ", 펼쳐짐" else "" },
                contentAlignment = Alignment.Center) {
                Text("작성자", color = if (who) c.onPri else c.priInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            // 복사: 테두리 버튼 (바와 다른 바탕 + 테두리로 다크에서도 잘 보이게)
            Row(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (c.dark) c.card else c.card2)
                .border(1.5.dp, if (c.dark) Color(0xFF3A3F49) else c.line, RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onCopy).semantics { contentDescription = "오늘 날짜로 복사" },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Copy, c.ink, 18.dp)
                Text("오늘로 복사", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
            }
            // 합치기 (0.57.0): 두 건 이상일 때
            Box(Modifier.weight(0.9f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(if (c.dark) c.card else c.card2)
                .border(1.5.dp, if (c.dark) Color(0xFF3A3F49) else c.line, RoundedCornerShape(16.dp))
                .clickable(enabled = selected.size >= 2, role = Role.Button, onClick = onMerge).semantics { contentDescription = "고른 내역 하나로 합치기" },
                contentAlignment = Alignment.Center) {
                Text("합치기", color = if (selected.size >= 2) c.ink else c.mut, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            // 삭제: 꽉 찬 코랄
            Row(Modifier.weight(1.2f).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.pri)
                .clickable(role = Role.Button, onClick = onDelete).semantics { contentDescription = "${selected.size}건 삭제" },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Trash, c.onPri, 18.dp)
                Text("삭제 ${selected.size}건", color = c.onPri, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** 지운 직후 되돌리기 */
@Composable
fun UndoBar(count: Int, onUndo: () -> Unit, modifier: Modifier = Modifier) =
    ActionBar("${count}건을 삭제했어요", "되돌리기", "삭제 되돌리기", modifier, onUndo)

/** 아래 검은 줄: 글 + 오른쪽 버튼 (되돌리기 등) */
@Composable
fun ActionBar(text: String, action: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).shadow(8.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2C31)).heightIn(min = 52.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { contentDescription = description }) {
            Text(action, color = Color(0xFFFFB3AC), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
