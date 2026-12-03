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
import kr.co.chagok.data.CardVault
import kr.co.chagok.data.CardVault.Secret
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import kr.co.chagok.ui.theme.LocalAppColors

fun Context.findActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is FragmentActivity) return c; c = c.baseContext }
    return null
}

/** 지문·얼굴 또는 화면 잠금으로 본인 확인 */
fun authenticate(activity: FragmentActivity, title: String, onOk: () -> Unit, onFail: (String) -> Unit,
                 subtitle: String = "카드 정보는 본인 확인 후에만 다룰 수 있어요", onCancel: () -> Unit = {}) {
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

/** 대화상자는 별도 창이라 그 창에도 캡처 막기 */
@Composable
private fun SecureDialog() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
}

/** 입력할 때 4자리씩 띄워 보이기 (저장은 숫자만) */
private object CardNumberSpacing : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = CardVault.format(raw)
        val map = IntArray(raw.length + 1)
        var o = 0
        for (i in raw.indices) { while (o < out.length && out[o] == ' ') o++; map[i] = o; o++ }
        map[raw.length] = out.length
        return TransformedText(AnnotatedString(out), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = map[offset.coerceIn(0, raw.length)]
            override fun transformedToOriginal(offset: Int) = out.take(offset.coerceIn(0, out.length)).count { it != ' ' }
        })
    }
}

/** 유효기간 입력: 0829 → 08/29 */
private object ExpirySlash : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = if (raw.length > 2) raw.take(2) + "/" + raw.drop(2) else raw
        return TransformedText(AnnotatedString(out), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset > 2 && raw.length > 2) offset + 1 else offset
            override fun transformedToOriginal(offset: Int) = if (offset > 2 && raw.length > 2) offset - 1 else offset.coerceAtMost(raw.length)
        })
    }
}

