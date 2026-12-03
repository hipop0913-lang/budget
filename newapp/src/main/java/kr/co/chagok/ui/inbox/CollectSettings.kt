package kr.co.chagok.ui.inbox

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kr.co.chagok.collect.Collector
import kr.co.chagok.data.AssetKind
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.assets.BankPill
import kr.co.chagok.ui.assets.MiniCard
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.theme.LocalAppColors

/** 은행·카드 알림 모으기 설정 (시안 공통 B) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectSettings(vm: LedgerViewModel, onBack: () -> Unit, onHistory: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val data by vm.data.collectAsStateWithLifecycle()
    val tick by Collector.changes.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(Collector.access(context)) }
    var showOthers by remember { mutableStateOf(false) }
    var assetFor by remember { mutableStateOf<String?>(null) } // 자산 연결할 앱
    var pasting by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    // 설정 앱에서 권한을 바꾸고 돌아오면 다시 확인
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { access = Collector.access(context); Collector.ensureBound(context) } }
    val apps = remember(tick) { Collector.installedApps(context) }
    val chosen = remember(tick) { Collector.apps(context) }
    val enabled = remember(tick, access) { Collector.enabled(context) && access }
    BackHandler(onBack = onBack)
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text("은행·카드 알림 모으기", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 2.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            item {
                // 켜기 / 끄기
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).card(c).clickable {
                    val err = Collector.setEnabled(context, !enabled)
                    if (err != null) toast(err)
                }.padding(16.dp).semantics { contentDescription = "알림 모으기 " + if (enabled) "켜짐" else "꺼짐" }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("알림 모으기", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        val last = Collector.lastReceived(context)
                        val err = Collector.error(context)
                        Text(
                            when {
                                err.isNotEmpty() -> err
                                !access -> "알림 접근 권한이 필요해요"
                                chosen.isEmpty() -> "모을 은행·카드 앱을 골라주세요"
                                enabled -> "● 모으는 중" + if (last > 0) " · 마지막 " + whenLabel(last) else ""
                                else -> "꺼져 있어요"
                            },
                            color = if (enabled && err.isEmpty()) Color(0xFF16A36A) else c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    Box(Modifier.width(50.dp).height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (enabled) c.pri else c.line), contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart) {
                        Box(Modifier.padding(3.dp).size(24.dp).clip(RoundedCornerShape(12.dp)).background(Color.White))
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth().clickable(enabled = !access) { kr.co.chagok.ui.lock.AppLock.skipNext(); runCatching { context.startActivity(Collector.accessIntent()) } }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("알림 접근 권한", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (access) Text("허용됨 ✓", color = Color(0xFF16A36A), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        else Box(Modifier.clip(RoundedCornerShape(12.dp)).background(c.pri).padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text("허용하러 가기", color = c.onPri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Text("모을 앱 · 휴대폰에서 찾은 은행·카드 앱", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp))
                    val fin = apps.filter { it.financial || it.pkg in chosen }
                    val others = apps.filter { !it.financial && it.pkg !in chosen }
                    (fin + if (showOthers) others else emptyList()).forEach { app ->
                        val on = app.pkg in chosen
                        val asset = Collector.assetFor(context, app.pkg).takeIf { n -> data.assets.any { it.name == n } }
                        Row(Modifier.fillMaxWidth().clickable { Collector.setApps(context, if (on) chosen - app.pkg else chosen + app.pkg) }.padding(horizontal = 16.dp, vertical = 9.dp)
                            .semantics { contentDescription = app.label + if (on) ", 모으는 중" else ", 안 모음" }, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (on) c.pri else Color.Transparent)
                                .then(if (on) Modifier else Modifier.border(2.dp, c.mut, RoundedCornerShape(7.dp))), contentAlignment = Alignment.Center) {
                                if (on) Text("✓", color = c.onPri, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Text(app.label, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
                            if (on) Text(asset?.let { n -> "→ " + (data.assets.firstOrNull { it.name == n }?.display ?: n) } ?: "자산 연결 ›", color = if (asset != null) c.sub else c.priInk,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { assetFor = app.pkg }.padding(6.dp).semantics { contentDescription = "${app.label} 자산 연결" })
                        }
                    }
                    if (others.isNotEmpty()) Text(if (showOthers) "다른 앱 접기" else "다른 앱 ${others.size}개 더 보기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 6.dp).clip(RoundedCornerShape(8.dp)).clickable { showOthers = !showOthers }.padding(6.dp))
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(vertical = 4.dp)) {
                    MenuRow("문자 내용 붙여넣기", "") { pasteText = ""; pasting = true }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
                    MenuRow("처리 내역", "", onHistory)
                }
                Text("고른 앱에서 새로 온 거래 알림만 이 폰에 모아요. 켜기 전 알림이나 지난 거래는 가져오지 않고, 문자함을 읽지 않아요. 앱마다 자산을 연결해 두면 저장할 때 그 자산으로 골라요. 알림 보관함은 백업 파일에 들어가지 않아요.",
                    color = c.mut, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 24.dp))
            }
        }
    }

    assetFor?.let { pkg ->
        ModalBottomSheet(onDismissRequest = { assetFor = null }, containerColor = c.card) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
                Text("${Collector.label(context, pkg)} 알림은 이 자산으로", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).clickable { Collector.setAssetFor(context, pkg, ""); assetFor = null }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) { Text("연결 안 함 (예전 기록으로 짐작)", color = c.sub, fontSize = 15.sp) }
                    data.assets.filter { !it.archived && !it.hidden }.sortedBy { it.position }.forEach { a ->
                        Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).clickable { Collector.setAssetFor(context, pkg, a.name); assetFor = null }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (a.kind == AssetKind.CARD) MiniCard(a) else BankPill(a, 26.dp)
                            Text(a.display, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        }
    }
    if (pasting) AlertDialog(onDismissRequest = { pasting = false }, title = { Text("문자 내용 붙여넣기") },
        text = {
            Column {
                Text("은행·카드 문자를 복사해 붙여넣으면 확인할 알림에 넣어요. 문자함을 직접 읽지 않아요.", color = c.sub, fontSize = 13.sp)
                OutlinedTextField(pasteText, { pasteText = it.take(32_000) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 120.dp), placeholder = { Text("[Web발신] ...") })
            }
        },
        confirmButton = { TextButton({
            vm.pasteToInbox(pasteText) { err -> if (err != null) toast(err) else { pasting = false; toast("확인할 알림에 넣었어요"); onHistory() } }
        }) { Text("넣기", color = c.pri) } },
        dismissButton = { TextButton({ pasting = false }) { Text("취소") } })
}

@Composable
private fun MenuRow(title: String, right: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right.isNotEmpty()) Text(right, color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
        Icon(Icons.Chevron, c.mut, 16.dp)
    }
}
