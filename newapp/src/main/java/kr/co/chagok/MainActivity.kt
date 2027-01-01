package kr.co.chagok

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.lifecycle.lifecycleScope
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
import kr.co.chagok.ui.common.AddFab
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
import kr.co.chagok.ui.lock.AppLock
import kr.co.chagok.ui.lock.LockScreen

/** FragmentActivity: 본인 확인(BiometricPrompt, 앱 잠금 등)에 필요 */
class MainActivity : FragmentActivity() {
    private val vm: LedgerViewModel by viewModels()

    private var stoppedAt = 0L

    override fun onPause() {
        super.onPause()
        dayTick?.cancel(); dayTick = null
    }

    override fun onStop() {
        super.onStop()
        kr.co.chagok.widget.Widgets.refresh(this)
        if (isChangingConfigurations || AppLock.ignore()) return
        stoppedAt = android.os.SystemClock.elapsedRealtime()
        // "바로"는 나가는 순간 잠가서 최근 앱 미리보기에도 잠금 화면이 보이게
        if (vm.settings.lockOn && vm.settings.lockDelay == 0 && AppLock.deviceSecure(this)) vm.locked.value = true
    }

    override fun onStart() {
        super.onStart()
        val now = android.os.SystemClock.elapsedRealtime()
        if (AppLock.ignore(now)) { if (!AppLock.authenticating) AppLock.skipNextAt = 0; stoppedAt = 0; return }
        if (stoppedAt > 0 && AppLock.lockOnReturn(vm.settings.lockOn && AppLock.deviceSecure(this), vm.settings.lockDelay, now - stoppedAt)) vm.locked.value = true
        stoppedAt = 0
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** 위젯 · 알림의 "바로 입력" */
    private fun handle(intent: android.content.Intent?) {
        if (intent?.action == kr.co.chagok.widget.Widgets.ACTION_NEW) {
            vm.requestNew.value = true
            intent.action = android.content.Intent.ACTION_MAIN // 화면 돌려도 다시 열리지 않게
            androidx.core.app.NotificationManagerCompat.from(this).cancel(kr.co.chagok.remind.Reminder.NOTIFICATION_ID)
        }
    }

    fun applyHideRecent(on: Boolean) {
        if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    /** 켜 둔 채 자정을 넘기면 화면 날짜를 오늘로 */
    private var dayTick: kotlinx.coroutines.Job? = null

    override fun onResume() {
        super.onResume()
        vm.rollDay()
        dayTick?.cancel()
        dayTick = lifecycleScope.launch {
            while (true) {
                val now = java.time.LocalDateTime.now()
                val next = now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(1)
                kotlinx.coroutines.delay(java.time.Duration.between(now, next).toMillis())
                vm.rollDay()
            }
        }
        // 알림 모으기: 끊긴 채 "모으는 중"으로 남지 않게 매번 다시 연결 요청
        kr.co.chagok.collect.Collector.ensureBound(this)
        // 그날이 온 정기 · 반복 · 할부 회차 입력
        vm.processDue()
        // 기록 알림 · 자정 위젯 알람 다시 맞춤
        kr.co.chagok.remind.Reminder.schedule(this)
        // 가족 가계부: 오늘 기준으로 정기지출 다음 날 올리고 맞추기 (가족이 아니면 아무것도 안 함)
        (application as ChagokApp).family.start()
    }

    /** 앱에서 고른 화면 모드를 시스템에도 알려, 다음 실행 때 시스템 시작 화면(바탕색)도 같은 모드로 (안드로이드 12+) */
    private fun applyNightMode(theme: String) {
        if (android.os.Build.VERSION.SDK_INT < 31) return
        runCatching {
            val ui = getSystemService(android.app.UiModeManager::class.java) ?: return
            val want = when (theme) { "dark" -> android.app.UiModeManager.MODE_NIGHT_YES; "light" -> android.app.UiModeManager.MODE_NIGHT_NO; else -> android.app.UiModeManager.MODE_NIGHT_AUTO }
            // 같은 값을 다시 넣지 않게 마지막으로 넣은 값을 기억 (바뀔 때만 화면이 다시 그려짐)
            val prefs = getSharedPreferences("moa_ui", MODE_PRIVATE)
            if (prefs.getInt("night_mode", -1) != want) { ui.setApplicationNightMode(want); prefs.edit().putInt("night_mode", want).apply() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        applyHideRecent(vm.settings.hideRecent)
        applyNightMode(vm.settings.theme)
        handle(intent)
        setContent {
            var theme by remember { mutableStateOf(vm.settings.theme) }
            var intro by rememberSaveable { mutableStateOf(true) }
            ChagokTheme(theme) {
                val locked by vm.locked.collectAsStateWithLifecycle()
                val fam by (application as ChagokApp).family.ui.collectAsStateWithLifecycle()
                val authors = remember(fam.inFamily, fam.members) {
                    if (!fam.inFamily || fam.members.size < 2) emptyMap() else fam.members.mapIndexed { i, m ->
                        m.uid to kr.co.chagok.ui.common.Author(m.name.take(1).ifEmpty { "?" }, androidx.compose.ui.graphics.Color(kr.co.chagok.family.Family.COLORS[i % kr.co.chagok.family.Family.COLORS.size]), m.name)
                    }.toMap()
                }
                val ownership = remember(fam.inFamily, fam.user, fam.members, fam.ownerUid) {
                    kr.co.chagok.data.Ownership(if (fam.inFamily) fam.user?.uid ?: "" else "", fam.members.associate { it.uid to it.name }, fam.ownerUid)
                }
                androidx.compose.runtime.CompositionLocalProvider(kr.co.chagok.ui.common.LocalAuthors provides authors, kr.co.chagok.ui.common.LocalOwnership provides ownership) {
                Box(Modifier.fillMaxSize()) {
                    AppRoot(vm, onHideRecent = ::applyHideRecent) { theme = it; applyNightMode(it) }
                    // 잠긴 동안 내용이 비치지 않게 코랄로 덮고, 그 위에 잠금 창 (열려 있던 창들보다 위)
                    if (locked) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFF25B50)))
                    if (intro) Intro(full = !vm.settings.introSeen) { vm.settings.introSeen = true; intro = false }
                }
                if (locked && !intro) androidx.compose.ui.window.Dialog(onDismissRequest = { moveTaskToBack(true) },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
                    LockScreen(onUnlock = { vm.locked.value = false }, onLeave = { moveTaskToBack(true) })
                }
                }
            }
        }
    }
}

/** 화면 전환: 하단 탭 + 입력 화면 */
@Composable
fun AppRoot(vm: LedgerViewModel, onHideRecent: (Boolean) -> Unit = {}, onThemeChange: (String) -> Unit) {
    val c = LocalAppColors.current
    val started by vm.started.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    // 페이지: 0 홈 · 1 달력(가계부) · 2 통계 · 3 자산. 더보기는 홈 위 ⚙ 로 여는 화면
    val startPage = remember { if (vm.settings.startScreen == "calendar") 1 else 0 }
    var tab by rememberSaveable { mutableStateOf(startPage) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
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
    // 홈의 정기지출 줄을 누르면 여는 회차 창 (0.46.0)
    var occurrence by remember { mutableStateOf<Pair<kr.co.chagok.data.ScheduleEntity, java.time.LocalDate>?>(null) }
    var mergeAsk by remember { mutableStateOf<kr.co.chagok.collect.EntryMerge.Plan?>(null) }
    var assetView by remember { mutableStateOf(vm.settings.assetView) }
    var budgetOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var lockOpen by rememberSaveable { mutableStateOf(false) }
    var remindOpen by rememberSaveable { mutableStateOf(false) }
    var familyOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val requestNew by vm.requestNew.collectAsStateWithLifecycle()
    // 위젯 · 알림 "바로 입력": 열려 있던 화면을 닫고 입력 화면
    LaunchedEffect(requestNew) {
        if (requestNew && started) {
            vm.requestNew.value = false
            moreOpen = false; budgetOpen = false; lockOpen = false; remindOpen = false; familyOpen = false; settingsOpen = false; searchOpen = false; managingCategories = false; collectOpen = false; inboxOpen = false
            recurOpen = false; scheduleNew = false; scheduleEdit = null; installmentId = 0L; assetCreating = false; assetEditing = null
            inboxDraft = null; confirmRun = null; occurrence = null; editing = null
            vm.goToday(); creating = true
        }
    }
    val context0 = androidx.compose.ui.platform.LocalContext.current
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
    if ((scheduleNew || scheduleEdit != null) && editing == null) {
        kr.co.chagok.ui.recur.ScheduleEditor(vm, scheduleEdit, onEditEntry = { editing = it }, onConfirm = { s, d -> confirmRun = s to d }) { scheduleNew = false; scheduleEdit = null }; return
    }
    if (installmentId != 0L && editing == null) { kr.co.chagok.ui.recur.InstallmentDetail(vm, installmentId, onClose = { installmentId = 0L }, onEdit = { editing = it }); return }
    // 회차 창 (홈 · 정기·할부 일정 줄 공용)
    val occurrenceSheet: @Composable () -> Unit = {
        occurrence?.let { (sc, d) ->
            kr.co.chagok.ui.recur.OccurrenceSheet(vm, sc, d, onLinked = { t -> occurrence = null; android.widget.Toast.makeText(context0, t, android.widget.Toast.LENGTH_SHORT).show() },
                onEdit = { occurrence = null; confirmRun = sc to d }, onDismiss = { occurrence = null })
        }
    }
    if (recurOpen && !creating && editing == null) {
        Box(Modifier.fillMaxSize()) {
            kr.co.chagok.ui.recur.RecurScreen(vm, onBack = { recurOpen = false }, onSchedule = { s -> if (s == null) scheduleNew = true else scheduleEdit = s },
                onInstallment = { installmentId = it.id }, onConfirm = { s, d -> confirmRun = s to d }, onNewEntry = { creating = true },
                onOccurrence = { s, d -> occurrence = s to d })
            occurrenceSheet()
            EntryLinkBar(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp))
        }
        return
    }
    if (collectOpen) { CollectSettings(vm, onBack = { collectOpen = false }, onHistory = { collectOpen = false; inboxOpen = true }); return }
    if (inboxOpen) { InboxScreen(vm, onBack = { inboxOpen = false }, onSettings = { collectOpen = true }, onEdit = { item, e -> inboxDraft = item to e }); return }
    if (budgetOpen) { kr.co.chagok.ui.budget.BudgetScreen(vm, onRecur = { recurOpen = true }) { budgetOpen = false }; return }
    if (familyOpen) { kr.co.chagok.ui.family.FamilyScreen((context0.applicationContext as ChagokApp).family, onRestore = { text, done -> vm.importBackup(text) { done(it.isSuccess) } }) { familyOpen = false }; return }
    if (remindOpen) { kr.co.chagok.ui.remind.ReminderSettings(vm) { remindOpen = false }; return }
    if (lockOpen) { kr.co.chagok.ui.lock.LockSettings(vm, onBack = { lockOpen = false }, onHideRecent = onHideRecent); return }
    if (settingsOpen) { kr.co.chagok.ui.more.SettingsScreen(vm, onThemeChange, onAssetView = { assetView = it }, onLock = { lockOpen = true }, onRemind = { remindOpen = true }) { settingsOpen = false }; return }
    if (searchOpen && !creating && editing == null) { kr.co.chagok.ui.search.SearchScreen(vm, onBack = { searchOpen = false }) { editing = it }; return }
    if (creating || editing != null) {
        // 달력 탭에서 날짜를 골라 둔 채 + 를 누르면 그날로
        EntryEditor(vm, editing, remember(creating, editing) { vm.newEntryDate(if (tab == 1 && view.tab == 1) view.selected else null) }) { creating = false; editing = null }
        return
    }
    if (moreOpen) {
        BackHandler { moreOpen = false }
        Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                kr.co.chagok.ui.common.IconButton(kr.co.chagok.ui.common.Icons.Left, "뒤로", { moreOpen = false }, size = 48.dp)
            }
            MoreScreen(vm, WindowInsets.navigationBars.asPaddingValues(), onCategories = { managingCategories = true }, onCollect = { collectOpen = true }, onRecur = { recurOpen = true },
                onBudget = { budgetOpen = true }, onFamily = { familyOpen = true }, onSettings = { settingsOpen = true }, onAssets = { moreOpen = false; tab = 3 })
        }
        return
    }
    // 좌우로 끌면 다른 탭으로 (홈 ↔ 달력 ↔ 통계 ↔ 자산)
    val pager = rememberPagerState(initialPage = tab) { 4 }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { tab = it } }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val lastDeleted by vm.lastDeleted.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    BackHandler(pager.currentPage != startPage && selection.isEmpty()) { scope.launch { pager.animateScrollToPage(startPage) } }
    BackHandler(selection.isNotEmpty()) { vm.clearSelection() }
    // 되돌리기 줄은 5초 뒤 사라짐
    // 확실한 정기지출 알림은 알아서 연결 (0.46.0): 알려만 줌. 알림 → 처리 완료에서 되돌리기
    LaunchedEffect(Unit) {
        vm.autoLinked.collect { names ->
            val t = if (names.size == 1) "'${names[0]}' 정기지출을 알림과 연결했어요" else "정기지출 ${names.size}건을 알림과 연결했어요"
            android.widget.Toast.makeText(context, t, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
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
                    0 -> kr.co.chagok.ui.home.Dashboard(vm, bottom, onSearch = { vm.search.value = kr.co.chagok.ui.search.SearchQuery(); searchOpen = true },
                        onInbox = { inboxOpen = true }, onMore = { moreOpen = true }, onBudget = { budgetOpen = true }, onRecur = { recurOpen = true },
                        onOccurrence = { p -> val sc = p.schedule; if (sc != null) occurrence = sc to p.date else recurOpen = true },
                        onAllEntries = { vm.setTab(0); scope.launch { pager.animateScrollToPage(1) } }) { editing = it }
                    1 -> HomeScreen(vm, bottom, onInbox = { inboxOpen = true }, onSearch = { vm.search.value = kr.co.chagok.ui.search.SearchQuery(); searchOpen = true }, onBudget = { budgetOpen = true }) { editing = it }
                    2 -> StatsScreen(vm, bottom, onRecur = { recurOpen = true }) { editing = it }
                    else -> AssetsScreen(vm, bottom, assetView == "cards") { a -> if (a == null) assetCreating = true else assetEditing = a }
                }
            }
        }
        occurrenceSheet()
        if (selection.isNotEmpty()) {
            SelectionBar(data.entries.filter { it.id in selection }, onCopy = {
                vm.copySelectedToToday { n -> android.widget.Toast.makeText(context, "${n}건을 오늘 날짜로 복사했어요", android.widget.Toast.LENGTH_SHORT).show() }
            }, onDelete = { vm.deleteSelected() }, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                people = kr.co.chagok.ui.common.LocalOwnership.current.let { own ->
                    if (own.canReassign) own.names.entries.sortedBy { it.key != own.me }.map { it.key to (it.value.ifBlank { "이름 없음" } + if (it.key == own.me) " (나)" else "") } else emptyList()
                },
                onReassign = { uid, name ->
                    vm.reassignSelected(uid, name) { n -> if (n == 0) android.widget.Toast.makeText(context, "모두 이미 $name 내역이에요", android.widget.Toast.LENGTH_SHORT).show() }
                },
                onMerge = {
                    when (val p = vm.mergePlan()) {
                        is kr.co.chagok.collect.EntryMerge.Plan -> mergeAsk = p
                        else -> android.widget.Toast.makeText(context, p.toString(), android.widget.Toast.LENGTH_SHORT).show()
                    }
                })
        } else {
            // 기록은 달력 탭 오른쪽 아래 + 버튼 (0.52.0)
            if (pager.currentPage == 1) AddFab({ creating = true }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 18.dp, bottom = 77.dp))
            FloatingNav(pager.currentPage, { scope.launch { pager.animateScrollToPage(it) } }, Modifier.align(Alignment.BottomCenter))
        }
        androidx.compose.animation.AnimatedVisibility(lastDeleted.isNotEmpty(), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp),
            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()) {
            UndoBar(lastDeleted.size, onUndo = { vm.undoDelete() })
        }
        if (lastDeleted.isEmpty()) EntryLinkBar(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp))
        ReassignBar(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp))
        MergeBar(vm, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp))
        mergeAsk?.let { p -> MergeSheet(p, onDismiss = { mergeAsk = null }) { vm.merge(p); mergeAsk = null } }
    }
    }
}

