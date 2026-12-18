package kr.co.chagok.ui.assets

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.CardVault
import kr.co.chagok.data.CardInfo
import kr.co.chagok.data.CvcStore
import androidx.compose.ui.focus.focusRequester
import kr.co.chagok.ui.common.num
import androidx.compose.foundation.layout.Spacer
import kr.co.chagok.ui.theme.LocalAppColors

fun Context.findActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is FragmentActivity) return c; c = c.baseContext }
    return null
}

/** 지문·얼굴 또는 화면 잠금으로 본인 확인 */
fun authenticate(activity: FragmentActivity, title: String, onOk: () -> Unit, onFail: (String) -> Unit,
                 subtitle: String = "본인 확인이 필요해요", onCancel: () -> Unit = {}) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
        override fun onAuthenticationError(code: Int, msg: CharSequence) {
            if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_CANCELED) onFail(msg.toString()) else onCancel()
        }
    })
    val authenticators = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators).build(),
    )
}

/** 화면 캡처·최근 앱 미리보기 막기 */
@Composable
fun SecureWindow(on: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(on) {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // "최근 앱 화면 가리기"가 켜져 있으면 계속 가림
        onDispose { if (on && !(activity.application as kr.co.chagok.ChagokApp).settings.hideRecent) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/**
 * 카드 뒷면: 서명란의 CVC (이 폰 안에만 · 볼 때 본인 확인) + 이번 달 사용액 · 결제일 · 결제 계좌.
 * 예전 버전에서 넣은 카드번호가 남아 있고 뒤 4자리가 비어 있으면, 본인 확인 후 뒤 4자리만 남기고 지우는 버튼을 보여 준다.
 */
@Composable
fun CardSecretPanel(a: AssetEntity, info: CardInfo, readOnly: Boolean = false, onLast4: (String) -> Unit = {}) {
    val sw = swatch(a.color)
    val ink = sw.ink
    val context = LocalContext.current
    val vault = remember { CardVault(context) }
    val cvcStore = remember { CvcStore(context) }
    var legacy by remember(a.id) { mutableStateOf(vault.hasNumber(a.id) && a.last4.isBlank()) }
    var hasCvc by remember(a.id) { mutableStateOf(cvcStore.has(a.id)) }
    var shown by remember(a.id) { mutableStateOf<String?>(null) }
    var entering by remember { mutableStateOf(false) }
    val activity = context.findActivity()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()
    SecureWindow(shown != null || entering)

    Column(Modifier.fillMaxWidth()) {
        // 서명란 + CVC
        // 다른 구성원 카드(보기만): CVC · 예전 카드번호 칸은 없음 (0.50.6)
        if (a.id != 0L && !readOnly) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF3F1EA)))
            Row(Modifier.padding(start = 8.dp).height(30.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF3F1EA))
                .clickable(role = Role.Button) {
                    when {
                        shown != null -> shown = null
                        !hasCvc -> entering = true
                        activity != null -> authenticate(activity, "CVC 보기", onOk = { shown = cvcStore.read(a.id) ?: run { toast("CVC를 읽지 못했어요"); null } }, onFail = ::toast)
                    }
                }.padding(horizontal = 10.dp).semantics { contentDescription = if (!hasCvc) "CVC 넣기" else if (shown != null) "CVC 가리기" else "CVC 보기" },
                verticalAlignment = Alignment.CenterVertically) {
                Text("CVC", color = Color(0xFF6B6F78), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(if (!hasCvc) " 넣기" else " " + (shown ?: "•••"), color = Color(0xFF1B1C20), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    letterSpacing = if (shown != null) 1.sp else 0.sp)
            }
            if (shown != null) Chip("지우기", ink, Modifier.padding(start = 6.dp)) { cvcStore.remove(a.id); hasCvc = false; shown = null }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("이번 달 사용", color = ink.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(num(info.monthUse) + "원", color = ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Text(if (a.payDay > 0) "매달 ${a.payDay}일 결제" else "결제일 없음", color = ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                if (info.payAccount.isNotBlank()) Text(info.payAccount, color = ink.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
            }
        }
        if (legacy && !readOnly) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("예전 카드번호", color = ink, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Chip("뒤 4자리만 남기기", ink) {
                if (activity == null) return@Chip
                authenticate(activity, "뒤 4자리만 남기기", onOk = {
                    vault.takeLast4(a.id).onSuccess { onLast4(it) }.onFailure { e -> toast(e.message ?: "") }
                    legacy = vault.hasNumber(a.id)
                }, onFail = ::toast)
            }
            Chip("지우기", ink) { vault.remove(a.id); legacy = false }
        }
    }
    if (entering) CvcSheet(onDismiss = { entering = false }) { v ->
        if (cvcStore.save(a.id, v)) { hasCvc = true; entering = false } else toast("CVC를 저장하지 못했어요")
    }
}

/** CVC 넣기: 숫자 3~4자리 (화면 캡처 막음) */
@Composable
private fun CvcSheet(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val c = LocalAppColors.current
    var v by remember { mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    kr.co.chagok.ui.common.BudSheet(onDismiss, "CVC", secure = true) {
        androidx.compose.foundation.text.BasicTextField(v, { t -> v = t.filter { it.isDigit() }.take(4) }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
            textStyle = androidx.compose.ui.text.TextStyle(color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.pri),
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(horizontal = 16.dp, vertical = 14.dp)
                .focusRequester(focus).semantics { contentDescription = "CVC 3~4자리" })
        kr.co.chagok.ui.common.SheetButtons("저장", { onSave(v) }, onDismiss, enabled = CvcStore.valid(v))
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun Chip(label: String, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(30.dp).clip(RoundedCornerShape(16.dp)).background(ink.copy(alpha = 0.18f)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}
