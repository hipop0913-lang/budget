package kr.co.chagok.ui.lock

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.assets.authenticate
import kr.co.chagok.ui.assets.findActivity
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.theme.LocalAppColors

/**
 * 앱 잠금 규칙 (시안 L-1 + 공통 설정).
 * 잠금은 휴대폰에 등록한 지문 · 얼굴 · 화면 잠금으로만 푼다. 따로 비밀번호를 저장하지 않는다.
 */
object AppLock {
    /** 본인 확인 창이 떠 있는 동안 (화면 잠금 비밀번호 창은 다른 화면이라 앱이 잠깐 멈춘다) */
    @Volatile var authenticating = false
    /** 마지막으로 본인 확인을 마친 때 */
    @Volatile var lastAuthAt = 0L
    /** 파일 고르기 · 설정 화면처럼 앱이 직접 연 화면에서 돌아올 땐 잠그지 않음 */
    @Volatile var skipNextAt = 0L

    /** 앱이 연 다른 화면에서 돌아오는 건 다시 잠그지 않게 (10분 안에 돌아오면) */
    fun skipNext() { skipNextAt = SystemClock.elapsedRealtime() }

    fun deviceSecure(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    /** 다른 앱에 있다 돌아왔을 때 잠글지. delay 0 바로, -1 앱을 끌 때만 */
    fun lockOnReturn(on: Boolean, delay: Int, awayMs: Long): Boolean = on && delay >= 0 && awayMs >= delay * 1000L

    /** 이번 멈춤 · 돌아옴은 잠금과 상관없는지 (본인 확인 중이거나, 앱이 연 화면) */
    fun ignore(now: Long = SystemClock.elapsedRealtime()): Boolean =
        authenticating || now - lastAuthAt < 3_000 || (skipNextAt > 0 && now - skipNextAt < 10 * 60_000)

    val DELAYS = listOf(0 to "바로", 60 to "1분 뒤", 300 to "5분 뒤", -1 to "앱 끌 때만")
}

/** 잠금 화면 (시안 L-1): 코랄 바탕, 지문으로 열기, 안 되면 휴대폰 잠금 비밀번호 */
@Composable
fun LockScreen(onUnlock: () -> Unit, onLeave: () -> Unit, auto: Boolean = true) {
    val context = LocalContext.current
    val coral = Color(0xFFF25B50)
    var message by remember { mutableStateOf("") }
    fun ask() {
        val activity = context.findActivity() ?: return
        if (!AppLock.deviceSecure(context)) { onUnlock(); return } // 휴대폰 잠금을 없앴으면 열어 둠 (갇히지 않게)
        AppLock.authenticating = true
        authenticate(activity, "bud. 열기", subtitle = "휴대폰 잠금으로 본인 확인",
            onOk = { AppLock.authenticating = false; AppLock.lastAuthAt = SystemClock.elapsedRealtime(); message = ""; onUnlock() },
            onFail = { AppLock.authenticating = false; message = it },
            onCancel = { AppLock.authenticating = false })
    }
    BackHandler(onBack = onLeave)
    LaunchedEffect(Unit) { if (auto) ask() }
    Box(Modifier.fillMaxSize().background(coral).statusBarsPadding().navigationBarsPadding().semantics { contentDescription = "bud. 잠김" }) {
        Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(76.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Lock, Color.White, 36.dp)
            }
            androidx.compose.foundation.Image(kr.co.chagok.ui.common.BudLogo.vector(Color.White, kr.co.chagok.ui.common.BudLogo.GOLD, 30f), contentDescription = null, modifier = Modifier.padding(top = 20.dp))
            Text("잠겨 있어요", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
            Box(Modifier.padding(top = 48.dp).size(76.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button) { ask() }
                .semantics { contentDescription = "지문으로 열기" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Finger, coral, 34.dp)
            }
            Text("지문으로 열기", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
            Text("안 되면 휴대폰 잠금 비밀번호로", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            if (message.isNotEmpty()) Text(message, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
        }
        Text("휴대폰에 등록한 지문 · 얼굴 · 화면 잠금을 그대로 써요. 따로 비밀번호를 외울 필요 없어요.", color = Color.White, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.16f)).padding(14.dp))
    }
}

/** 앱 잠금 설정 (공통 설정) */
@Composable
fun LockSettings(vm: LedgerViewModel, onBack: () -> Unit, onHideRecent: (Boolean) -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val s = vm.settings
    var on by remember { mutableStateOf(s.lockOn) }
    var delay by remember { mutableStateOf(s.lockDelay) }
    var hide by remember { mutableStateOf(s.hideRecent) }
    var widget by remember { mutableStateOf(s.widgetShowLocked) }
    var needLock by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    fun toggleLock() {
        val activity = context.findActivity() ?: return
        if (!on && !AppLock.deviceSecure(context)) { needLock = true; return }
        AppLock.authenticating = true
        authenticate(activity, if (on) "앱 잠금 끄기" else "앱 잠금 켜기", subtitle = "휴대폰 잠금으로 본인 확인",
            onOk = {
                AppLock.authenticating = false; AppLock.lastAuthAt = SystemClock.elapsedRealtime()
                on = !on; s.lockOn = on
                kr.co.chagok.widget.Widgets.refresh(context)
                Toast.makeText(context, if (on) "앱 잠금을 켰어요" else "앱 잠금을 껐어요", Toast.LENGTH_SHORT).show()
            },
            onFail = { AppLock.authenticating = false; Toast.makeText(context, it, Toast.LENGTH_LONG).show() },
            onCancel = { AppLock.authenticating = false })
    }
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text("앱 잠금", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 2.dp))
        }
        ToggleCard("앱 잠금", "앱을 열 때 지문 · 얼굴 · 휴대폰 잠금으로 본인 확인", on) { toggleLock() }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(16.dp).alpha(if (on) 1f else 0.45f)) {
            Text("다른 앱 갔다 오면", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppLock.DELAYS.forEach { (v, label) ->
                    val sel = v == delay
                    Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) c.pri else c.card2)
                        .clickable(enabled = on, role = Role.Button) { delay = v; s.lockDelay = v }
                        .semantics { contentDescription = "다른 앱 갔다 오면 $label 잠그기" + if (sel) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                        Text(label, color = if (sel) c.onPri else c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            if (delay == -1) Text("앱을 완전히 껐다 켤 때만 잠가요", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        ToggleCard("최근 앱 화면 가리기", "최근 앱 목록 · 화면 캡처에서 금액이 안 보이게", hide) {
            hide = !hide; s.hideRecent = hide; onHideRecent(hide)
        }
        if (on) ToggleCard("위젯에 금액 보이기", "잠금 중에도 홈 화면 위젯에 쓴 돈 표시 (끄면 가려요)", widget) {
            widget = !widget; s.widgetShowLocked = widget; kr.co.chagok.widget.Widgets.refresh(context)
        }
        Text("알림 모으기 · 정기 입력은 잠겨 있어도 그대로 동작해요", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp))
        Spacer(Modifier.height(24.dp))
    }
    if (needLock) AlertDialog(onDismissRequest = { needLock = false }, title = { Text("휴대폰 잠금이 필요해요") },
        text = { Text("앱 잠금은 휴대폰에 등록한 지문 · 얼굴 · 화면 잠금을 그대로 써요. 휴대폰 설정에서 화면 잠금을 먼저 켜 주세요.") },
        confirmButton = { TextButton({
            needLock = false; AppLock.skipNext()
            runCatching { context.startActivity(Intent(SystemSettings.ACTION_SECURITY_SETTINGS)) }
        }) { Text("설정 열기", color = c.pri) } },
        dismissButton = { TextButton({ needLock = false }) { Text("닫기") } })
}

@Composable
private fun ToggleCard(title: String, sub: String, checked: Boolean, onToggle: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).clickable(role = Role.Switch, onClick = onToggle).padding(horizontal = 16.dp, vertical = 14.dp)
        .semantics { contentDescription = "$title, " + if (checked) "켜짐" else "꺼짐" }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text(sub, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(checked, { onToggle() }, colors = SwitchDefaults.colors(checkedTrackColor = c.pri, checkedThumbColor = Color.White, uncheckedTrackColor = c.card2,
            uncheckedBorderColor = c.line, uncheckedThumbColor = c.mut))
    }
}
