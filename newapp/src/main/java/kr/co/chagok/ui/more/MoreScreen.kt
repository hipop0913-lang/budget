package kr.co.chagok.ui.more

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

/** 표 이름 → 사용자에게 보여줄 이름 */
val TABLE_NAMES = mapOf(
    "entries" to "내역", "categories" to "분류", "assets" to "자산", "asset_groups" to "자산 그룹", "budgets" to "예산", "notes" to "메모",
    "recurring" to "반복 내역", "favorites" to "즐겨찾기", "auto_debit_plans" to "정기지출 일정", "auto_debit_links" to "정기지출 연결",
    "installments" to "할부", "installment_entries" to "할부 회차", "entry_originals" to "알림 원문", "entry_original_links" to "알림 원문 연결",
    "schedules" to "정기 일정", "schedule_runs" to "정기 기록", "installments_v2" to "할부", "installment_parts" to "할부 회차", "favorites_v2" to "즐겨찾기", "receipts" to "영수증 사진",
)

/** 백업 불러오기 버튼 + 확인 창 (처음 화면과 더보기에서 같이 씀) */
@Composable
fun rememberImport(vm: LedgerViewModel, onDone: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var result by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
        if (text == null) { Toast.makeText(context, "파일을 읽지 못했어요", Toast.LENGTH_LONG).show(); return@rememberLauncherForActivityResult }
        vm.inspectBackup(text).onSuccess { preview = it; pending = text }
            .onFailure { Toast.makeText(context, it.message ?: "백업 파일이 아니에요", Toast.LENGTH_LONG).show() }
    }
    val c = LocalAppColors.current
    // 가족 가계부 중이면 가족 모두의 가계부가 바뀜 → 관리자만, 한 번 더 알림
    val family = (context.applicationContext as? kr.co.chagok.ChagokApp)?.family
    pending?.let { text ->
        val shared = family?.ui?.value?.inFamily == true
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(if (shared) "가족 가계부를 이 백업으로 바꿀까요?" else "이 백업으로 바꿀까요?") },
            text = {
                Column {
                    Text(if (shared) "가족 모두의 폰에서 지금 내용이 지워지고 백업 내용으로 바뀌어요." else "지금 이 앱에 있는 내용은 지워지고 백업 내용으로 바뀌어요.", color = c.sub, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    preview.filter { it.value > 0 }.forEach { (k, v) -> Text("· ${TABLE_NAMES[k] ?: k} ${v}건", fontSize = 14.sp) }
                }
            },
            confirmButton = { TextButton({
                pending = null
                vm.importBackup(text) { r ->
                    r.onSuccess { ir ->
                        val later = if (ir.keptForLater.isEmpty()) "" else "\n\n아직 새 앱에 화면이 없는 자료도 안전하게 보관했어요 (" +
                            ir.keptForLater.entries.joinToString(", ") { "${TABLE_NAMES[it.key] ?: it.key} ${it.value}건" } + "). 해당 기능이 생기면 자동으로 옮겨요."
                        result = "내역 ${ir.entries}건, 분류 ${ir.categories}개, 자산 ${ir.assets}개, 예산 ${ir.budgets}건을 옮겼어요.$later"
                        onDone()
                    }.onFailure { result = "불러오지 못했어요: ${it.message}" }
                }
            }) { Text("바꾸기", color = c.pri) } },
            dismissButton = { TextButton({ pending = null }) { Text("취소") } },
        )
    }
    result?.let { msg ->
        AlertDialog(onDismissRequest = { result = null }, title = { Text("백업 불러오기") }, text = { Text(msg) },
            confirmButton = { TextButton({ result = null }) { Text("확인") } })
    }
    return fun() {
        val st = family?.ui?.value
        if (st != null && st.inFamily && !st.isOwner) { Toast.makeText(context, "가족 가계부에서는 관리자만 백업을 불러올 수 있어요", Toast.LENGTH_LONG).show(); return }
        kr.co.chagok.ui.lock.AppLock.skipNext(); launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }
}

