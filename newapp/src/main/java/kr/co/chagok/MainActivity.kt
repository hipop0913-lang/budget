package kr.co.chagok

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.Welcome
import kr.co.chagok.ui.Intro
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.ui.assets.AssetEditor
import kr.co.chagok.ui.assets.AssetsScreen
import kr.co.chagok.ui.more.CategoryManager
import kr.co.chagok.ui.common.EmptyNote
import kr.co.chagok.ui.common.FloatingNav
import kr.co.chagok.ui.common.LocalAssetNames
import kr.co.chagok.ui.entry.EntryEditor
import kr.co.chagok.ui.home.HomeScreen
import kr.co.chagok.ui.stats.StatsScreen
import kr.co.chagok.ui.inbox.CollectSettings
import kr.co.chagok.ui.inbox.InboxScreen
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.ui.home.SelectionBar
import kr.co.chagok.ui.home.UndoBar
import kr.co.chagok.ui.more.MoreScreen
import kr.co.chagok.ui.theme.ChagokTheme
import kr.co.chagok.ui.theme.LocalAppColors

/** FragmentActivity: CVC 본인 확인(BiometricPrompt)에 필요 */
class MainActivity : FragmentActivity() {
    private val vm: LedgerViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        // 알림 모으기: 끊긴 채 "모으는 중"으로 남지 않게 매번 다시 연결 요청
        kr.co.chagok.collect.Collector.ensureBound(this)
        // 그날이 온 정기 · 반복 · 할부 회차 입력
        vm.processDue()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            var theme by remember { mutableStateOf(vm.settings.theme) }
            var intro by rememberSaveable { mutableStateOf(true) }
            ChagokTheme(theme) {
                Box(Modifier.fillMaxSize()) {
                    AppRoot(vm) { theme = it }
                    if (intro) Intro(full = !vm.settings.introSeen) { vm.settings.introSeen = true; intro = false }
                }
            }
        }
    }
}

