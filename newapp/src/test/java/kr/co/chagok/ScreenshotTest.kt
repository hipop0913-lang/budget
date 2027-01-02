package kr.co.chagok

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** 기기 없이 새 앱 화면을 PNG로 저장 (예시 백업을 불러온 상태) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val dir = File(System.getProperty("shot.dir")!!).also { it.mkdirs() }

    private fun seed() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.backup.import(File(dir.parentFile, "legacy-sample.json").readText(), app.settings)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { kr.co.chagok.data.CategorySplit.run(app.db) } // 앱에서는 백업을 불러오면 바로 정리됨
        app.settings.assetView = "list"
        app.settings.startScreen = "calendar" // 예전 화면 흐름 그대로 (쓰던 사람 기본값)
        app.settings.calendarView = "month"
        // 꾸민 자산 예시
        val dao = app.db.dao()
        val a = dao.allAssets().associateBy { it.name }
        dao.saveAssets(listOf(
            a.getValue("체크카드").copy(bankName = "국민", color = 1, last4 = "5678", payAccount = "은행"),
            a.getValue("신용카드").copy(name = "생활 신용카드", bankName = "현대", color = 0, border = 3, last4 = "1234", payDay = 25, payAccount = "은행"),
            a.getValue("은행").copy(name = "생활비통장", bankName = "농협", color = 3, openingBalance = 2_100_000),
            a.getValue("저축통장").copy(bankName = "카카오뱅크", color = 5, openingBalance = 6_300_000),
        ))
        dao.moveAccount("신용카드", "생활 신용카드"); dao.moveAccount("은행", "생활비통장"); dao.moveToAccount("은행", "생활비통장")
    }

    /** 더보기 항목: 스크롤해서 보이게 한 뒤 누르기 (항목이 늘어도 되게) */
    private fun tapMore(text: String) {
        rule.onNodeWithText(text).performScrollTo()
        settle()
        rule.onNodeWithText(text).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
    }

    /** 하단 메뉴 탭으로 이동. 더보기 · 설정 같은 화면이 덮고 있으면 뒤로 나와서 */
    private fun tabTo(name: String) {
        val m = androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab) and
            (androidx.compose.ui.test.hasContentDescription(name) or androidx.compose.ui.test.hasContentDescription("$name, 선택됨"))
        repeat(4) {
            if (rule.onAllNodes(m).fetchSemanticsNodes().isEmpty()) { rule.onAllNodesWithContentDescription("뒤로")[0].performClick(); settle() }
        }
        rule.onAllNodes(m).onLast().performClick()
        settle()
    }

    /** 0.30.0: 더보기는 홈 위 ⚙ 로 */
    private fun openMore() {
        tabTo("홈")
        rule.onNodeWithContentDescription("더보기", substring = true).performClick()
        settle()
    }

    private fun settle() {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(800)
        rule.waitForIdle()
    }

    /** 홈 · 달력 두 탭에 같은 알림 카드가 있어서, 화면에 보이는 쪽을 누름 */
    private fun openInboxBanner() {
        val w = rule.activity.resources.displayMetrics.widthPixels
        val nodes = rule.onAllNodesWithContentDescription("눌러서 확인", substring = true)
        val all = nodes.fetchSemanticsNodes()
        val i = all.indexOfFirst { it.boundsInRoot.left >= 0f && it.boundsInRoot.right <= w && it.boundsInRoot.width > 0f }
        nodes[i].performClick()
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val w = root.resources.displayMetrics.widthPixels
        val h = root.resources.displayMetrics.heightPixels
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun flow(prefix: String) {
        seed()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        // 예시 자료가 2026년 11월이라 그 달로 이동
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        shot("$prefix-list")
        // 이번 달로 가면 맨 위에 오늘 카드 (0.41.0)
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.now()) }
        shot("$prefix-today")
        rule.onNodeWithText("오늘은 아직 없어요").assertExists()
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        // D-2: 꾹 눌러 여러 건 선택 → 삭제 → 되돌리기
        // 꾹 누르기 (Robolectric 은 손가락 꾹 누르기 시간을 못 흘려서 같은 동작을 접근성 동작으로 실행)
        rule.onNodeWithContentDescription("장보기", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        settle()
        rule.onNodeWithContentDescription("11월 급여", substring = true).performClick()
        settle()
        shot("$prefix-select")
        rule.onNodeWithContentDescription("2건 삭제").performClick()
        settle()
        shot("$prefix-undo")
        rule.onNodeWithContentDescription("삭제 되돌리기").performClick()
        settle()
        rule.runOnIdle { vm.setTab(1); vm.select(java.time.LocalDate.of(2026, 11, 8)) }
        shot("$prefix-calendar")
        rule.runOnIdle { vm.setTab(3) }
        shot("$prefix-settlement")
        tabTo("달력") // 0.52.0: 기록은 달력 탭 + 버튼
        rule.onNodeWithContentDescription("내역 추가").performClick()
        shot("$prefix-editor")
        // 계산기
        listOf("숫자 1", "숫자 2").forEach { rule.onNodeWithContentDescription(it).performClick() }
        shot("$prefix-editor-amount") // 입력 막대는 숫자 뒤, "원" 앞
        listOf("숫자 00", "숫자 0", "더하기", "숫자 3", "숫자 5", "숫자 00").forEach { rule.onNodeWithContentDescription(it).performClick() }
        shot("$prefix-editor-calc")
        // 포인트 · 할인: 금액 줄 오른쪽에서 펼침
        rule.onNodeWithContentDescription("포인트 · 할인 넣기").performClick()
        listOf("숫자 5", "숫자 00").forEach { rule.onNodeWithContentDescription(it).performClick() }
        settle()
        rule.onNodeWithText("총액 16,000원 (결제액 + 포인트)").assertExists()
        shot("$prefix-editor-points")
        rule.onNodeWithContentDescription("키패드 닫기").performClick()
        // S-1 추천 → S-3 지난번 기록
        rule.onNodeWithContentDescription("내용").performClick()
        settle()
        shot("$prefix-editor-note") // 빈 칸을 누르면 안내 글자가 입력 막대 뒤로 비켜남
        rule.onNodeWithContentDescription("내용").performTextInput("장")
        settle()
        shot("$prefix-suggest")
        rule.onNodeWithContentDescription("추천 장보기").performClick()
        settle()
        shot("$prefix-fill")
        rule.onNodeWithContentDescription("입력 닫기").performClick()
        // 자산: 목록형 → 카드 넘기기 → 뒤집기
        // 이전 테스트 설정이 남아 있을 수 있어 목록형으로 맞춤
        openMore()
        settle()
        tapMore("설정")
        tapMore("자산 화면")
        rule.onNodeWithText("목록형").performClick()
        settle()
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tabTo("자산")
        settle()
        shot("$prefix-assets-list")
        // ⑤ 내역이 있는 자산 삭제 → 세 가지 선택
        rule.onAllNodesWithText("저축통장")[0].performClick()
        settle()
        rule.onNodeWithContentDescription("삭제").performClick()
        settle()
        shotOverlay("$prefix-asset-delete3")
        rule.onNodeWithText("취소").performClick()
        rule.onNodeWithContentDescription("수정").performClick() // 시트 닫고 수정 화면
        settle()
        rule.onNodeWithContentDescription("닫기").performClick()
        settle()
        openMore()
        settle()
        tapMore("설정")
        tapMore("자산 화면")
        rule.onNodeWithText("카드 넘기기").performClick()
        settle()
        shot("$prefix-setting-assets")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tapMore("테마")
        shot("$prefix-setting-theme")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tapMore("백업에 영수증 사진")
        shot("$prefix-setting-photos")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        rule.onNodeWithText("카드 넘기기").assertExists()
        shot("$prefix-settings")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        shot("$prefix-more")
        tabTo("자산")
        settle()
        shot("$prefix-assets-cards")
        rule.onNodeWithContentDescription("체크카드 카드, 눌러서 뒷면 보기").performClick()
        settle()
        shot("$prefix-assets-flip")
        // ① 상세 창
        rule.onNodeWithContentDescription("체크카드 자세히").performClick()
        settle()
        shotOverlay("$prefix-asset-detail")
        rule.onNodeWithContentDescription("수정").performClick()
        settle()
        shot("$prefix-asset-edit")
        // 카드도 은행처럼: 카드사 표시를 누르면 카드사 · 색 · 테두리 창
        rule.onNodeWithContentDescription("카드사 국민, 눌러서 바꾸기").performClick()
        settle()
        shotOverlay("$prefix-card-sheet")
        rule.onNodeWithText("완료").performScrollTo().performClick()
        settle()
        // ④ 아래 숨기기·삭제 → ⑤ 삭제 확인
        rule.onNodeWithContentDescription("자산 삭제").performScrollTo().performClick()
        settle()
        shotOverlay("$prefix-asset-delete")
        rule.onNodeWithText("취소").performClick()
        rule.onNodeWithContentDescription("닫기").performClick()
        // ② 편집 모드
        rule.onNodeWithContentDescription("자산 편집").performClick()
        settle()
        shot("$prefix-assets-editmode")
        rule.onNodeWithContentDescription("편집 끝내기").performClick()
        // ③ 추가
        rule.onNodeWithContentDescription("자산 추가").performClick()
        rule.onNodeWithContentDescription("은행 고르기, 눌러서 바꾸기").performClick()
        settle()
        rule.onNodeWithContentDescription("농협").performClick()
        rule.onNodeWithContentDescription("그린").performClick()
        settle()
        shotOverlay("$prefix-asset-bank-sheet")
        rule.onNodeWithText("완료").performClick()
        rule.onNodeWithContentDescription("이름").performTextInput("월급통장")
        settle()
        shot("$prefix-asset-add-bank")
        rule.onNodeWithContentDescription("닫기").performClick()
        // 입력 화면 자산 고르기 (아이콘, 잔액 없음)
        tabTo("달력") // 0.52.0: 기록은 달력 탭 + 버튼
        rule.onNodeWithContentDescription("내역 추가").performClick()
        settle()
        rule.onNodeWithContentDescription("자산").performClick()
        settle()
        shotOverlay("$prefix-assetpicker")
        rule.onNodeWithContentDescription("체크카드", substring = true).performClick()
        // 날짜: 아래에서 올라오는 달력, 한 번 누르면 정해짐
        rule.onNodeWithContentDescription("일시").performClick()
        settle()
        shotOverlay("$prefix-datepicker")
        rule.onNodeWithContentDescription(", 오늘", substring = true).performClick()
        settle()
        assert(rule.onAllNodesWithText("날짜를 누르면 바로 정해져요").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithContentDescription("입력 닫기").performClick()
        settle()
        // 분류 관리
        openMore()
        settle()
        rule.onNodeWithText("분류 관리").performClick()
        settle()
        rule.onAllNodesWithContentDescription("하위 분류 펼치기")[0].performClick()
        settle()
        shot("$prefix-categories")
        rule.onAllNodesWithText("식비")[0].performClick()
        settle()
        shotOverlay("$prefix-category-edit")
    }

    /** 앱 화면 위에 아래 시트(별도 창)를 겹쳐 그린다 */
    private fun shotOverlay(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        val wmg = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val list = Class.forName("android.view.WindowManagerGlobal").getDeclaredField("mViews").apply { isAccessible = true }.get(wmg) as List<android.view.View>
        val w = rule.activity.resources.displayMetrics.widthPixels
        val h = rule.activity.resources.displayMetrics.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        rule.activity.window.decorView.draw(canvas)
        val top = list.last()
        canvas.save()
        canvas.translate(((w - top.width) / 2).toFloat(), (h - top.height).toFloat())
        top.draw(canvas)
        canvas.restore()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 대화상자는 별도 창이라 그 창을 그린다 */
    private fun shotDialog(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        val wmg = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val list = Class.forName("android.view.WindowManagerGlobal").getDeclaredField("mViews").apply { isAccessible = true }.get(wmg) as List<android.view.View>
        val root = list.last()
        val w = rule.activity.resources.displayMetrics.widthPixels
        val h = rule.activity.resources.displayMetrics.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF555555.toInt())
        canvas.save()
        canvas.translate(((w - root.width) / 2).toFloat(), ((h - root.height) / 2).toFloat())
        root.draw(canvas)
        canvas.restore()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 알림 보관함: 배너 → 확인할 거래 알림 → 중복 경고, 모으기 설정 */
    private fun inboxFlow(prefix: String) {
        seed()
        runBlocking {
            val app = RuntimeEnvironment.getApplication() as ChagokApp
            val dao = app.db.dao()
            val now = System.currentTimeMillis()
            app.db.openHelper.writableDatabase.execSQL("DELETE FROM inbox") // 앞 테스트 자료 지우기
            suspend fun add(pkg: String, name: String, body: String, at: Long, party: String, kind: String, amount: Long, date: String) =
                dao.offerInbox(kr.co.chagok.data.InboxEntity(fingerprint = "$pkg$at", pkg = pkg, appName = name, title = name, body = body, postedAt = at,
                    kind = kind, amount = amount, party = party, date = date, time = "12:41", dateFromText = true))
            add("com.kb", "KB국민카드", "[KB국민체크] 8,000원 승인\n점심\n12/03 12:41", now - 60_000, "점심", "expense", 8_000, java.time.LocalDate.now().toString())
            add("com.nh", "NH농협", "입금 3,200,000원\n입금자 (주)회사급여", now - 3_600_000, "(주)회사급여", "income", 3_200_000, java.time.LocalDate.now().toString())
            add("com.hd", "현대카드", "[현대카드] 54,320원 일시불 승인\n장보기\n11/08 19:20", now - 86_400_000, "장보기", "expense", 54_320, "2026-11-08")
            add("com.hd", "현대카드", "[현대카드] 12,000원 승인취소 이마트 성수점", now - 90_000_000, "이마트 성수점", "cancel", 12_000, "2026-11-07")
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.now()) }
        settle()
        shot("$prefix-banner")
        openInboxBanner()
        settle()
        shot("$prefix-inbox")
        rule.onNodeWithContentDescription("알림 모으기 설정").performClick()
        settle()
        shot("$prefix-collect")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        // 장보기: 11월 8일 같은 금액 내역이 있어 중복 경고
        rule.onAllNodesWithContentDescription("바로 저장")[2].performScrollTo().performClick()
        settle()
        shotOverlay("$prefix-dup")
    }

    /** 통계 탭 (11월 예시 자료) + 분류 눌러 자세히 */
    private fun statsFlow(prefix: String) {
        seed()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        tabTo("통계")
        settle()
        shot("$prefix-stats")
        rule.onAllNodesWithContentDescription("눌러서 자세히", substring = true)[0].performClick()
        settle()
        shotOverlay("$prefix-stats-cat")
    }

    /** 정기 · 할부 (R-1) + 할부 자세히 + 정기지출 추가 + 입력 화면 할부 */
    /** 0.57.0 합치기 · 내역에서 정기지출 연결 · 정기지출 지난 내역 (예시 데이터) */
    private fun entryLinkFlow(prefix: String) {
        seed()
        val today = java.time.LocalDate.now()
        val ym = java.time.YearMonth.from(today)
        val anchor = minOf(today.dayOfMonth, 28)
        val freeId = runBlocking {
            val app = RuntimeEnvironment.getApplication() as ChagokApp
            val dao = app.db.dao()
            val w = app.db.openHelper.writableDatabase
            listOf("schedules", "schedule_runs", "installments", "installment_parts").forEach { w.execSQL("DELETE FROM $it") }
            val at = { m: Long -> kr.co.chagok.data.Recur.dayIn(ym.minusMonths(m), anchor) }
            val sid = dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "도시가스", amount = 48_000, category = "주거/통신 › 가스비", account = "생활비통장",
                counterparty = "서울도시가스", freq = "monthly", anchor = anchor, startDate = at(4).toString(), nextDate = at(0).toString(), mode = "confirm"))
            val e1 = dao.saveEntry(kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 55_300, category = "주거/통신 › 가스비", note = "도시가스", date = at(1).toString(), account = "생활비통장"))
            val e3 = dao.saveEntry(kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 40_700, category = "주거/통신 › 가스비", note = "도시가스", date = at(3).toString(), account = "생활비통장"))
            dao.saveRun(kr.co.chagok.data.ScheduleRunEntity(sid, at(1).toString(), e1))
            dao.saveRun(kr.co.chagok.data.ScheduleRunEntity(sid, at(2).toString(), -1))
            dao.saveRun(kr.co.chagok.data.ScheduleRunEntity(sid, at(3).toString(), e3))
            dao.saveRun(kr.co.chagok.data.ScheduleRunEntity(sid, at(4).toString(), -1))
            dao.saveEntry(kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 12_000, category = "식비 › 점심식대", note = "점심 1차", date = today.toString(), account = "체크카드", memo = "회사 앞"))
            dao.saveEntry(kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 8_500, category = "식비 › 점심식대", note = "점심 2차", date = today.toString(), account = "체크카드", memo = "커피"))
            dao.saveEntry(kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 48_000, category = "주거/통신 › 가스비", counterparty = "서울도시가스", date = today.toString(), account = "생활비통장"))
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        // ④ 정기지출 지난 내역
        openMore()
        rule.onNodeWithText("정기·할부").performClick()
        settle()
        // 0.58.2: 정기·반복 전체 목록은 접혀 있음 → 펼치고 그 목록으로
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("정기·반복 전체", substring = true))
        rule.onNodeWithText("정기·반복 전체", substring = true).performClick()
        rule.waitForIdle()
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction()).onFirst().performScrollToNode(androidx.compose.ui.test.hasText("정기·반복 1개"))
        settle()
        rule.onAllNodesWithText("도시가스").onLast().performClick()
        settle()
        rule.onNodeWithText("최근 2회 평균").performScrollTo()
        settle()
        assert(rule.onAllNodesWithText("최근 2회 평균").fetchSemanticsNodes().isNotEmpty())
        shot("$prefix-link-history")
        // ③ 내역 편집 화면 정기지출 줄 → 연결하기
        rule.onAllNodesWithContentDescription("뒤로")[0].performClick(); settle()
        tabTo("달력")
        settle()
        val free = vm.data.value.entries.first { it.id == freeId }
        rule.runOnIdle { vm.goToday() }
        settle()
        rule.onAllNodesWithContentDescription("서울도시가스", substring = true).onFirst().performClick()
        settle()
        // 앱이 금액 · 날짜가 같은 회차와 알아서 연결해 둠 → 연결된 모습 → 풀기 → 다시 고르기
        rule.onNodeWithContentDescription("정기지출 연결 풀기").performScrollTo()
        settle()
        shot("$prefix-link-editor-linked")
        rule.onNodeWithContentDescription("정기지출 연결 풀기").performClick()
        settle()
        rule.waitUntil(10_000) { settle(); rule.onAllNodesWithContentDescription("정기지출과 연결하기").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("정기지출과 연결하기").performScrollTo()
        settle()
        shot("$prefix-link-editor")
        rule.onNodeWithContentDescription("정기지출과 연결하기").performClick()
        settle()
        assert(rule.onAllNodesWithText("추천").fetchSemanticsNodes().isNotEmpty())
        shotOverlay("$prefix-link-slots")
        rule.onAllNodesWithText("추천").onFirst().performClick(); settle()
        rule.waitUntil(10_000) { settle(); vm.recurLinkOf(free.id) != null }
        rule.onAllNodesWithContentDescription("입력 닫기").onFirst().performClick(); settle()
        // ① 합치기 (같은 날 점심 두 번)
        val two = vm.data.value.entries.filter { it.note == "점심 1차" || it.note == "점심 2차" }.map { it.id }
        rule.runOnIdle { vm.selectAll(two) }
        settle()
        shot("$prefix-merge-bar")
        rule.onNodeWithContentDescription("고른 내역 하나로 합치기").performClick()
        settle()
        shotOverlay("$prefix-merge-sheet")
    }

    private fun recurFlow(prefix: String) {
        seed()
        runBlocking {
            val app = RuntimeEnvironment.getApplication() as ChagokApp
            val dao = app.db.dao()
            val w = app.db.openHelper.writableDatabase
            listOf("schedules", "schedule_runs", "installments", "installment_parts", "favorites").forEach { w.execSQL("DELETE FROM $it") }
            val today = java.time.LocalDate.now()
            val ym = java.time.YearMonth.from(today)
            fun day(n: Int) = kr.co.chagok.data.Recur.dayIn(ym, n).toString()
            val prev = ym.minusMonths(1)
            dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "적금", kind = kr.co.chagok.data.Kind.TRANSFER, amount = 500_000, account = "생활비통장", toAccount = "저축통장", freq = "monthly", anchor = 1, startDate = prev.atDay(1).toString(), nextDate = prev.atDay(1).toString()))
            dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "넷플릭스", amount = 17_000, category = "문화/여가", account = "생활 신용카드", freq = "monthly", anchor = today.dayOfMonth, startDate = day(today.dayOfMonth), nextDate = day(today.dayOfMonth)))
            dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "통신비", amount = 55_000, category = "주거/통신 › 통신료", account = "생활비통장", freq = "monthly", anchor = 25, startDate = day(25), nextDate = day(25)))
            dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "관리비", amount = 180_000, category = "주거/통신 › 관리비", account = "생활비통장", freq = "monthly", anchor = 31, startDate = prev.atEndOfMonth().toString(), nextDate = prev.atEndOfMonth().toString(), mode = "confirm"))
            dao.saveInstallment(kr.co.chagok.data.InstallmentEntity(name = "노트북", total = 2_390_000, months = 12, startDate = kr.co.chagok.data.Recur.dayIn(ym.minusMonths(2), 10).toString(), category = "문화/여가", account = "생활 신용카드", note = "노트북"))
            dao.saveFavorite(kr.co.chagok.data.FavoriteEntity(name = "점심", amount = 9_500, category = "식비 › 점심식대", account = "체크카드", note = "점심"))
            dao.saveFavorite(kr.co.chagok.data.FavoriteEntity(name = "지하철", amount = 1_450, category = "교통/차량", account = "체크카드", note = "지하철"))
            kr.co.chagok.data.RecurRunner(dao).run()
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        openMore()
        settle()
        rule.onNodeWithText("정기·할부").performClick()
        settle()
        shot("$prefix-recur")
        val tab = { name: String -> androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab) and androidx.compose.ui.test.hasContentDescription(name, substring = true) }
        rule.onNode(tab("정기")).performClick()
        settle()
        shot("$prefix-recur-regular")
        rule.onNode(tab("할부")).performClick()
        settle()
        assert(rule.onAllNodesWithContentDescription("남은 할부", substring = true).fetchSemanticsNodes().isNotEmpty())
        shot("$prefix-recur-installments")
        rule.onNode(tab("전체")).performClick()
        settle()
        // 통계 정기지출 카드 (할부 · 적금은 빠짐) → 접기 → "정기 일정 관리"로 돌아오기
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tabTo("통계")
        settle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.goToday() }
        settle()
        // 0.30.0: 정기지출 카드는 비교 카드들 아래라 스크롤해서
        // 통계 목록 중 정기지출 카드가 든 것을 찾아 스크롤 ('소비 분석' 제목은 날짜에 따라 안 보일 때가 있음)
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToIndexAction() and androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasContentDescription("정기지출", substring = true)))
            .onLast().performScrollToNode(androidx.compose.ui.test.hasContentDescription("정기지출", substring = true))
        settle()
        shot("$prefix-stats-fixed")
        rule.onNodeWithContentDescription("정기지출", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        assert(rule.onAllNodesWithText("정기 일정 관리").fetchSemanticsNodes().isEmpty())
        shot("$prefix-stats-fixed-closed")
        rule.onNodeWithContentDescription("정기지출", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        rule.onNodeWithText("정기 일정 관리").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        rule.onAllNodesWithContentDescription("노트북 할부", substring = true).onFirst().performScrollTo().performClick()
        settle()
        shot("$prefix-installment")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        rule.onNodeWithContentDescription("정기·할부 추가").performClick()
        settle()
        rule.onNodeWithText("정기지출 · 반복 내역").performClick()
        settle()
        rule.onNodeWithContentDescription("일정 이름").performTextInput("통신비")
        settle()
        shot("$prefix-schedule")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        rule.onNodeWithContentDescription("정기·할부 추가").performClick()
        settle()
        rule.onNodeWithText("할부").performClick()
        settle()
        listOf("숫자 1", "숫자 2", "숫자 0", "숫자 00").forEach { rule.onNodeWithContentDescription(it).performClick() }
        rule.onNodeWithContentDescription("자산").performClick()
        settle()
        rule.onNodeWithContentDescription("생활 신용카드", substring = true).performClick()
        settle()
        rule.onNodeWithContentDescription("12개월").performClick()
        settle()
        shot("$prefix-entry-inst")
    }

    /** 예산 (B-1) · 검색 (S-1) · 앱 잠금 설정 */
    private fun extrasFlow(prefix: String) {
        seed()
        runBlocking {
            val app = RuntimeEnvironment.getApplication() as ChagokApp
            val dao = app.db.dao()
            dao.clearBudgets()
            dao.saveBudgets(listOf("" to 2_000_000L, "식비" to 400_000L, "주거/통신" to 300_000L, "교통/차량" to 100_000L, "문화/여가" to 50_000L)
                .map { (c, a) -> kr.co.chagok.data.BudgetEntity("2026-11", c, a) })
            app.settings.recentSearches = listOf("스타벅스", "관리비", "택시")
            // 분류 예산 창의 지난 6개월 (0.53.0): 5~10월 식비 예시
            dao.insertEntries(listOf(5 to 398_000L, 6 to 441_000L, 7 to 476_000L, 8 to 420_000L, 9 to 412_000L, 10 to 455_000L).map { (m, a) ->
                kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = a, category = "식비", note = "장보기", date = "2026-%02d-15".format(m), account = "체크카드")
            })
            // 예산 화면 정기지출 칸: 11월에 들어간 정기 일정 (완료 2 · 확인 필요 1)
            app.db.openHelper.writableDatabase.execSQL("DELETE FROM schedule_runs")
            app.db.openHelper.writableDatabase.execSQL("DELETE FROM schedules")
            listOf(Triple("관리비", 214_000L, 1), Triple("통신료 · 인터넷", 98_000L, 3), Triple("보험료", 308_000L, 25)).forEach { (n, a, d) ->
                dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = n, amount = a, category = "주거/통신", account = "생활 신용카드", anchor = d,
                    startDate = "2026-11-%02d".format(d), nextDate = "2026-11-%02d".format(d),
                    mode = if (d == 25) kr.co.chagok.data.ScheduleMode.CONFIRM else kr.co.chagok.data.ScheduleMode.AUTO))
            }
            kr.co.chagok.data.RecurRunner(dao).run(java.time.LocalDate.of(2026, 11, 30))
            app.db.openHelper.writableDatabase.execSQL("DELETE FROM notes")
            dao.insertNotes(listOf(kr.co.chagok.data.NoteEntity(month = "2026-11", body = "카드 혜택: 현대카드 마트 5% (월 1만원까지)"),
                kr.co.chagok.data.NoteEntity(month = "2026-11", body = "자동차 보험 갱신 12/10, 견적 받아두기"),
                kr.co.chagok.data.NoteEntity(month = "2026-11", body = "이번 달 경조사 2번 — 다음 달은 식비 줄이기")))
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        settle()
        tabTo("홈")
        rule.onNodeWithContentDescription("눌러서 예산 보기", substring = true).performClick() // 홈 지출 카드 (0.51.0)
        settle()
        shot("$prefix-budget")
        // 금액 창 (0.22.0): 아래에서 올라오는 창 + 앱 숫자판
        rule.onNodeWithContentDescription("눌러서 바꾸기", substring = true).performClick()
        settle()
        rule.onNodeWithContentDescription("개월 평균", substring = true).assertExists() // 전체 예산 창도 지난 달 평균 (0.53.1)
        shotOverlay("$prefix-budget-amount")
        rule.onAllNodesWithContentDescription("닫기").onLast().performClick()
        settle()
        // 분류 예산 창: 지난 6개월 평균 한 줄 → 펼치면 달마다 막대 (0.53.0 시안 ②)
        rule.onNodeWithContentDescription("식비 예산 400,000원", substring = true).performScrollTo().performClick()
        settle()
        rule.onNodeWithContentDescription("지난 6개월 평균", substring = true).assertExists()
        shotOverlay("$prefix-budget-past")
        rule.onNodeWithContentDescription("펼치기", substring = true).performClick()
        settle()
        rule.onNodeWithContentDescription("10월", substring = true).assertExists()
        shotOverlay("$prefix-budget-past-open")
        rule.onAllNodesWithContentDescription("닫기").onLast().performClick()
        settle()
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tabTo("달력")
        rule.onAllNodesWithContentDescription("내역 찾기").onLast().performClick() // 홈 · 달력 둘 다 있음 → 달력 쪽
        settle()
        shot("$prefix-search-start")
        rule.onNodeWithContentDescription("찾을 말").performTextInput("장보기")
        settle()
        shot("$prefix-search")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        openMore()
        settle()
        tapMore("설정")
        tapMore("앱 잠금")
        shot("$prefix-lock-settings")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tapMore("매일 기록 알림")
        shot("$prefix-remind")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        tapMore("한 달 시작일")
        shot("$prefix-month-start")
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        rule.onNodeWithContentDescription("뒤로").performClick()
        settle()
        // 월 메모: 결산 탭 아래
        tabTo("달력")
        settle()
        rule.runOnIdle { vm.setTab(3) }
        settle()
        rule.onNodeWithContentDescription("11월 메모 쓰기").performScrollTo()
        settle()
        shot("$prefix-notes")
        rule.onNodeWithContentDescription("11월 메모 쓰기").performClick()
        settle()
        shotOverlay("$prefix-note-edit")
    }

    /** 영수증처럼 보이는 사진 한 장 (테스트용) */
    private fun fakeReceipt(app: ChagokApp, name: String, lines: List<Pair<String, String>>, total: String) {
        val w = 900; val h = 1500
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(bmp)
        cv.drawColor(0xFF8A8F98.toInt())
        val paper = android.graphics.Paint().apply { color = 0xFFFDFCF8.toInt() }
        cv.drawRect(110f, 60f, 790f, 1440f, paper)
        val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt(); textSize = 46f; typeface = android.graphics.Typeface.MONOSPACE }
        val big = android.graphics.Paint(ink).apply { textSize = 64f; isFakeBoldText = true; textAlign = android.graphics.Paint.Align.CENTER }
        cv.drawText("E-MART", 450f, 190f, big)
        ink.textSize = 34f; ink.color = 0xFF666666.toInt()
        cv.drawText("2026-11-08 12:30   POS 03", 170f, 260f, ink)
        val dash = android.graphics.Paint().apply { color = 0xFF999999.toInt(); strokeWidth = 3f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f) }
        cv.drawLine(160f, 300f, 740f, 300f, dash)
        ink.textSize = 40f; ink.color = 0xFF222222.toInt()
        var y = 380f
        val right = android.graphics.Paint(ink).apply { textAlign = android.graphics.Paint.Align.RIGHT }
        lines.forEach { (a, b) -> cv.drawText(a, 170f, y, ink); cv.drawText(b, 730f, y, right); y += 70f }
        cv.drawLine(160f, y - 20f, 740f, y - 20f, dash)
        val tot = android.graphics.Paint(ink).apply { textSize = 52f; isFakeBoldText = true }
        cv.drawText("TOTAL", 170f, y + 60f, tot); cv.drawText(total, 730f, y + 60f, android.graphics.Paint(tot).apply { textAlign = android.graphics.Paint.Align.RIGHT })
        val bar = android.graphics.Paint().apply { color = 0xFF222222.toInt() }
        var x = 200f; var i = 0
        while (x < 700f) { val bw = if (i % 3 == 0) 9f else 4f; cv.drawRect(x, 1250f, x + bw, 1370f, bar); x += bw + 7f; i++ }
        FileOutputStream(File(kr.co.chagok.data.Receipts.dir(app), name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    private fun photoWeekFlow(prefix: String) {
        seed()
        val r1 = "aaaaaaaa-1111-2222-3333-444444444444.jpg"; val r2 = "bbbbbbbb-1111-2222-3333-444444444444.jpg"
        runBlocking {
            val app = RuntimeEnvironment.getApplication() as ChagokApp
            val dao = app.db.dao()
            fakeReceipt(app, r1, listOf("MILK 1L" to "2,980", "EGGS 30" to "8,900", "APPLE" to "12,800", "PORK 600G" to "15,840", "RICE 4KG" to "13,800"), "54,320")
            fakeReceipt(app, r2, listOf("BREAD" to "4,500", "COFFEE" to "3,200"), "7,700")
            val shop = dao.allEntries().single { it.note == "장보기" }
            dao.saveEntry(shop.copy(photoUri = "receipt:$r1\nreceipt:$r2"))
            fun ex(d: String, amt: Long, note: String, cat: String) = kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = amt, category = cat, note = note, date = d, account = "현금")
            dao.insertEntries(listOf(ex("2026-11-09", 8_000, "점심", "식비 › 점심식대"), ex("2026-11-09", 12_400, "택시", "교통/차량"),
                ex("2026-11-10", 4_500, "커피", "식비 › 간식,음료"), ex("2026-11-11", 6_200, "편의점", "식비 › 간식,음료"),
                ex("2026-11-12", 38_000, "저녁 모임", "식비"), ex("2026-11-13", 60_000, "주유", "교통/차량"),
                ex("2026-11-05", 72_000, "마트", "생활비 › 식료품"), ex("2026-11-06", 28_000, "영화", "문화/여가")))
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        settle()
        shot("$prefix-list-dense")
        rule.runOnIdle { vm.setTab(1); vm.select(java.time.LocalDate.of(2026, 11, 8)) }
        settle()
        rule.onNodeWithContentDescription("주간 보기", substring = true).performClick() // 달력 → 주간
        settle()
        org.junit.Assert.assertEquals("week", vm.settings.calendarView)
        shot("$prefix-week")
        rule.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.35f) }
        settle()
        shot("$prefix-week-day")
        rule.onNodeWithContentDescription("장보기", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        rule.onNodeWithContentDescription("영수증 사진 1, 눌러서 크게 보기").performScrollTo()
        settle(); Thread.sleep(600); settle()
        shot("$prefix-editor-photos")
        rule.onNodeWithContentDescription("영수증 사진 1, 눌러서 크게 보기").performClick()
        settle(); Thread.sleep(600); settle()
        shotOverlay("$prefix-photo-view")
        rule.onNodeWithContentDescription("크게 보기 닫기").performClick()
        settle()
        rule.onNodeWithContentDescription("영수증 사진 넣기").performClick()
        settle()
        shotOverlay("$prefix-photo-add")
        (RuntimeEnvironment.getApplication() as ChagokApp).settings.calendarView = "month"
    }

    @Test fun photoWeek() = photoWeekFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun photoWeekDark() = photoWeekFlow("dark")

    /** 일시불로 저장한 카드 내역을 수정에서 할부로 바꾸기 */
    private fun editInstallmentFlow(prefix: String) {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        runBlocking {
            app.db.dao().insertEntries(listOf(kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 1_200_000, category = "생활비",
                note = "노트북", date = "2026-11-20", account = "생활 신용카드", memo = "보증 2년")))
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        settle()
        rule.onNodeWithContentDescription("노트북", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        rule.onNodeWithContentDescription("3개월").performClick()
        settle()
        shot("$prefix-edit-installment")
        rule.onNodeWithText("저장하기").performClick()
        settle()
        // 저장은 비동기라 할부가 생길 때까지 기다림
        repeat(50) { if (runBlocking { app.db.dao().allEntries().any { it.note == "노트북 (1/3)" && it.memo.isNotEmpty() } }) return@repeat; Thread.sleep(100); settle() }
        runBlocking {
            val dao = app.db.dao()
            val all = dao.allEntries()
            org.junit.Assert.assertTrue(all.none { it.note == "노트북" && it.amount == 1_200_000L })
            val plan = dao.allInstallments().single { it.name == "노트북" }
            org.junit.Assert.assertEquals(3, plan.months)
            org.junit.Assert.assertEquals("생활 신용카드", plan.account)
            val first = all.single { it.note == "노트북 (1/3)" }
            org.junit.Assert.assertEquals(400_000L, first.amount)
            org.junit.Assert.assertEquals("보증 2년", first.memo)
        }
        rule.onNodeWithContentDescription("노트북 (1/3)", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle()
        rule.onNodeWithText("3개월 중 1회차 · 전체 1,200,000원").assertExists()
        shot("$prefix-edit-installment-part")
    }

    @Test fun editInstallment() = editInstallmentFlow("light")

    /** 달력 탭 (시안 ② + 많이 쓴 날 표시 C): 펼침 · 접힘 · 많이 쓴 날만 */
    private fun calendarFlow(prefix: String) {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        runBlocking {
            fun ex(d: String, amt: Long, note: String, cat: String) = kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = amt, category = cat, note = note, date = d, account = "현금")
            app.db.dao().insertEntries(listOf(ex("2026-11-09", 8_000, "점심", "식비 › 점심식대"), ex("2026-11-12", 38_000, "저녁 모임", "식비"),
                ex("2026-11-13", 60_000, "주유", "교통/차량"), ex("2026-11-18", 129_000, "전기포트 · 청소기", "생활비"), ex("2026-11-21", 85_000, "회식", "식비"),
                ex("2026-11-21", 12_000, "택시", "교통/차량"), ex("2026-11-11", 6_200, "편의점", "식비 › 간식,음료")))
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.setTab(1); vm.select(java.time.LocalDate.of(2026, 11, 12)) }
        settle()
        rule.onNodeWithContentDescription("달력 보기", substring = true).performClick()
        settle()
        shot("$prefix-cal")
        rule.onNodeWithContentDescription("달력 접기").performClick()
        settle()
        shot("$prefix-cal-folded")
        rule.onNodeWithContentDescription("달력 펴기").performClick()
        settle()
        rule.onNodeWithContentDescription("일만 보기", substring = true).performClick()
        settle()
        shot("$prefix-cal-high")
        // 기록 없는 날을 고르면 빈 카드와 같은 주 목록 사이가 띄워져야 함
        rule.onNodeWithContentDescription("일만 보기", substring = true).performClick()
        rule.runOnIdle { vm.select(java.time.LocalDate.of(2026, 11, 16)) }
        settle()
        shot("$prefix-cal-empty")
        rule.onNodeWithText("이 날은 기록이 없어요").assertExists()
    }

    /**
     * 0.30.0 시안 4종 (홈 · 통계 · 입력 · 알림함), 같은 자료.
     * 이번 달 지출 1,284,500원 · 예산 2,500,000원 · 예정 283,500원 → 오늘이 12월 8일이면 51.4% · 남은 1,215,500원 · 실질 932,000원 · 24일 · 하루 38,833원 (명세 3.2 예시)
     * 이전 6개월은 매달 1,125,000원 → +14.2%
     */
    private fun v030Seed() {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        runBlocking {
            val dao = app.db.dao()
            val w = app.db.openHelper.writableDatabase
            listOf("entries", "budgets", "schedules", "schedule_runs", "installments", "installment_parts", "favorites", "inbox").forEach { w.execSQL("DELETE FROM $it") }
            val today = java.time.LocalDate.now()
            val ym = java.time.YearMonth.from(today)
            fun ex(d: java.time.LocalDate, amt: Long, note: String, cat: String, acc: String = "생활 신용카드", party: String = "") =
                kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = amt, category = cat, note = note, counterparty = party, date = d.toString(), account = acc)
            val list = mutableListOf<kr.co.chagok.data.EntryEntity>()
            for (back in 1..6) {
                val m = ym.minusMonths(back.toLong())
                fun d(n: Int) = m.atDay(n)
                list += listOf(ex(d(3), 200_000, "외식", "식비 › 외식"), ex(d(12), 134_000, "장보기", "식비 › 식료품"),
                    ex(d(1), 210_000, "관리비", "고정지출 › 관리비", "생활비통장"), ex(d(5), 145_000, "보험 · 통신", "고정지출 › 통신료", "생활비통장"),
                    ex(d(9), 170_000, "기저귀 · 분유", "육아"), ex(d(14), 142_000, "주유", "교통/차량 › 주유"), ex(d(20), 124_000, "선물", "기타"))
            }
            // 이번 달: 오늘까지 (1~8일, 오늘이 더 앞이면 오늘로)
            fun cur(n: Int) = ym.atDay(minOf(n, today.dayOfMonth))
            list += listOf(
                ex(cur(2), 227_000, "가족 외식", "식비 › 외식"), ex(cur(5), 45_000, "배달", "식비 › 배달/식사"), ex(cur(6), 98_000, "이마트 장보기", "식비 › 식료품", party = "이마트"),
                ex(cur(1), 210_000, "관리비", "고정지출 › 관리비", "생활비통장"), ex(cur(3), 57_000, "통신료", "고정지출 › 통신료", "생활비통장"), ex(cur(4), 100_000, "전기세", "고정지출 › 전기세", "생활비통장"),
                ex(cur(1), 150_000, "어린이집 특활비", "육아", "생활비통장"), ex(cur(7), 65_000, "기저귀", "육아"),
                ex(cur(2), 74_000, "하이패스", "교통/차량"), ex(cur(6), 90_000, "주유", "교통/차량 › 주유", "체크카드"),
                ex(cur(7), 156_000, "조카 선물", "기타"),
                ex(cur(8), 12_500, "점심 식사", "식비 › 외식", "체크카드"),
                kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.INCOME, amount = 3_200_000, category = "급여", note = "12월 급여", date = cur(1).toString(), account = "생활비통장"),
            )
            // 위 이번 달 지출 합: 382,500 + 367,000 + 215,000 + 164,000 + 156,000 = 1,284,500
            dao.insertEntries(list)
            dao.saveBudgets(listOf(kr.co.chagok.data.BudgetEntity(ym.toString(), "", 2_500_000)))
            fun day(n: Int) = kr.co.chagok.data.Recur.dayIn(ym, n).toString()
            // 예정 일정은 늘 오늘 뒤로 (오늘이 10일·15일을 지나도 자동 기록되지 않게)
            val a1 = maxOf(10, today.dayOfMonth + 1); val a2 = maxOf(15, today.dayOfMonth + 2)
            dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "인터넷 요금", amount = 38_500, category = "고정지출 › 통신료", account = "생활비통장", freq = "monthly", anchor = a1, startDate = day(a1), nextDate = day(a1)))
            dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = "보험료", amount = 245_000, category = "고정지출 › 보험료", account = "생활비통장", freq = "monthly", anchor = a2, startDate = day(a2), nextDate = day(a2)))
            val now = System.currentTimeMillis()
            suspend fun add(pkg: String, name: String, body: String, at: Long, party: String, kind: String, amount: Long) =
                dao.offerInbox(kr.co.chagok.data.InboxEntity(fingerprint = "$pkg$at$body", pkg = pkg, appName = name, title = name, body = body, postedAt = at,
                    kind = kind, amount = amount, party = party, date = today.toString(), time = "11:24", dateFromText = true))
            add("com.hyundaicard.appcard", "현대카드", "[현대카드] 58,400원 일시불 승인\n이마트 성수점", now - 60_000, "이마트 성수점", "expense", 58_400)
            add("com.wooribank", "우리은행", "출금 200,000원\n받는 분 김가족", now - 3_600_000, "김가족", "transfer", 200_000)
            add("com.hyundaicard.appcard", "현대카드", "[현대카드] 32,900원 승인취소 쿠팡", now - 7_200_000, "쿠팡", "cancel", 32_900)
        }
        app.settings.startScreen = "home"
        app.settings.statsSameDay = false
    }

    private fun v030Flow(prefix: String) {
        v030Seed()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        settle()
        tabTo("홈")
        shot("$prefix-v030-home")
        org.junit.Assert.assertTrue(rule.onAllNodesWithText("1,284,500원", substring = true).fetchSemanticsNodes().isNotEmpty()) // 달력 탭에도 같은 합계
        if (java.time.LocalDate.now() == java.time.LocalDate.of(2026, 12, 8)) {
            // 명세 3.2 예시 숫자
            // 0.52.1 시안 ③: 남은 예산은 지출 예정까지 뺀 금액 + 하루 권장 (= 남은 예산 ÷ 남은 날)
            rule.onNodeWithContentDescription("남은 예산 932,000원, 지출 예정 283,500원 포함, 하루 권장 38,833원, 24일 남음", substring = true).assertExists()
        }
        rule.onAllNodesWithText("확인할 거래 알림").onFirst().assertExists()
        rule.onAllNodesWithText("인터넷 요금").onFirst().assertExists()
        // 통계
        tabTo("통계")
        shot("$prefix-v030-stats")
        rule.onNodeWithText("+14.2%", substring = true).assertExists()
        rule.onNodeWithContentDescription("식비 이번 달", substring = true).performClick()
        settle()
        shotOverlay("$prefix-v030-stats-cat")
        rule.onAllNodesWithText("가족 외식").onFirst().assertExists() // 고른 분류 내역만 (달 초엔 같은 날이라 두 줄)
        rule.activity.onBackPressedDispatcher.let { d -> rule.runOnUiThread { d.onBackPressed() } }
        settle()
        // 입력
        tabTo("달력") // 0.52.0: 기록은 달력 탭 + 버튼
        rule.onNodeWithContentDescription("내역 추가").performClick()
        settle()
        rule.onNodeWithText("저장하기").assertExists()
        listOf("숫자 1", "숫자 2", "숫자 5", "숫자 00").forEach { rule.onNodeWithContentDescription(it).performClick() }
        settle()
        shot("$prefix-v030-entry")
        // 즐겨찾기: 오른쪽 위 별 → 창
        rule.onNodeWithContentDescription("즐겨찾기").performClick()
        settle()
        rule.onNodeWithText("지금 입력 넣기").assertExists()
        shotOverlay("$prefix-v030-fav")
        rule.onNodeWithContentDescription("닫기").performClick()
        settle()
        rule.onNodeWithContentDescription("입력 닫기").performClick()
        settle()
        // 알림함
        tabTo("홈")
        openInboxBanner()
        settle()
        shot("$prefix-v030-inbox")
    }

    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun v030Dark() = v030Flow("dark")
    @Test fun v030Light() = v030Flow("light")

    @Test fun incomeDays() = incomeDaysFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun incomeDaysDark() = incomeDaysFlow("dark")

    /** 0.50.5: 날짜 줄 합계 '지출 N · 수입 N' (수입만 있는 날 · 둘 다 있는 날) */
    private fun incomeDaysFlow(prefix: String) {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val today = java.time.LocalDate.now()
        val first = java.time.YearMonth.from(today).atDay(1)
        // 달 초라 앞날이 없으면 이번 달 뒷날로 (오늘 줄에 다른 날 내역이 섞이지 않게)
        fun back(n: Long) = (if (today.minusDays(n) >= first) today.minusDays(n) else today.plusDays(n)).toString()
        runBlocking {
            val w = app.db.openHelper.writableDatabase
            listOf("entries", "budgets", "schedules", "schedule_runs", "installments", "installment_parts").forEach { w.execSQL("DELETE FROM $it") }
            fun e(kind: Int, d: String, amt: Long, note: String, cat: String, time: String) =
                kr.co.chagok.data.EntryEntity(kind = kind, amount = amt, category = cat, note = note, date = d, time = time, account = "생활비통장")
            app.db.dao().insertEntries(listOf(
                e(kr.co.chagok.data.Kind.EXPENSE, today.toString(), 9_800, "점심", "식비 › 외식", "12:10"),
                e(kr.co.chagok.data.Kind.INCOME, today.toString(), 300_000, "용돈", "기타", "08:00"),
                e(kr.co.chagok.data.Kind.INCOME, back(1), 3_200_000, "12월 급여", "급여", "10:29"),
                e(kr.co.chagok.data.Kind.EXPENSE, back(2), 34_700, "순두부찌개", "식비 › 배달/식사", "19:02"),
                e(kr.co.chagok.data.Kind.EXPENSE, back(2), 6_900, "카페", "식비 › 카페/간식", "15:20"),
                e(kr.co.chagok.data.Kind.INCOME, back(2), 50_000, "환급", "기타", "09:00"),
            ))
        }
        app.settings.startScreen = "home"
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        settle()
        tabTo("달력")
        rule.onAllNodesWithText("목록").onFirst().performClick()
        settle()
        shot("$prefix-income-days")
        rule.onAllNodesWithText("지출 9,800 · 수입 300,000").onFirst().assertExists()
    }

    @Test fun calendar() = calendarFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun calendarDark() = calendarFlow("dark")

    /** 0.58.0 예산 화면: 남은 예산은 예정 지출까지 뺀 금액(홈과 같은 숫자), 예정 지출은 정기지출 · 할부로 나눔, 정기지출은 3건 + 더 보기 */
    private fun budgetPlanFlow(prefix: String) {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val today = java.time.LocalDate.now()
        val ym = java.time.YearMonth.from(today)
        val later = today.plusDays(1).takeIf { java.time.YearMonth.from(it) == ym }
        val fixed = listOf("정수기 구독료" to 48_900L, "휴대폰 요금" to 120_500L, "인터넷" to 33_000L, "전기세" to 104_500L, "보험료" to 99_400L)
        runBlocking {
            val dao = app.db.dao()
            val w = app.db.openHelper.writableDatabase
            listOf("entries", "budgets", "schedules", "schedule_runs", "installments", "installment_parts").forEach { w.execSQL("DELETE FROM $it") }
            dao.saveBudgets(listOf(kr.co.chagok.data.BudgetEntity(ym.toString(), "", 2_500_000)))
            // 확인하고 입력하는 요금: 날이 지나도 '확인 필요'로 예정 지출에 남음
            fixed.forEachIndexed { i, (n, a) ->
                val d = ym.atDay(3 + i * 5)
                dao.saveSchedule(kr.co.chagok.data.ScheduleEntity(name = n, amount = a, category = "고정지출", account = "생활 신용카드", anchor = d.dayOfMonth,
                    startDate = d.toString(), nextDate = d.toString(), mode = kr.co.chagok.data.ScheduleMode.CONFIRM))
            }
            dao.insertEntries(listOfNotNull(
                kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 9_900, category = "식비", note = "점심", date = ym.atDay(1).toString(), account = "체크카드"),
                later?.let { kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 333_300, category = "생활비", note = "냉장고(2/3)", date = it.toString(), account = "생활 신용카드") },
            ))
        }
        app.settings.startScreen = "home"
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        settle()
        tabTo("홈")
        rule.onNodeWithContentDescription("눌러서 예산 보기", substring = true).performClick()
        settle()
        val left = 2_500_000 - 9_900 - fixed.sumOf { it.second } - (if (later != null) 333_300 else 0)
        rule.onNodeWithContentDescription("남은 예산 %,d원".format(left), substring = true).assertExists()
        rule.onNodeWithText("예정 지출").assertExists()
        rule.onNodeWithText("정기지출 5건").assertExists()
        if (later != null) rule.onNodeWithText("할부 1건").assertExists()
        rule.onNodeWithText("지난달 예산 복사").assertDoesNotExist() // 지난달 예산이 없으면 안 보임
        shot("$prefix-budget-plan")
        rule.onNodeWithText("2건 더 보기").performScrollTo().performClick()
        settle()
        rule.onNodeWithText("접기").assertExists()
        rule.onNodeWithText("보험료").assertExists()
        shot("$prefix-budget-plan-open")
    }
    @Test fun budgetPlan() = budgetPlanFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun budgetPlanDark() = budgetPlanFlow("dark")

    @Test fun extras() = extrasFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun extrasDark() = extrasFlow("dark")

    @Test fun recur() = recurFlow("light")
    @Test fun entryLink() = entryLinkFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun entryLinkDark() = entryLinkFlow("dark")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun recurDark() = recurFlow("dark")

    @Test fun stats() = statsFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun statsDark() = statsFlow("dark")

    @Test fun inbox() = inboxFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun inboxDark() = inboxFlow("dark")

    /** 시작 모션 장면 (처음 실행) */
    @Test fun intro() = introShots("intro")

    /** 다크 모드 시작 화면: 어두운 바탕 · 밝은 글자 */
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun introDark() = introShots("intro-dark")

    private fun introShots(prefix: String) {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.settings.introSeen = false
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.recreate()
        val times = listOf(0L, 300L, 600L, 900L, 1200L, 1400L, 1600L, 1750L, 2250L)
        for ((i, ms) in times.withIndex()) {
            if (i > 0) rule.mainClock.advanceTimeBy(ms - times[i - 1])
            val root = rule.activity.window.decorView
            val w = root.resources.displayMetrics.widthPixels; val h = root.resources.displayMetrics.heightPixels
            root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            root.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bmp))
            FileOutputStream(File(dir, "$prefix-$ms.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.mainClock.autoAdvance = true
    }

    /** 시작 모션을 눌러 건너뛰면 사라지고, 그다음 화면 버튼이 눌림 (0.16.1 고침: 예전엔 투명한 시작 화면이 남아 터치를 막음) */
    @Test fun introSkipByTap() {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.settings.introSeen = false
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.recreate()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("moa. 시작 화면").performTouchInput { down(center); up() }
        rule.mainClock.advanceTimeBy(1000)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        org.junit.Assert.assertEquals(0, rule.onAllNodesWithContentDescription("moa. 시작 화면").fetchSemanticsNodes().size)
        tabTo("달력") // 다시 만든 화면은 처음 열린 탭(홈)을 기억함
        rule.onAllNodesWithText("월별").onLast().performClick()
        rule.waitForIdle()
        org.junit.Assert.assertTrue(rule.onAllNodesWithContentDescription("년 지출", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** 가족 가계부: 내역 아이콘 모서리에 쓴 사람 (시안 ①) · 수정 화면의 '적음 · 고침' 줄 */
    private fun authorsFlow(prefix: String) {
        seed()
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        app.getSharedPreferences("family", 0).edit().putString("hid", "h1").putString("name", "우리집").putString("owner", "mom")
            .putString("members", "[{\"uid\":\"mom\",\"name\":\"엄마\",\"role\":\"owner\",\"joinedAt\":1},{\"uid\":\"dad\",\"name\":\"아빠\",\"role\":\"member\",\"joinedAt\":2}]").commit()
        app.family = kr.co.chagok.family.Family(app, app.db, app.settings, app.backup, remote = null, auth = null)
        app.db.openHelper.writableDatabase.execSQL("UPDATE entries SET createdBy = CASE WHEN id % 3 = 0 THEN 'dad' ELSE 'mom' END")
        app.db.openHelper.writableDatabase.execSQL("UPDATE entries SET updatedBy = CASE WHEN note = '장보기' THEN 'dad' ELSE createdBy END, createdBy = CASE WHEN note = '장보기' THEN 'mom' ELSE createdBy END")
        app.db.invalidationTracker.refreshVersionsAsync() // 위에서 SQL 로 바꾼 것을 화면에 알림
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[kr.co.chagok.ui.LedgerViewModel::class.java]
        rule.runOnIdle { vm.openMonth(java.time.YearMonth.of(2026, 11)) }
        settle()
        shot("$prefix-authors")
        rule.onAllNodesWithContentDescription("장보기", substring = true)[0].performClick()
        settle()
        rule.onNodeWithText("엄마가 적음", substring = true).performScrollTo()
        settle()
        shot("$prefix-authors-editor")
    }

    @Test fun authors() = authorsFlow("light")
    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun authorsDark() = authorsFlow("dark")

    @Test fun light() = flow("light")

    @Test @Config(qualifiers = "w390dp-h844dp-night-xxhdpi") fun dark() = flow("dark")
}
