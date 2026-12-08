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
 * 카드 뒷면 (0.30.0~): 카드번호 · 유효기간 · CVC 대신 관리용 정보.
 * 이번 달 사용액 · 결제일 · 결제 계좌. 다음 결제 예정액은 카드별 사용 기간(산정 기준)을 앱이 모르므로 보여 주지 않는다.
 * 예전 버전에서 넣은 카드번호가 남아 있고 뒤 4자리가 비어 있으면, 본인 확인 후 뒤 4자리만 남기고 지우는 버튼을 보여 준다.
 */
@Composable
fun CardSecretPanel(a: AssetEntity, info: CardInfo, onLast4: (String) -> Unit = {}) {
    val sw = swatch(a.color)
    val ink = sw.ink
    val context = LocalContext.current
    val vault = remember { CardVault(context) }
    var legacy by remember(a.id) { mutableStateOf(vault.hasNumber(a.id) && a.last4.isBlank()) }
    val activity = context.findActivity()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("이번 달 사용", color = ink.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(num(info.monthUse) + "원", color = ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("${info.monthCount}건 · ${info.monthLabel}", color = ink.copy(alpha = 0.75f), fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Text("결제", color = ink.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (a.payDay > 0) "매달 ${a.payDay}일" else "결제일 없음", color = ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(info.payAccount.ifBlank { "결제 계좌 없음" }, color = ink.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (legacy) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("예전에 넣은 카드번호가 남아 있어요", color = ink, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Chip("뒤 4자리만 남기기", ink) {
                if (activity == null) return@Chip
                authenticate(activity, "뒤 4자리만 남기기", subtitle = "확인 후 카드번호는 지우고 뒤 4자리만 남겨요", onOk = {
                    vault.takeLast4(a.id).onSuccess { onLast4(it); toast("뒤 4자리만 남기고 카드번호는 지웠어요") }.onFailure { e -> toast(e.message ?: "") }
                    legacy = vault.hasNumber(a.id)
                }, onFail = ::toast)
            }
            Chip("지우기", ink) { vault.remove(a.id); legacy = false; toast("카드번호를 지웠어요") }
        } else Text(
            (if (a.last4.isNotBlank()) "뒤 4자리 ${a.last4} · " else "") + "카드번호 · 유효기간 · CVC는 저장하지 않아요",
            color = ink.copy(alpha = 0.7f), fontSize = 11.sp,
        )
    }
}

@Composable
private fun Chip(label: String, ink: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(ink.copy(alpha = 0.18f)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}
