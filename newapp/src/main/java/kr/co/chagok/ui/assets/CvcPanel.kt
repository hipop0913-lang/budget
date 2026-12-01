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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.CvcVault
import kr.co.chagok.ui.theme.LocalAppColors

fun Context.findActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is FragmentActivity) return c; c = c.baseContext }
    return null
}

/** 지문·얼굴 또는 화면 잠금으로 본인 확인 */
fun authenticate(activity: FragmentActivity, title: String, onOk: () -> Unit, onFail: (String) -> Unit) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
        override fun onAuthenticationError(code: Int, msg: CharSequence) {
            if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_CANCELED) onFail(msg.toString())
        }
    })
    val authenticators = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("CVC는 본인 확인 후에만 다룰 수 있어요")
            .setAllowedAuthenticators(authenticators).build(),
    )
}

/** 화면 캡처·최근 앱 미리보기 막기 */
@Composable
fun SecureWindow(on: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(on) {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (on) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/** 카드 뒷면 서명란 + CVC */
@Composable
fun CvcPanel(a: AssetEntity) {
    val c = LocalAppColors.current
    val sw = swatch(a.color)
    val context = LocalContext.current
    val vault = remember { CvcVault(context) }
    var saved by remember(a.id) { mutableStateOf(a.id != 0L && vault.has(a.id)) }
    var shown by remember(a.id) { mutableStateOf<String?>(null) }
    var left by remember { mutableIntStateOf(0) }
    var entering by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val activity = context.findActivity()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()

    SecureWindow(shown != null || entering)
    LaunchedEffect(shown) {
        if (shown != null) {
            left = CvcVault.REVEAL_SECONDS
            while (left > 0) { delay(1000); left-- }
            shown = null
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 서명란 줄무늬
            Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF4F1EA))) {
                Column(Modifier.padding(vertical = 6.dp)) { repeat(4) { Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(Color(0xFFE2DCCD))) } }
            }
            Box(Modifier.width(66.dp).height(34.dp).clip(RoundedCornerShape(4.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                Text(
                    when { shown != null -> shown!!; saved -> "•••"; else -> "CVC" },
                    color = if (shown != null || saved) Color(0xFF16171A) else Color(0xFF9AA0AA),
                    fontSize = if (shown != null) 18.sp else 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                a.id == 0L -> Text("저장한 뒤에 CVC를 넣을 수 있어요", color = sw.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                shown != null -> {
                    Text("${left}초 뒤 가려요", color = sw.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Chip("가리기", sw.ink) { shown = null }
                }
                saved -> {
                    Text("보려면 본인 확인", color = sw.ink.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Chip("보기", sw.ink) {
                        if (activity == null) return@Chip
                        authenticate(activity, "CVC 보기", onOk = { vault.read(a.id).onSuccess { shown = it }.onFailure { e -> toast(e.message ?: ""); saved = vault.has(a.id) } }, onFail = ::toast)
                    }
                    Chip("지우기", sw.ink) { vault.remove(a.id); saved = false; shown = null }
                }
                else -> {
                    Text("기기에만 암호화 저장 · 백업 안 됨", color = sw.ink.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Chip("CVC 넣기", sw.ink) {
                        if (!vault.deviceSecure()) toast("휴대폰 화면 잠금(PIN·패턴·비밀번호)을 먼저 설정해야 CVC를 저장할 수 있어요")
                        else { input = ""; entering = true }
                    }
                }
            }
        }
    }

    if (entering) {
        AlertDialog(
            onDismissRequest = { entering = false; input = "" },
            title = { Text("CVC 넣기") },
            text = {
                Column {
                    OutlinedTextField(input, { v -> input = v.filter { it.isDigit() }.take(4) }, singleLine = true, label = { Text("카드 뒷면 숫자 3자리") },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    Text(
                        "· 휴대폰 보안 칩으로 암호화해 이 폰에만 저장해요\n· 볼 때마다 지문이나 화면 잠금으로 확인하고, 10초 뒤 자동으로 가려요\n· 백업 파일에는 들어가지 않아 폰을 바꾸면 다시 넣어야 해요\n· 가장 안전한 건 저장하지 않는 거예요",
                        color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            },
            confirmButton = {
                TextButton({
                    val v = input
                    if (v.length < 3) { toast("CVC는 숫자 3~4자리예요"); return@TextButton }
                    entering = false; input = ""
                    if (activity == null) return@TextButton
                    authenticate(activity, "CVC 저장", onOk = { vault.save(a.id, v).onSuccess { saved = true }.onFailure { e -> toast(e.message ?: "") } }, onFail = ::toast)
                }) { Text("저장", color = c.pri) }
            },
            dismissButton = { TextButton({ entering = false; input = "" }) { Text("취소") } },
        )
    }
}

@Composable
private fun Chip(label: String, ink: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(ink.copy(alpha = 0.18f)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}