/** 합치기 확인 (0.57.0): 합계 · 바탕 내역의 날짜 · 분류 · 결제수단 · 이어 붙인 메모 */
@Composable
private fun MergeSheet(p: kr.co.chagok.collect.EntryMerge.Plan, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = LocalAppColors.current
    val b = p.base
    val d = runCatching { java.time.LocalDate.parse(b.date) }.getOrNull()
    val names = LocalAssetNames.current
    val kindName = if (b.kind == kr.co.chagok.data.Kind.TRANSFER) "이체" else b.category.substringAfterLast(" › ").ifBlank { "미분류" }
    kr.co.chagok.ui.common.BudSheet(onDismiss, "${p.rest.size + 1}건을 하나로 합칠까요?") {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(c.card2).padding(horizontal = 16.dp, vertical = 6.dp)) {
            @Composable fun line(k: String, v: String) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Text(k, color = c.sub, fontSize = 14.sp)
                androidx.compose.material3.Text(v, color = c.ink, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f).padding(start = 12.dp))
            }
            line("금액", kr.co.chagok.ui.common.num(p.merged.amount) + "원")
            line("날짜", d?.let { "${it.monthValue}월 ${it.dayOfMonth}일" } ?: b.date)
            line("분류", kindName)
            line(if (b.kind == kr.co.chagok.data.Kind.TRANSFER) "보낸 자산" else "결제수단", names[b.account] ?: b.account)
            if (p.merged.memo.isNotBlank()) line("메모", p.merged.memo)
        }
        if (p.left > 0) androidx.compose.material3.Text("정기지출 · 할부 내역 ${p.left}건은 빼고 합쳐요.", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
        kr.co.chagok.ui.common.SheetButtons("합치기", onConfirm = onConfirm, onCancel = onDismiss)
    }
}

