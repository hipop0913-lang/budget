package kr.co.chagok.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.ui.more.rememberImport
import kr.co.chagok.ui.theme.LocalAppColors

/** 처음 실행: 기존 백업 불러오기 또는 새로 시작 */
@Composable
fun Welcome(vm: LedgerViewModel) {
    val c = LocalAppColors.current
    val import = rememberImport(vm)
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(c.pri), contentAlignment = Alignment.Center) {
            Text("차", color = c.onPri, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text("bud.에 오신 걸 환영해요", color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 20.dp))
        Text("쓰던 차곡 가계부의 백업 파일을 불러오면 내역·분류·자산·예산이 그대로 옮겨져요.\n\n기존 앱의 더보기 → 백업/복원에서 백업 파일을 먼저 저장해 주세요.",
            color = c.sub, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(32.dp))
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(c.pri).clickable(role = Role.Button) { import() },
            contentAlignment = Alignment.Center) { Text("기존 백업 불러오기", color = c.onPri, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(56.dp).clip(RoundedCornerShape(18.dp)).background(c.card).clickable(role = Role.Button) { vm.startFresh() },
            contentAlignment = Alignment.Center) { Text("새로 시작하기", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Text("나중에 더보기 → 백업 불러오기에서도 옮길 수 있어요.", color = c.mut, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
    }
}