/** 화면 전환: 하단 탭 + 입력 화면 */
@Composable
fun AppRoot(vm: LedgerViewModel, onThemeChange: (String) -> Unit) {
    val c = LocalAppColors.current
    val started by vm.started.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var editing by remember { mutableStateOf<EntryEntity?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var assetEditing by remember { mutableStateOf<AssetEntity?>(null) }
    var assetCreating by rememberSaveable { mutableStateOf(false) }
    var managingCategories by rememberSaveable { mutableStateOf(false) }
    var inboxOpen by rememberSaveable { mutableStateOf(false) }
    var collectOpen by rememberSaveable { mutableStateOf(false) }
    var inboxDraft by remember { mutableStateOf<Pair<InboxEntity, EntryEntity>?>(null) }
    var recurOpen by rememberSaveable { mutableStateOf(false) }
    var scheduleEdit by remember { mutableStateOf<kr.co.chagok.data.ScheduleEntity?>(null) }
    var scheduleNew by rememberSaveable { mutableStateOf(false) }
    var installmentId by rememberSaveable { mutableStateOf(0L) }
    var confirmRun by remember { mutableStateOf<Pair<kr.co.chagok.data.ScheduleEntity, java.time.LocalDate>?>(null) }
    var assetView by remember { mutableStateOf(vm.settings.assetView) }
    if (!started) { Welcome(vm); return }
    if (assetCreating || assetEditing != null) {
        AssetEditor(vm, assetEditing) { assetCreating = false; assetEditing = null }
        return
    }
    if (managingCategories) { CategoryManager(vm) { managingCategories = false }; return }
    inboxDraft?.let { (item, draft) ->
        // 알림을 고쳐서 저장: 미리 채운 입력 화면, 저장하면 알림을 "저장됨"으로
        EntryEditor(vm, null, java.time.LocalDate.parse(draft.date), draft = draft, onSaved = { id -> vm.markInboxSaved(item, id) }) { inboxDraft = null }
        return
    }
    confirmRun?.let { (s, d) ->
        // 확인하고 입력: 일정으로 채운 입력 화면, 저장하면 그날 기록에 연결
        EntryEditor(vm, null, d, draft = kr.co.chagok.data.Recur.entryOf(s, d), onSaved = { id -> vm.markRun(s.id, d.toString(), id) }) { confirmRun = null }
        return
    }
    if (scheduleNew || scheduleEdit != null) { kr.co.chagok.ui.recur.ScheduleEditor(vm, scheduleEdit) { scheduleNew = false; scheduleEdit = null }; return }
    if (installmentId != 0L && editing == null) { kr.co.chagok.ui.recur.InstallmentDetail(vm, installmentId, onClose = { installmentId = 0L }, onEdit = { editing = it }); return }
    if (recurOpen && !creating && editing == null) {
        kr.co.chagok.ui.recur.RecurScreen(vm, onBack = { recurOpen = false }, onSchedule = { s -> if (s == null) scheduleNew = true else scheduleEdit = s },
            onInstallment = { installmentId = it.id }, onConfirm = { s, d -> confirmRun = s to d }, onNewEntry = { creating = true })
        return
    }
    if (collectOpen) { CollectSettings(vm, onBack = { collectOpen = false }, onHistory = { collectOpen = false; inboxOpen = true }); return }
    if (inboxOpen) { InboxScreen(vm, onBack = { inboxOpen = false }, onSettings = { collectOpen = true }, onEdit = { item, e -> inboxDraft = item to e }); return }
    if (creating || editing != null) {
        EntryEditor(vm, editing, if (view.tab == 1) view.selected else java.time.LocalDate.now()) { creating = false; editing = null }
        return
    }
    // 좌우로 끌면 다른 탭으로 (가계부 ↔ 통계 ↔ 자산 ↔ 더보기)
    val pager = rememberPagerState(initialPage = tab) { 4 }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { tab = it } }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val lastDeleted by vm.lastDeleted.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    BackHandler(pager.currentPage != 0 && selection.isEmpty()) { scope.launch { pager.animateScrollToPage(0) } }
    BackHandler(selection.isNotEmpty()) { vm.clearSelection() }
    // 되돌리기 줄은 5초 뒤 사라짐
    LaunchedEffect(lastDeleted) { if (lastDeleted.isNotEmpty()) { kotlinx.coroutines.delay(5000); vm.lastDeleted.value = emptyList() } }
    val bottom = WindowInsets.navigationBars.asPaddingValues()
    val data by vm.data.collectAsStateWithLifecycle()
    val names = remember(data.assets) { data.assets.associate { it.name to it.display } }
    CompositionLocalProvider(LocalAssetNames provides names) {
    Box(Modifier.fillMaxSize().background(c.bg)) {
        HorizontalPager(pager, Modifier.fillMaxSize().statusBarsPadding(), beyondViewportPageCount = 1, userScrollEnabled = selection.isEmpty()) { page ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                // 넘어가는 화면은 살짝 작아지고 흐려짐
                val off = kotlin.math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                val s = 1f - 0.06f * off
                scaleX = s; scaleY = s; alpha = 1f - 0.35f * off
            }) {
                when (page) {
                    0 -> HomeScreen(vm, bottom, onInbox = { inboxOpen = true }) { editing = it }
                    1 -> StatsScreen(vm, bottom) { editing = it }
                    2 -> AssetsScreen(vm, bottom, assetView == "cards") { a -> if (a == null) assetCreating = true else assetEditing = a }
                    else -> MoreScreen(vm, bottom, onThemeChange, onAssetView = { assetView = it }, onCategories = { managingCategories = true }, onCollect = { collectOpen = true }, onRecur = { recurOpen = true }, onAssets = { scope.launch { pager.animateScrollToPage(2) } })
                }
            }
        }
        if (selection.isNotEmpty()) {
            SelectionBar(data.entries.filter { it.id in selection }, onCopy = {
                vm.copySelectedToToday { n -> android.widget.Toast.makeText(context, "${n}건을 오늘 날짜로 복사했어요", android.widget.Toast.LENGTH_SHORT).show() }
            }, onDelete = { vm.deleteSelected() }, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        } else {
            FloatingNav(pager.currentPage, { scope.launch { pager.animateScrollToPage(it) } }, { creating = true }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
        androidx.compose.animation.AnimatedVisibility(lastDeleted.isNotEmpty(), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp),
            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()) {
            UndoBar(lastDeleted.size, onUndo = { vm.undoDelete() })
        }
    }
    }
}
