package kr.co.chagok

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.Backup
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.family.Family
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.ui.family.FamilyScreen
import kr.co.chagok.ui.theme.ChagokTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** 가족 가계부 화면 (시안 P1 · P2 · P3 · P6 · P7). 가짜 서버로 그린다 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class FamilyShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication() as ChagokApp
    private val server = FakeRemote().apply { clock = System.currentTimeMillis() - 3 * 86_400_000L }
    private val mom = FamilyUser("mom", "김차곡", "family@example.com")

    private lateinit var db: AppDatabase

    private fun family(uid: String, user: FamilyUser?, keepPrefs: Boolean = false): Family {
        if (!keepPrefs) app.getSharedPreferences("family", 0).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).addCallback(SyncTriggers.callback).allowMainThreadQueries().build()
        return Family(app, db, app.settings, Backup(app, db), server.as_(uid), FakeAuth(user))
    }

    /** 엄마가 만든 '우리집'에 아빠 · 지우가 들어온 상태 */
    private fun threePeople(): Family = runBlocking {
        val m = family("mom", mom)
        m.create("우리집", "엄마").getOrThrow()
        val inv = m.makeInvite().getOrThrow()
        server.join(FamilyUser("dad", "아빠", ""), inv, "아빠")
        server.join(FamilyUser("kid", "지우", ""), inv, "지우")
        m.syncNow()
        m
    }

    private fun show(f: Family) {
        rule.setContent { ChagokTheme("light") { FamilyScreen(f) {} } }
        rule.waitForIdle()
    }

    @Test fun p1SignedOut() { show(family("mom", null)); shot("family-1-login") }

    @Test fun p2NoFamily() { show(family("mom", mom)); shot("family-2-start") }

    @Test fun p2Create() {
        show(family("mom", mom))
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("가족 만들기").performClick()
        rule.mainClock.advanceTimeBy(1000)
        shotDialog("family-3-create")
    }

    @Test fun p3Join() {
        val owner = threePeople()
        val code = owner.ui.value.invite!!.code
        show(family("new", FamilyUser("new", "아빠", "")))
        rule.onNodeWithText("초대받았어요").performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput(code.lowercase())
        Thread.sleep(300); rule.waitForIdle()
        shot("family-4-join")
    }

    @Test fun p6Owner() { show(threePeople()); shot("family-5-home") }

    @Test fun p6Pending() {
        val f = threePeople()
        runBlocking {
            server.offline = true
            f.syncNow() // 대기 중인 동기화 정리
            // 이 가족의 폰에 정기지출 두 개 추가 → 올리지 못하고 대기
            val dao = db.dao()
            dao.saveSchedule(ScheduleEntity(name = "통신비", amount = 55_000, category = "고정지출 › 통신비", account = "생활비통장", startDate = "2026-12-01", nextDate = "2026-12-25"))
            dao.saveSchedule(ScheduleEntity(name = "관리비", amount = 210_000, category = "고정지출 › 관리비", account = "생활비통장", startDate = "2026-12-01", nextDate = "2026-12-20"))
            f.syncNow()
        }
        show(f); shot("family-6-pending")
    }

    @Test fun p7Member() {
        show(threePeople())
        rule.onNodeWithText("아빠").performClick()
        rule.mainClock.advanceTimeBy(1000)
        shotOverlay("family-7-member")
    }

    @Test fun memberView() {
        val owner = threePeople()
        // 아빠 폰: 가족 id 만 저장된 상태에서 서버 내용을 받아옴
        app.getSharedPreferences("family", 0).edit().clear().putString("hid", owner.ui.value.hid).commit()
        val dad = family("dad", FamilyUser("dad", "아빠", "dad@example.com"), keepPrefs = true)
        runBlocking { dad.syncNow() }
        show(dad); shot("family-8-member-view")
    }

    /** 가족 만들기: 지금 가계부 그대로 / 빈 가계부로 (4단계) */
    @Test fun createChoice() {
        val f = family("mom", mom)
        runBlocking { db.dao().insertEntries((1..3482).map { kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 1000, category = "식비", note = "n", date = "2026-12-01", account = "현금") }) }
        show(f)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("가족 만들기").performClick()
        // 글 칸이 든 대화상자라 idle 을 기다리지 않고 시계만 돌림 (내역 수는 IO 에서 읽어 옴)
        repeat(5) { rule.mainClock.advanceTimeBy(300); Thread.sleep(150) }
        shotDialog("family-9-create-choice")
    }

    /** 이 폰에 저장된 백업 목록 (가족에 들어가기 전 등) */
    @Test fun backups() {
        val f = family("mom", mom)
        val dir = File(app.filesDir, "family-backups").apply { deleteRecursively(); mkdirs() }
        File(dir, "before-family-20261204-141012.json").writeText("{}")
        File(dir, "before-new-start-20261128-093000.json").writeText("{}")
        show(f); shot("family-10-backups")
        dir.deleteRecursively()
    }

    /** 처음 올리기: 몇 건 올렸는지 */
    @Test fun uploading() {
        val f = family("mom", mom)
        runBlocking { db.dao().insertEntries((1..1250).map { kr.co.chagok.data.EntryEntity(kind = kr.co.chagok.data.Kind.EXPENSE, amount = 1000, category = "식비", note = "n", date = "2026-12-01", account = "현금") }) }
        val hit = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        var n = 0
        server.beforePush = { col -> if (col == "entries" && ++n == 3) { hit.countDown(); go.await() } }
        runBlocking { f.create("우리집", "엄마").getOrThrow() } // 뒤에서 올리기 시작
        hit.await(10, java.util.concurrent.TimeUnit.SECONDS)
        show(f); shot("family-11-uploading")
        go.countDown()
    }

    // ───── 그리기 ─────
    private val dir get() = File(System.getProperty("shot.dir")!!).also { it.mkdirs() }

    private fun shot(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val w = root.resources.displayMetrics.widthPixels; val h = root.resources.displayMetrics.heightPixels
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun topWindow(): android.view.View {
        val cls = Class.forName("android.view.WindowManagerGlobal")
        val wmg = cls.getMethod("getInstance").invoke(null)
        return (cls.getDeclaredField("mViews").apply { isAccessible = true }.get(wmg) as List<android.view.View>).last()
    }

    private fun shotOverlay(name: String) {
        rule.waitForIdle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        val w = rule.activity.resources.displayMetrics.widthPixels; val h = rule.activity.resources.displayMetrics.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        rule.activity.window.decorView.draw(canvas)
        val top = topWindow()
        canvas.save(); canvas.translate(((w - top.width) / 2).toFloat(), (h - top.height).toFloat()); top.draw(canvas); canvas.restore()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 글 칸이 든 대화상자는 Robolectric 에서 idle 이 오지 않아 시계만 돌리고 그린다 */
    private fun shotDialog(name: String) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        val root = topWindow()
        val w = rule.activity.resources.displayMetrics.widthPixels; val h = rule.activity.resources.displayMetrics.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF555555.toInt())
        canvas.save(); canvas.translate(((w - root.width) / 2).toFloat(), ((h - root.height) / 2).toFloat()); root.draw(canvas); canvas.restore()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