@Composable
fun MoreScreen(
    vm: LedgerViewModel, bottom: PaddingValues, onThemeChange: (String) -> Unit,
    onAssetView: (String) -> Unit = {}, onCategories: () -> Unit = {}, onAssets: () -> Unit = {}, onCollect: () -> Unit = {}, onRecur: () -> Unit = {},
    onBudget: () -> Unit = {}, onLock: () -> Unit = {}, onRemind: () -> Unit = {}, onFamily: () -> Unit = {},
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val import = rememberImport(vm)
    var theme by remember { mutableStateOf(vm.settings.theme) }
    var assetView by remember { mutableStateOf(vm.settings.assetView) }
    var monthStart by remember { mutableStateOf(vm.settings.monthStart) }
    var backupPhotos by remember { mutableStateOf(vm.settings.backupPhotos) }
    val ledger by vm.data.collectAsStateWithLifecycle()
    val photoCount = remember(ledger.entries) { kr.co.chagok.data.Receipts.referenced(ledger.entries).size }
    var askMonth by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.exportBackup { json ->
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) } }
                .onSuccess { Toast.makeText(context, "백업을 저장했어요", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "저장하지 못했어요", Toast.LENGTH_LONG).show() }
        }
    }
    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(bottom = bottom.calculateBottomPadding() + 96.dp)) {
        Text("더보기", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp))
        Section("가족") {
            val fam by (context.applicationContext as kr.co.chagok.ChagokApp).family.ui.collectAsStateWithLifecycle()
            Item("가족 가계부", when {
                fam.inFamily -> "${fam.name} · ${fam.members.size}명"
                fam.user != null -> "가족을 만들거나 초대 코드로 들어가요"
                else -> "가족과 같이 쓰기 · Google 로그인"
            }) { onFamily() }
        }
        Section("돈 관리") {
            Item("예산", "한 달 예산 · 분류별 예산 · 하루에 얼마") { onBudget() }
        }
        Section("자동 기록") {
            Item("정기·할부", "정기지출 · 반복 내역 · 할부 · 즐겨찾기") { onRecur() }
        }
        Section("알림") {
            Item("매일 기록 알림", if (vm.settings.reminderOn) kr.co.chagok.remind.Reminder.daysLabel(vm.settings.reminderDays) + " " + kr.co.chagok.remind.Reminder.timeLabel(vm.settings.reminderMinutes) else "꺼짐 · 정한 시간에 오늘 기록 알려주기") { onRemind() }
            Item("은행·카드 알림 모으기", if (kr.co.chagok.collect.Collector.enabled(context)) "모으는 중 · 앱 ${kr.co.chagok.collect.Collector.apps(context).size}개" else "꺼짐 · 눌러서 설정") { onCollect() }
        }
        Section("보안") {
            Item("앱 잠금", if (vm.settings.lockOn) "켜짐 · " + (kr.co.chagok.ui.lock.AppLock.DELAYS.firstOrNull { it.first == vm.settings.lockDelay }?.second ?: "") + (if (vm.settings.lockDelay >= 0) " 다시 잠금" else "") else "꺼짐 · 휴대폰 지문 · 얼굴 · 화면 잠금으로 열기") { onLock() }
        }
        Section("관리") {
            Item("분류 관리", "추가 · 이름 바꾸기 · 아이콘 · 순서 · 숨기기 · 삭제") { onCategories() }
            Item("자산 관리", "통장 · 카드 추가와 꾸미기") { onAssets() }
        }
        Section("백업") {
            Item("백업 파일로 저장", "새 앱의 모든 자료를 파일 하나로 저장") { kr.co.chagok.ui.lock.AppLock.skipNext(); exporter.launch("chagok-backup-${LocalDate.now()}.json") }
            Item("백업 불러오기", "기존 차곡 가계부 백업이나 새 앱 백업") { import() }
            Item("백업에 영수증 사진 넣기", if (backupPhotos) "넣음 · 사진 ${photoCount}장 (파일이 커질 수 있어요)" else "안 넣음 · 사진은 이 폰에만 남아요") {
                backupPhotos = !backupPhotos; vm.settings.backupPhotos = backupPhotos
            }
            if (vm.settings.importedAt.isNotEmpty()) Text("마지막 불러오기 ${vm.settings.importedAt.take(16).replace('T', ' ')}", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, bottom = 10.dp))
        }
        Section("화면") {
            val labels = mapOf("system" to "휴대폰 설정 따라가기", "light" to "항상 라이트", "dark" to "항상 다크")
            Item("테마", labels[theme] ?: "") {
                theme = when (theme) { "system" -> "light"; "light" -> "dark"; else -> "system" }
                vm.settings.theme = theme; onThemeChange(theme)
            }
            Item("자산 화면", if (assetView == "cards") "카드 넘기기 (A-1)" else "목록형 (A-2)") {
                assetView = if (assetView == "cards") "list" else "cards"
                vm.settings.assetView = assetView; onAssetView(assetView)
            }
        }
        Section("기간") {
            Item("한 달 시작일", "매월 ${monthStart}일부터") { askMonth = true }
        }
        Section("앱 정보") {
            Item("버전", runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }.getOrDefault("")) {}
            Item("글꼴", "Pretendard (SIL Open Font License)") {}
        }
    }
    if (askMonth) {
        AlertDialog(onDismissRequest = { askMonth = false }, title = { Text("한 달 시작일") }, text = {
            Column {
                Text("월급날 등 한 달을 시작할 날을 고르세요.", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
                for (w in 0 until 5) {
                    Row(Modifier.fillMaxWidth()) {
                        for (i in 0 until 7) {
                            val d = w * 7 + i + 1
                            Box(Modifier.weight(1f).height(40.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (d == monthStart) c.pri else androidx.compose.ui.graphics.Color.Transparent)
                                .then(if (d <= 31) Modifier.clickable {
                                    monthStart = d; vm.settings.monthStart = d; vm.refreshPeriods(); askMonth = false
                                    (context.applicationContext as kr.co.chagok.ChagokApp).family.syncSoon() // 가족 가계부면 가족에게도
                                } else Modifier),
                                contentAlignment = Alignment.Center) {
                                if (d <= 31) Text("$d", fontSize = 15.sp, fontWeight = if (d == monthStart) FontWeight.ExtraBold else FontWeight.Normal,
                                    color = if (d == monthStart) c.onPri else c.ink)
                            }
                        }
                    }
                }
                Text("29~31일로 정하면 그 날이 없는 달은 말일부터 시작해요.", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }, confirmButton = { TextButton({ askMonth = false }) { Text("닫기") } })
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val c = LocalAppColors.current
    Text(title, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, top = 14.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(vertical = 4.dp)) { content() }
}

@Composable
private fun Item(title: String, sub: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (sub.isNotEmpty()) Text(sub, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Chevron, c.mut, 16.dp)
    }
}
