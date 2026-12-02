package kr.co.chagok.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/** D-2 아래쪽: 합계 · 복사 · 삭제 n건 (하단 탭 자리) */
@Composable
fun SelectionBar(selected: List<EntryEntity>, onCopy: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val net = selected.sumOf { it.incomeAmount } - selected.sumOf { it.expenseAmount }
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .shadow(if (c.dark) 16.dp else 10.dp, RoundedCornerShape(32.dp))
            .clip(RoundedCornerShape(32.dp)).background(c.navBg).height(64.dp).padding(start = 18.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("합계", color = c.sub, fontSize = 11.sp)
            Text(signed(net) + "원", color = when { net > 0 -> c.inc; net < 0 -> c.pri; else -> c.ink }, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.card2).clickable(role = Role.Button, onClick = onCopy)
            .padding(horizontal = 16.dp).semantics { contentDescription = "오늘 날짜로 복사" }, verticalAlignment = Alignment.CenterVertically) {
            Text("복사", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.pri).clickable(role = Role.Button, onClick = onDelete)
            .padding(horizontal = 18.dp).semantics { contentDescription = "${selected.size}건 삭제" }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Trash, Color.White, 18.dp)
            Text("삭제 ${selected.size}건", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 5.dp))
        }
    }
}

/** 지운 직후 되돌리기 */
@Composable
fun UndoBar(count: Int, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).shadow(8.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2C31)).height(52.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${count}건을 삭제했어요", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { contentDescription = "삭제 되돌리기" }) {
            Text("되돌리기", color = Color(0xFFFFB3AC), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