/** 합친 직후 6초 동안 되돌리기 줄 */
@Composable
private fun MergeBar(vm: LedgerViewModel, modifier: Modifier) {
    val last by vm.lastMerged.collectAsStateWithLifecycle()
    LaunchedEffect(last) { if (last != null) { kotlinx.coroutines.delay(6000); vm.lastMerged.value = null } }
    last?.let { p -> kr.co.chagok.ui.home.ActionBar("${p.rest.size + 1}건을 하나로 합쳤어요", "되돌리기", "합치기 되돌리기", modifier) { vm.undoMerge() } }
}

/** 쓴 사람을 한꺼번에 바꿨을 때 (0.50.0): 6초 동안 되돌리기 줄 */
@Composable
private fun ReassignBar(vm: LedgerViewModel, modifier: Modifier) {
    val last by vm.lastReassigned.collectAsStateWithLifecycle()
    LaunchedEffect(last) { if (last.first.isNotEmpty()) { kotlinx.coroutines.delay(6000); vm.lastReassigned.value = emptyList<kr.co.chagok.data.EntryEntity>() to "" } }
    if (last.first.isNotEmpty()) kr.co.chagok.ui.home.ActionBar("${last.first.size}건을 ${last.second} 내역으로 바꿨어요", "되돌리기", "작성자 되돌리기", modifier) { vm.undoReassign() }
}

/** 이미 적은 내역을 정기지출과 알아서 연결했을 때 (0.48.0): 6초 동안 되돌리기 줄 */
@Composable
private fun EntryLinkBar(vm: LedgerViewModel, modifier: Modifier) {
    val links by vm.lastEntryLinks.collectAsStateWithLifecycle()
    LaunchedEffect(links) { if (links.isNotEmpty()) { kotlinx.coroutines.delay(6000); vm.lastEntryLinks.value = emptyList() } }
    if (links.isEmpty()) return
    val one = links[0]
    val title = one.entry.note.ifBlank { one.entry.counterparty.ifBlank { "내역" } }
    val text = if (links.size == 1) "'$title' 내역을 ${kr.co.chagok.ui.family.josa(one.schedule.name, "으로", "로")} 연결했어요" else "내역 ${links.size}건을 정기지출과 연결했어요"
    val context = androidx.compose.ui.platform.LocalContext.current
    kr.co.chagok.ui.home.ActionBar(text, "되돌리기", "정기지출 연결 되돌리기", modifier) {
        vm.undoEntryLinks(links)
        android.widget.Toast.makeText(context, "연결을 되돌렸어요", android.widget.Toast.LENGTH_SHORT).show()
    }
}