/** 카드 뒷면: 서명란 + CVC, 카드번호 · 유효기간 */
@Composable
fun CardSecretPanel(a: AssetEntity, onLast4: (String) -> Unit = {}) {
    val c = LocalAppColors.current
    val sw = swatch(a.color)
    val context = LocalContext.current
    val vault = remember { CardVault(context) }
    var hasNum by remember(a.id) { mutableStateOf(a.id != 0L && vault.has(a.id, Secret.NUMBER)) }
    var hasCvc by remember(a.id) { mutableStateOf(a.id != 0L && vault.has(a.id, Secret.CVC)) }
    var hasExp by remember(a.id) { mutableStateOf(a.id != 0L && vault.has(a.id, Secret.EXPIRY)) }
    var expIn by remember { mutableStateOf("") }
    var shown by remember(a.id) { mutableStateOf<Map<Secret, String>?>(null) }
    var left by remember { mutableIntStateOf(0) }
    var entering by remember { mutableStateOf(false) }
    var numIn by remember { mutableStateOf("") }
    var cvcIn by remember { mutableStateOf("") }
    val activity = context.findActivity()
    fun toast(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()
    fun refresh() { hasNum = vault.has(a.id, Secret.NUMBER); hasCvc = vault.has(a.id, Secret.CVC); hasExp = vault.has(a.id, Secret.EXPIRY) }
    fun openInput() { numIn = ""; cvcIn = ""; expIn = ""; entering = true }
    fun closeInput() { entering = false; numIn = ""; cvcIn = ""; expIn = "" }

    SecureWindow(shown != null || entering)
    LaunchedEffect(shown) {
        if (shown != null) {
            left = CardVault.REVEAL_SECONDS
            while (left > 0) { delay(1000); left-- }
            shown = null
        }
    }
    val ink = sw.ink
    val revealed = shown

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 서명란 줄무늬
            Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF4F1EA))) {
                Column(Modifier.padding(vertical = 6.dp)) { repeat(4) { Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(Color(0xFFE2DCCD))) } }
            }
            Box(Modifier.width(66.dp).height(34.dp).clip(RoundedCornerShape(4.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                val cvc = revealed?.get(Secret.CVC)
                Text(
                    when { cvc != null -> cvc; hasCvc -> "•••"; else -> "CVC" },
                    color = if (cvc != null || hasCvc) Color(0xFF16171A) else Color(0xFF9AA0AA),
                    fontSize = if (cvc != null) 18.sp else 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp,
                )
            }
        }
        val num = revealed?.get(Secret.NUMBER)
        val exp = revealed?.get(Secret.EXPIRY)
        Row(Modifier.fillMaxWidth().padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                num != null -> CardVault.format(num)
                hasNum -> "••••  ••••  ••••  " + a.last4.ifBlank { "••••" }
                else -> "카드번호 미입력"
            },
            color = if (num != null || hasNum) ink else ink.copy(alpha = 0.6f),
            fontSize = if (num != null) 17.sp else 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = if (num != null) 1.5.sp else 1.sp,
            modifier = Modifier.weight(1f).semantics { contentDescription = if (num != null) "카드번호 " + num.toList().joinToString(" ") else if (hasNum) "카드번호 가려짐" else "카드번호 미입력" },
            maxLines = 1,
        )
        // 유효기간 (월/년)
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp).semantics {
            contentDescription = if (exp != null) "유효기간 ${exp.take(2)}월 ${exp.drop(2)}년" + (if (CardVault.expired(exp)) ", 만료됨" else "") else if (hasExp) "유효기간 가려짐" else "유효기간 미입력"
        }) {
            Text("VALID THRU", color = ink.copy(alpha = 0.6f), fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Text(if (exp != null) CardVault.formatExpiry(exp) else if (hasExp) "••/••" else "--/--",
                color = if (exp != null && CardVault.expired(exp)) Color(0xFFFFD2CC) else if (exp != null || hasExp) ink else ink.copy(alpha = 0.6f),
                fontSize = if (exp != null) 16.sp else 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            if (exp != null && CardVault.expired(exp)) Text("만료됨", color = Color(0xFFFFD2CC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                a.id == 0L -> Text("저장한 뒤에 카드 정보를 넣을 수 있어요", color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                revealed != null -> {
                    Text("${left}초 뒤 가려요", color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Chip("가리기", ink) { shown = null }
                }
                hasNum || hasCvc || hasExp -> {
                    Text("본인 확인 후 보기", color = ink.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Chip("보기", ink) {
                        if (activity == null) return@Chip
                        authenticate(activity, "카드 정보 보기", onOk = { vault.read(a.id).onSuccess { shown = it }.onFailure { e -> toast(e.message ?: ""); refresh() } }, onFail = ::toast)
                    }
                    Chip("수정", ink) { openInput() }
                    Chip("지우기", ink) { vault.remove(a.id); refresh(); shown = null }
                }
                else -> {
                    Text("기기에만 암호화 저장 · 백업 안 됨", color = ink.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Chip("카드 정보 넣기", ink) {
                        if (!vault.deviceSecure()) toast("휴대폰 화면 잠금(PIN·패턴·비밀번호)을 먼저 설정해야 카드 정보를 저장할 수 있어요")
                        else openInput()
                    }
                }
            }
        }
    }

    if (entering) {
        val editing = hasNum || hasCvc || hasExp
        AlertDialog(
            onDismissRequest = { closeInput() },
            title = { Text(if (editing) "카드 정보 수정" else "카드 정보 넣기") },
            text = {
                SecureDialog()
                Column {
                    OutlinedTextField(numIn, { v -> numIn = CardVault.cleanNumber(v).take(19) }, singleLine = true,
                        label = { Text(if (hasNum) "카드번호 (비우면 그대로)" else "카드번호") },
                        visualTransformation = CardNumberSpacing, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(expIn, { v -> expIn = v.filter { it.isDigit() }.take(4) }, singleLine = true, modifier = Modifier.weight(1f),
                            label = { Text(if (hasExp) "유효기간 (그대로)" else "유효기간 월/년") }, placeholder = { Text("08/29") },
                            visualTransformation = ExpirySlash, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(cvcIn, { v -> cvcIn = v.filter { it.isDigit() }.take(4) }, singleLine = true, modifier = Modifier.weight(1f),
                            label = { Text(if (hasCvc) "CVC (그대로)" else "CVC 3자리") },
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    }
                    Text(
                        "· 휴대폰 보안 칩으로 암호화해 이 폰에만 저장해요\n· 볼 때마다 지문이나 화면 잠금으로 확인하고, 10초 뒤 자동으로 가려요\n· 화면 캡처가 막혀요\n· 백업 파일에는 들어가지 않아 폰을 바꾸면 다시 넣어야 해요\n· 가장 안전한 건 저장하지 않는 거예요",
                        color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            },
            confirmButton = {
                TextButton({
                    val n = numIn; val v = cvcIn; val e = expIn
                    when {
                        n.isEmpty() && v.isEmpty() && e.isEmpty() -> { toast("카드번호·유효기간·CVC 중 하나는 넣어주세요"); return@TextButton }
                        n.isNotEmpty() && !CardVault.validNumber(n) -> { toast("카드번호를 다시 확인해주세요"); return@TextButton }
                        e.isNotEmpty() && !CardVault.validExpiry(e) -> { toast("유효기간은 월/년 4자리예요 (예: 08/29)"); return@TextButton }
                        v.isNotEmpty() && v.length < 3 -> { toast("CVC는 숫자 3~4자리예요"); return@TextButton }
                    }
                    closeInput()
                    if (activity == null) return@TextButton
                    authenticate(activity, "카드 정보 저장", onOk = {
                        vault.save(a.id, n, v, e).onSuccess { refresh(); if (n.isNotEmpty()) onLast4(n.takeLast(4)) }.onFailure { e -> toast(e.message ?: "") }
                    }, onFail = ::toast)
                }) { Text("저장", color = c.pri) }
            },
            dismissButton = { TextButton({ closeInput() }) { Text("취소") } },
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
