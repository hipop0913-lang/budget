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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import kr.co.chagok.ui.common.IconButton
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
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
    var now by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var result by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
        if (text == null) { Toast.makeText(context, "파일을 읽지 못했어요", Toast.LENGTH_LONG).show(); return@rememberLauncherForActivityResult }
        vm.inspectBackup(text).onSuccess { p -> vm.currentCounts { now = it; preview = p; pending = text } }
            .onFailure { Toast.makeText(context, it.message ?: "백업 파일이 아니에요", Toast.LENGTH_LONG).show() }
    }
    val c = LocalAppColors.current
    // 가족 가계부 중이면 가족 모두의 가계부가 바뀜 → 관리자만, 한 번 더 알림
    val family = (context.applicationContext as? kr.co.chagok.ChagokApp)?.family
    pending?.let { text ->
        val shared = family?.ui?.value?.inFamily == true
        kr.co.chagok.ui.common.BudSheet({ pending = null }, if (shared) "가족 가계부를 이 백업으로 바꿀까요?" else "이 백업으로 바꿀까요?",
            if (shared) "가족 모두의 폰에서 지금 내용이 지워지고 백업 내용으로 바뀌어요." else "지금 이 앱에 있는 내용은 지워지고 백업 내용으로 바뀌어요.") {
            // 지금 ↔ 백업 건수 비교 (주요 항목) + 백업에만 있는 나머지 표
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    Text("항목", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("지금", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    Text("백업", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                val main = listOf("entries" to listOf("entries"), "assets" to listOf("assets"), "categories" to listOf("categories"),
                    "schedules" to listOf("schedules", "auto_debit_plans", "recurring"), "receipts" to listOf("receipts"))
                main.forEach { (k, keys) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(when (k) { "schedules" -> "정기지출"; "receipts" -> "영수증 사진"; else -> TABLE_NAMES[k] ?: k }, color = c.ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("%,d".format(now[k] ?: 0), color = c.ink, fontSize = 14.sp, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        Text("%,d".format(keys.sumOf { preview[it] ?: 0 }), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                val shown = main.flatMap { it.second }.toSet()
                preview.filter { it.value > 0 && it.key !in shown }.forEach { (k, v) -> Text("${TABLE_NAMES[k] ?: k} ${v}건", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)) }
            }
            Text("· 덮어쓰기예요. 합치지 않아요.\n· 바꾸기 전에 지금 자료를 앱 안에 자동으로 백업하고, 그 백업이 실패하면 멈춰요.\n· 백업 파일은 암호화되지 않은 JSON이에요. 카드번호 · CVC는 들어 있지 않아요.",
                color = c.sub, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            kr.co.chagok.ui.common.SheetButtons("바꾸기", {
                pending = null
                vm.importBackup(text) { r ->
                    r.onSuccess { ir ->
                        val later = if (ir.keptForLater.isEmpty()) "" else "\n\n아직 새 앱에 화면이 없는 자료도 안전하게 보관했어요 (" +
                            ir.keptForLater.entries.joinToString(", ") { "${TABLE_NAMES[it.key] ?: it.key} ${it.value}건" } + "). 해당 기능이 생기면 자동으로 옮겨요."
                        result = "내역 ${ir.entries}건, 분류 ${ir.categories}개, 자산 ${ir.assets}개, 예산 ${ir.budgets}건을 옮겼어요.$later"
                        onDone()
                    }.onFailure { result = "불러오지 못했어요: ${it.message}" }
                }
            }, { pending = null })
        }
    }
    result?.let { msg ->
        kr.co.chagok.ui.common.ConfirmSheet("백업 불러오기", msg, "확인", onConfirm = { result = null }, onDismiss = { result = null }, cancel = null)
    }
    return fun() {
        val st = family?.ui?.value
        if (st != null && st.inFamily && !st.isOwner) { Toast.makeText(context, "가족 가계부에서는 관리자만 백업을 불러올 수 있어요", Toast.LENGTH_LONG).show(); return }
        kr.co.chagok.ui.lock.AppLock.skipNext(); launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }
}

/** 더보기: 자주 쓰는 것만. 잠금 · 알림 · 화면 · 백업은 설정 안으로 */
@Composable
fun MoreScreen(
    vm: LedgerViewModel, bottom: PaddingValues,
    onCategories: () -> Unit = {}, onAssets: () -> Unit = {}, onCollect: () -> Unit = {}, onRecur: () -> Unit = {},
    onBudget: () -> Unit = {}, onFamily: () -> Unit = {}, onSettings: () -> Unit = {},
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val ledger by vm.data.collectAsStateWithLifecycle()
    val recur by vm.recur.collectAsStateWithLifecycle()
    val fam by (context.applicationContext as kr.co.chagok.ChagokApp).family.ui.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(bottom = bottom.calculateBottomPadding() + 96.dp)) {
        Text("더보기", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp))
        // 가족 카드
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).clickable(role = Role.Button, onClick = onFamily).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (fam.inFamily && fam.members.isNotEmpty()) {
                val shown = fam.members.take(3)
                Box(Modifier.width((36 + (shown.size - 1) * 24).dp).height(36.dp)) {
                    shown.forEachIndexed { i, m ->
                        kr.co.chagok.ui.family.Avatar(m.name.take(1).ifEmpty { "?" }, Color(kr.co.chagok.family.Family.COLORS[i % kr.co.chagok.family.Family.COLORS.size]), 36.dp,
                            Modifier.offset(x = (i * 24).dp), ring = i > 0)
                    }
                }
            } else {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.priSoft), contentAlignment = Alignment.Center) { Icon(Icons.Book, c.priInk, 20.dp) }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (fam.inFamily) fam.name.ifEmpty { "가족 가계부" } else "가족 가계부", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(when {
                    fam.inFamily -> "${fam.members.size}명 · " + (fam.problem.ifEmpty { null } ?: if (fam.lastSyncAt > 0) "최신 상태 · " + clock(fam.lastSyncAt) else "아직 맞추기 전")
                    fam.user != null -> "가족을 만들거나 초대 코드로 들어가요"
                    else -> "가족과 같이 쓰기 · Google 로그인"
                }, color = c.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Icons.Chevron, c.mut, 16.dp)
        }
        Spacer(Modifier.height(12.dp))
        // 자주 쓰는 것
        val month = vm.periods.period(LocalDate.now())
        val budget = vm.wholeBudget(ledger.budgets, month)
        val budgetLabel = if (budget > 0) "${vm.summary(vm.inPeriod(ledger.entries, month).filter { it.date <= LocalDate.now().toString() }).expense * 100 / budget}% 사용" else "정하지 않음"
        val running = recur.schedules.count { it.enabled } + recur.installments.count { !it.closed }
        Group {
            Line(Icons.Pie, c.tones[0], "예산", budgetLabel, onBudget)
            Line(Icons.Repeat, c.tones[3], "정기·할부", if (running > 0) "${running}개" else "", onRecur)
            Line(Icons.Tag, c.tones[1], "분류 관리", "", onCategories)
            Line(Icons.Card, c.tones[5], "자산 관리", "", onAssets)
            Line(Icons.Inbox, c.tones[4], "은행·카드 알림 모으기",
                if (kr.co.chagok.collect.Collector.enabled(context)) "앱 ${kr.co.chagok.collect.Collector.apps(context).size}개" else "꺼짐", onCollect, last = true)
        }
        Spacer(Modifier.height(12.dp))
        Group { Line(Icons.Gear, null, "설정", "잠금 · 알림 · 화면 · 백업", onSettings, last = true) }
        Text("moa. ${appVersion(context)} · 글꼴 Pretendard (SIL OFL)", color = c.mut, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** 설정: 알림 · 보안, 화면, 백업, 앱 정보 */
@Composable
fun SettingsScreen(
    vm: LedgerViewModel, onThemeChange: (String) -> Unit, onAssetView: (String) -> Unit = {},
    onLock: () -> Unit = {}, onRemind: () -> Unit = {}, onBack: () -> Unit,
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    BackHandler { if (page.isNotEmpty()) page = "" else onBack() }
    val import = rememberImport(vm)
    var theme by remember { mutableStateOf(vm.settings.theme) }
    var assetView by remember { mutableStateOf(vm.settings.assetView) }
    var startScreen by remember { mutableStateOf(vm.settings.startScreen) }
    var monthStart by remember { mutableStateOf(vm.settings.monthStart) }
    var weekStart by remember { mutableStateOf(vm.settings.weekStart) }
    var backupPhotos by remember { mutableStateOf(vm.settings.backupPhotos) }
    var autoLink by remember { mutableStateOf(vm.settings.recurAutoLink) }
    var exportedAt by remember { mutableStateOf(vm.settings.exportedAt) }
    val ledger by vm.data.collectAsStateWithLifecycle()
    val photos = remember(ledger.entries) { kr.co.chagok.data.Receipts.referenced(ledger.entries) }
    val photoCount = photos.size
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.exportBackup { json ->
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) } }
                .onSuccess {
                    exportedAt = LocalDate.now().toString(); vm.settings.exportedAt = exportedAt
                    Toast.makeText(context, "백업을 저장했어요", Toast.LENGTH_SHORT).show()
                }
                .onFailure { Toast.makeText(context, "저장하지 못했어요", Toast.LENGTH_LONG).show() }
        }
    }
    val s = vm.settings
    when (page) {
        "theme" -> { ThemePage(theme, { theme = it; s.theme = it; onThemeChange(it) }) { page = "" }; return }
        "assets" -> { AssetViewPage(assetView, { assetView = it; s.assetView = it; onAssetView(it) }) { page = "" }; return }
        "month" -> {
            MonthStartPage(monthStart, { d ->
                monthStart = d; s.monthStart = d; vm.refreshPeriods()
                (context.applicationContext as kr.co.chagok.ChagokApp).family.syncSoon() // 가족 가계부면 가족에게도
            }) { page = "" }
            return
        }
        "week" -> {
            WeekStartPage(weekStart, { d ->
                weekStart = d; s.weekStart = d; vm.refreshPeriods()
                (context.applicationContext as kr.co.chagok.ChagokApp).family.syncSoon()
            }) { page = "" }
            return
        }
        "photos" -> {
            val bytes = remember(photos) { photos.sumOf { name -> java.io.File(kr.co.chagok.data.Receipts.dir(context), name).length() } }
            PhotosPage(backupPhotos, photoCount, bytes, { backupPhotos = it; s.backupPhotos = it }) { page = "" }
            return
        }
    }
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text("설정", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 2.dp))
        }
        Section("알림 · 보안")
        Group {
            Line(Icons.Bell, null, "매일 기록 알림", if (s.reminderOn) kr.co.chagok.remind.Reminder.timeLabel(s.reminderMinutes) else "꺼짐", onRemind)
            Line(Icons.Lock, null, "앱 잠금", if (s.lockOn) "켜짐" else "꺼짐", onLock)
            // 0.55.0 시안 ①: 끄면 정기지출과 맞는 알림도 알림함에서 눌러야 저장
            SwitchLine(Icons.Repeat, "정기지출 자동 연결", "이름과 금액이 맞는 알림은 묻지 않고 정기지출로 저장", autoLink, last = true) {
                autoLink = it; s.recurAutoLink = it
            }
        }
        Section("화면")
        Group {
            Line(Icons.Moon, null, "테마", THEME_LABELS[theme] ?: "", { page = "theme" })
            // 누를 때마다 홈 ↔ 달력. 다음에 앱을 열 때부터
            Line(Icons.Home, null, "앱을 열면 먼저", if (startScreen == "calendar") "달력" else "홈", {
                startScreen = if (startScreen == "calendar") "home" else "calendar"; s.startScreen = startScreen
            })
            Line(Icons.Rows, null, "자산 화면", if (assetView == "cards") "카드 넘기기" else "목록형", { page = "assets" })
            Line(Icons.Calendar, null, "한 달 시작일", "${monthStart}일", { page = "month" })
            Line(Icons.Calendar, null, "한 주 시작", if (weekStart == 1) "월요일" else "일요일", { page = "week" }, last = true)
        }
        Section("백업")
        Group {
            Line(Icons.Download, null, "백업 파일로 저장", exportedAt.takeIf { it.isNotEmpty() }?.let { dayShort(it) } ?: "", {
                kr.co.chagok.ui.lock.AppLock.skipNext(); exporter.launch("moa-backup-${LocalDate.now()}.json")
            })
            Line(Icons.Upload, null, "백업 불러오기", "", { import() })
            Line(Icons.Photo, null, "백업에 영수증 사진", if (backupPhotos) "넣음 · ${photoCount}장" else "안 넣음", { page = "photos" }, last = true)
        }
        Text(listOfNotNull(
            if (backupPhotos) "사진을 넣으면 파일이 커질 수 있어요." else "사진은 이 폰에만 남아요.",
            s.importedAt.takeIf { it.length >= 10 }?.let { "마지막 불러오기 ${dayShort(it.take(10))}" },
        ).joinToString(" "), color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp))
        Section("앱 정보")
        Group { Line(Icons.Info, null, "버전", appVersion(context), null, last = true) }
    }
}

private fun appVersion(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }.getOrDefault("")

private fun clock(ms: Long): String {
    val zone = java.time.ZoneId.of("Asia/Seoul")
    val t = java.time.Instant.ofEpochMilli(ms).atZone(zone)
    val time = t.format(java.time.format.DateTimeFormatter.ofPattern("a h:mm", java.util.Locale.KOREAN))
    return if (t.toLocalDate() == LocalDate.now(zone)) time else "${t.monthValue}월 ${t.dayOfMonth}일"
}

private fun dayShort(iso: String): String = runCatching { LocalDate.parse(iso).let { "${it.monthValue}월 ${it.dayOfMonth}일" } }.getOrDefault("")

@Composable
private fun Section(title: String) {
    val c = LocalAppColors.current
    Text(title, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c)) { content() }
}

/** 켜고 끄는 한 줄: 아이콘 · 이름 + 설명 · 스위치 */
@Composable
private fun SwitchLine(icon: ImageVector, title: String, sub: String, on: Boolean, last: Boolean = false, onChange: (Boolean) -> Unit) {
    val c = LocalAppColors.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(c.card2), contentAlignment = Alignment.Center) { Icon(icon, c.sub, 18.dp) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = c.mut, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
            }
            androidx.compose.material3.Switch(on, null, modifier = Modifier.padding(start = 8.dp), colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedTrackColor = c.pri, checkedThumbColor = Color.White, uncheckedTrackColor = c.card2, uncheckedBorderColor = c.line, uncheckedThumbColor = c.mut))
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

/** 한 줄: 아이콘 · 이름 · 오른쪽 상태 · 화살표. tone 이 null 이면 회색 아이콘 */
@Composable
private fun Line(icon: ImageVector, tone: Pair<Color, Color>?, title: String, status: String, onClick: (() -> Unit)?, last: Boolean = false) {
    val c = LocalAppColors.current
    Column {
        Row(Modifier.fillMaxWidth().height(56.dp).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tone?.first ?: c.card2), contentAlignment = Alignment.Center) {
                Icon(icon, tone?.second ?: c.sub, 18.dp)
            }
            Text(title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp).weight(1f))
            if (status.isNotEmpty()) Text(status, color = c.sub, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
            if (onClick != null) { Spacer(Modifier.width(6.dp)); Icon(Icons.Chevron, c.mut, 16.dp) }
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}
