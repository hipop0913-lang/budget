package kr.co.chagok.ui.family

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kr.co.chagok.family.FamilyBackup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kr.co.chagok.family.Family
import kr.co.chagok.family.FamilyUi
import kr.co.chagok.family.Invite
import kr.co.chagok.family.Member
import kr.co.chagok.family.Remote
import kr.co.chagok.family.RemoteDenied
import kr.co.chagok.family.RemoteOffline
import kr.co.chagok.ui.assets.findActivity
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.lock.AppLock
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val GREEN = Color(0xFF1E9E5A)
private val WARN_BG = Color(0xFFFFF4DC)
private val WARN_INK = Color(0xFF8A5A00)

/** 더보기 › 가족 가계부 (시안 P1 · P2 · P3 · P6 · P7) */
@Composable
fun FamilyScreen(family: Family, onRestore: (String, (Boolean) -> Unit) -> Unit = { _, d -> d(false) }, onBack: () -> Unit) {
    val ui by family.ui.collectAsStateWithLifecycle()
    var joining by rememberSaveable { mutableStateOf(false) }
    if (joining && ui.user != null && !ui.inFamily) { JoinScreen(family, ui) { joining = false }; return }
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Header("가족 가계부", onBack)
        when {
            !ui.available -> Column(Modifier.padding(24.dp)) {
                Text("이 버전에서는 가족 가계부를 쓸 수 없어요", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text("가계부는 지금처럼 이 폰에서 그대로 쓸 수 있어요.", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            }
            ui.user == null -> SignedOut(family, ui)
            !ui.inFamily -> NoFamily(family, ui, onRestore) { joining = true }
            else -> InFamily(family, ui, onRestore)
        }
    }
    if (ui.removed && !ui.inFamily) AlertDialog(onDismissRequest = { family.dismissRemoved() },
        title = { Text("가족 가계부에서 빠졌어요") },
        text = { Text("관리자가 내보냈거나 가족 가계부가 삭제됐어요. 지금까지 받은 자료는 이 폰에 그대로 있어요.") },
        confirmButton = { TextButton({ family.dismissRemoved() }) { Text("확인") } })
}

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icons.Left, "뒤로", onBack)
        Text(title, color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 2.dp))
    }
}

/** 실패를 한 줄로 (금액·내용은 없음) */
private fun failText(e: Throwable): String = when (e) {
    is RemoteOffline -> "인터넷 연결을 확인해 주세요"
    is RemoteDenied -> "권한이 없어요. 가족 가계부가 바뀌었을 수 있어요"
    else -> "잠시 뒤 다시 해 주세요"
}

// ───────── P1 로그인 전 ─────────

@Composable
private fun SignedOut(family: Family, ui: FamilyUi) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.padding(top = 18.dp)) {
                Avatar("엄", Color(Family.COLORS[0]), 52.dp, ring = true)
                Avatar("아", Color(Family.COLORS[1]), 52.dp, Modifier.offset(x = (-8).dp), ring = true)
                Box(Modifier.offset(x = (-16).dp).size(52.dp).clip(CircleShape).background(c.card2), contentAlignment = Alignment.Center) { Icon(Icons.Plus, c.mut, 22.dp) }
            }
            Text("각자 적어도\n한 가계부로 모여요", color = c.ink, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 22.dp))
            Text("누가 적든 바로 같이 보여요.\n인터넷이 끊겨도 적어 두면 나중에 올라가요.", color = c.sub, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp))
            Column(Modifier.fillMaxWidth().padding(top = 22.dp).card(c).padding(18.dp)) {
                Text("같이 보는 것", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Check(true, "내역 · 분류 · 자산 · 예산 · 정기지출 · 할부 · 즐겨찾기 · 메모")
                Text("내 폰에만 남는 것", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Check(false, "카드번호 · CVC")
                Check(false, "은행·카드 알림 문자")
                Check(false, "영수증 사진")
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(c.card).border(1.dp, c.line, RoundedCornerShape(18.dp))
                .clickable(enabled = !ui.busy) {
                    val activity = context.findActivity() ?: return@clickable
                    scope.launch {
                        family.signIn(activity).onFailure { e ->
                            // 사용자가 창을 닫은 건 조용히
                            if (!e.javaClass.simpleName.contains("Cancel")) Toast.makeText(context, "로그인하지 못했어요. 잠시 뒤 다시 해 주세요", Toast.LENGTH_LONG).show()
                        }
                    }
                }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("G", color = Color(0xFF4285F4), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Google로 로그인", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 10.dp))
            }
            Text("cal.과 같은 계정으로 로그인하면\ncal. 브리핑에 정기지출도 같이 떠요", color = c.mut, fontSize = 12.sp, lineHeight = 17.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun Check(ok: Boolean, text: String) {
    val c = LocalAppColors.current
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(if (ok) Color(0x221E9E5A) else c.priSoft), contentAlignment = Alignment.Center) {
            Text(if (ok) "✓" else "✕", color = if (ok) GREEN else c.priInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(text, color = c.ink, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp, top = 1.dp))
    }
}

// ───────── P2 로그인 후 · 가족 없음 ─────────

@Composable
private fun NoFamily(family: Family, ui: FamilyUi, onRestore: (String, (Boolean) -> Unit) -> Unit, onJoin: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    val user = ui.user ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).card(c).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar("나", c.mut, 46.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(user.name.ifEmpty { "Google 계정" }, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                if (user.email.isNotEmpty()) Text(user.email, color = c.sub, fontSize = 13.sp)
            }
            Text("로그아웃", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { scope.launch { family.signOut(context.findActivity()) } }.padding(8.dp))
        }
        Text("가족 가계부 시작하기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp))
        BigChoice("가족 만들기", "만든 사람이 관리자가 돼요", c.priSoft, c.priInk, "+") { creating = true }
        Spacer(Modifier.height(10.dp))
        BigChoice("초대받았어요", "받은 코드 8자리를 입력해요", c.incSoft, c.incInk, "#") { onJoin() }
        Text("가족 없이 혼자 쓰면 지금이랑 똑같아요.", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp, top = 16.dp))
        Backups(family, ui, onRestore, Modifier.padding(top = 22.dp, bottom = 24.dp))
    }
    if (creating) {
        var familyName by remember { mutableStateOf("우리집") }
        var myName by remember { mutableStateOf(user.name.take(20)) }
        var fresh by remember { mutableStateOf(false) }
        var count by remember { mutableStateOf(-1) }
        LaunchedEffect(Unit) { count = family.entryCount() }
        AlertDialog(onDismissRequest = { if (!ui.busy) creating = false },
            title = { Text("가족 만들기") },
            text = {
                Column {
                    NameField("가족 이름", familyName) { familyName = it }
                    Spacer(Modifier.height(10.dp))
                    NameField("가족에게 보일 내 이름", myName) { myName = it }
                    if (count > 0) {
                        Text("이 폰에 있는 가계부는", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                        StartChoice("그대로 가져가기 (추천)", "내역 %,d건과 정기지출·예산이 가족 가계부가 돼요".format(count), !fresh) { fresh = false }
                        Spacer(Modifier.height(8.dp))
                        StartChoice("빈 가계부로 시작", "지금 내역은 백업 파일로 남기고 비워요. 분류와 자산 목록은 그대로예요", fresh) { fresh = true }
                    } else if (count == 0) {
                        Text("분류와 자산 목록이 가족 가계부로 올라가요.", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            },
            confirmButton = {
                TextButton({
                    scope.launch {
                        family.create(familyName, myName, fresh = fresh && count > 0).onSuccess { creating = false }
                            .onFailure { Toast.makeText(context, "만들지 못했어요. " + failText(it), Toast.LENGTH_LONG).show() }
                    }
                }, enabled = !ui.busy && familyName.isNotBlank() && myName.isNotBlank()) { Text(if (ui.busy) "만드는 중…" else "만들기", color = c.pri) }
            },
            dismissButton = { TextButton({ creating = false }, enabled = !ui.busy) { Text("취소") } })
    }
}

/** 가족 만들 때 고르는 칸 (동그라미 + 제목 + 설명) */
@Composable
private fun StartChoice(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(if (on) 2.dp else 1.dp, if (on) c.pri else c.line, RoundedCornerShape(14.dp))
        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick).padding(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 2.dp).size(18.dp).clip(CircleShape).border(2.dp, if (on) c.pri else c.mut, CircleShape), contentAlignment = Alignment.Center) {
            if (on) Box(Modifier.size(9.dp).clip(CircleShape).background(c.pri))
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(sub, color = c.sub, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** 이 폰에 저장해 둔 백업 (가족에 들어가기 전 등). 파일로 저장 · 되돌리기(가족 밖에서만) · 지우기 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Backups(family: Family, ui: FamilyUi, onRestore: (String, (Boolean) -> Unit) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    var list by remember { mutableStateOf(family.backups()) }
    LaunchedEffect(ui.inFamily, ui.busy) { list = family.backups() }
    if (list.isEmpty()) return
    var open by remember { mutableStateOf<FamilyBackup?>(null) }
    var confirmRestore by remember { mutableStateOf<FamilyBackup?>(null) }
    var confirmRemove by remember { mutableStateOf<FamilyBackup?>(null) }
    var saving by remember { mutableStateOf<FamilyBackup?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val b = saving; saving = null
        if (uri == null || b == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.openOutputStream(uri)!!.use { out -> b.file.inputStream().use { it.copyTo(out) } } }
            .onSuccess { Toast.makeText(context, "백업을 저장했어요", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(context, "저장하지 못했어요", Toast.LENGTH_LONG).show() }
    }
    Column(modifier.fillMaxWidth()) {
        Text("이 폰에 저장된 백업", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().card(c)) {
            list.forEachIndexed { i, b ->
                if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(c.line))
                Row(Modifier.fillMaxWidth().clickable { open = b }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.label, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(backupTime(b), color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    Icon(Icons.Chevron, c.mut, 16.dp)
                }
            }
        }
    }
    open?.let { b ->
        ModalBottomSheet(onDismissRequest = { open = null }, containerColor = c.card) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
                Text(b.label, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text(backupTime(b) + " 저장", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
                SheetAction("파일로 저장", "다른 곳에 보관해 두고 싶을 때") {
                    saving = b; open = null; AppLock.skipNext(); saver.launch(b.file.name.removePrefix("before-").let { "chagok-$it" })
                }
                SheetAction("이 백업으로 되돌리기", if (family.canRestore()) "지금 가계부가 이 백업 내용으로 바뀌어요" else "가족 가계부에서 나간 뒤에 할 수 있어요", enabled = family.canRestore()) {
                    confirmRestore = b; open = null
                }
                SheetAction("지우기", "이 폰에서 백업 파일을 지워요", ink = c.priInk) { confirmRemove = b; open = null }
            }
        }
    }
    confirmRestore?.let { b ->
        AlertDialog(onDismissRequest = { confirmRestore = null }, title = { Text("이 백업으로 되돌릴까요?") },
            text = { Text("지금 이 폰의 가계부는 지워지고 '${b.label}' 상태로 바뀌어요.") },
            confirmButton = { TextButton({
                confirmRestore = null
                val text = runCatching { b.file.readText() }.getOrNull()
                if (text == null) Toast.makeText(context, "백업 파일을 읽지 못했어요", Toast.LENGTH_LONG).show()
                else onRestore(text) { ok -> Toast.makeText(context, if (ok) "백업으로 되돌렸어요" else "되돌리지 못했어요", Toast.LENGTH_LONG).show() }
            }) { Text("되돌리기", color = c.pri) } },
            dismissButton = { TextButton({ confirmRestore = null }) { Text("취소") } })
    }
    confirmRemove?.let { b ->
        AlertDialog(onDismissRequest = { confirmRemove = null }, title = { Text("백업을 지울까요?") },
            text = { Text("'${b.label}' 백업 파일을 지우면 되살릴 수 없어요.") },
            confirmButton = { TextButton({ family.deleteBackup(b); list = family.backups(); confirmRemove = null }) { Text("지우기", color = c.pri) } },
            dismissButton = { TextButton({ confirmRemove = null }) { Text("취소") } })
    }
}

@Composable
private fun SheetAction(title: String, sub: String, enabled: Boolean = true, ink: Color = LocalAppColors.current.ink, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp)) {
        Text(title, color = if (enabled) ink else c.mut, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Text(sub, color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

private fun backupTime(b: FamilyBackup): String =
    "${b.at.monthValue}월 ${b.at.dayOfMonth}일 " + b.at.format(DateTimeFormatter.ofPattern("a h:mm", KOREAN))

@Composable
private fun BigChoice(title: String, sub: String, bg: Color, ink: Color, mark: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().card(c).clickable(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(bg), contentAlignment = Alignment.Center) {
            Text(mark, color = ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text(sub, color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Chevron, c.mut, 18.dp)
    }
}

@Composable
private fun NameField(label: String, value: String, onChange: (String) -> Unit) {
    val c = LocalAppColors.current
    OutlinedTextField(value, { onChange(it.take(20)) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.pri, focusedLabelColor = c.pri, cursorColor = c.pri))
}

// ───────── P3 초대 코드 입력 ─────────

@Composable
private fun JoinScreen(family: Family, ui: FamilyUi, onBack: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }
    var myName by rememberSaveable { mutableStateOf(ui.user?.name?.take(20) ?: "") }
    var invite by remember { mutableStateOf<Invite?>(null) }
    var note by remember { mutableStateOf("") }
    BackHandler(onBack = onBack)
    LaunchedEffect(code) {
        invite = null; note = ""
        if (code.length == 8) family.previewInvite(code)
            .onSuccess { inv -> invite = inv?.takeIf { it.valid() }; note = when { inv == null -> "코드를 찾지 못했어요. 다시 확인해 주세요"; !inv.valid() -> "기간이 지난 코드예요. 새 코드를 받아 주세요"; else -> "" } }
            .onFailure { note = failText(it) }
    }
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Header("초대 코드 입력", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("받은 초대 코드를\n입력해 주세요", color = c.ink, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Text("코드는 만든 뒤 24시간 동안만 쓸 수 있어요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            BasicTextField(code, { code = Remote.normalizeCode(it) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                textStyle = TextStyle(color = Color.Transparent), cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.Transparent),
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
                decorationBox = { inner ->
                    Box {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 0 until 8) {
                                if (i == 4) Text("-", color = c.mut, fontSize = 20.sp)
                                val ch = code.getOrNull(i)?.toString() ?: ""
                                Box(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(12.dp)).background(c.card)
                                    .then(if (i == code.length) Modifier.border(2.dp, c.pri, RoundedCornerShape(12.dp)) else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    Text(ch, color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                        Box(Modifier.size(1.dp)) { inner() }
                    }
                })
            invite?.let { inv ->
                Row(Modifier.fillMaxWidth().padding(top = 18.dp).card(c).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(inv.inviterName.take(1).ifEmpty { "?" }, Color(Family.COLORS[0]), 46.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("${josa(inv.inviterName, "이", "가")} '${inv.householdName}'에 초대했어요", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        if (inv.memberCount > 0) Text("${inv.memberCount}명이 쓰고 있어요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                Text("들어가면 이 폰에 적어 둔 내역은 백업 파일로 저장되고, '${inv.householdName}' 가계부로 바뀌어요.",
                    color = c.sub, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
            }
            if (note.isNotEmpty()) Text(note, color = c.priInk, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 14.dp))
            if (ui.busy && invite == null && code.length == 8) Text("코드 확인 중…", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 14.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            NameField("가족에게 보일 이름", myName) { myName = it }
            val ok = invite != null && myName.isNotBlank() && !ui.busy
            Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(54.dp).clip(RoundedCornerShape(18.dp)).background(if (ok) c.pri else c.card2)
                .clickable(enabled = ok) {
                    val inv = invite ?: return@clickable
                    scope.launch {
                        family.join(inv, myName).onSuccess { onBack() }
                            .onFailure { Toast.makeText(context, "들어가지 못했어요. " + failText(it), Toast.LENGTH_LONG).show() }
                    }
                }, contentAlignment = Alignment.Center) {
                if (ui.busy && invite != null) CircularProgressIndicator(Modifier.size(22.dp), color = c.onPri, strokeWidth = 2.dp)
                else Text("참여하기", color = if (ok) c.onPri else c.mut, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

// ───────── P6 가족 화면 · P7 구성원 ─────────

private val KOREAN = Locale.KOREAN
private val SEOUL = ZoneId.of("Asia/Seoul")
private fun dayLabel(ms: Long) = Instant.ofEpochMilli(ms).atZone(SEOUL).toLocalDate().let { "${it.monthValue}월 ${it.dayOfMonth}일" }
private fun timeLabel(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(SEOUL)
    val time = t.format(DateTimeFormatter.ofPattern("a h:mm", KOREAN))
    return if (t.toLocalDate() == LocalDate.now(SEOUL)) time else dayLabel(ms) + " " + time
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InFamily(family: Family, ui: FamilyUi, onRestore: (String, (Boolean) -> Unit) -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var editing by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Member?>(null) }
    var confirmKick by remember { mutableStateOf<Member?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun run(what: String, block: suspend () -> Result<*>, after: () -> Unit = {}) {
        scope.launch { block().onSuccess { after() }.onFailure { Toast.makeText(context, "$what 못했어요. " + failText(it), Toast.LENGTH_LONG).show() } }
    }
    val colorOf = ui.members.mapIndexed { i, m -> m.uid to Color(Family.COLORS[i % Family.COLORS.size]) }.toMap()
    val since = ui.members.mapNotNull { it.joinedAt.takeIf { t -> t > 0 } }.minOrNull()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(ui.name, color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text("${ui.members.size}명" + (since?.let { " · ${dayLabel(it)}부터" } ?: ""), color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Text("편집", color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { editing = true }.padding(10.dp))
        }
        // 상태 한 줄
        if (ui.syncing) {
            // 처음 올리기처럼 많을 때는 몇 건 올렸는지
            val big = ui.total >= 50
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp)) {
                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFC88A00)))
                    Text(if (big) "올리는 중… " + "%,d / %,d건".format(ui.sent, ui.total) else "맞추는 중…",
                        color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                }
                if (big) Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.line)) {
                    Box(Modifier.fillMaxWidth(ui.sent.toFloat() / ui.total).height(4.dp).clip(RoundedCornerShape(2.dp)).background(GREEN))
                }
                if (big) Text("중간에 앱을 닫아도 다음에 이어서 올라가요", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        } else if (ui.pending > 0 || ui.problem.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).clip(RoundedCornerShape(18.dp)).background(WARN_BG)
                .clickable { family.syncSoon() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFC88A00)))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(if (ui.pending > 0) "아직 안 올라간 게 ${ui.pending}건 있어요" else "아직 못 맞췄어요", color = WARN_INK, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(listOfNotNull(ui.problem.ifEmpty { null }, ui.lastSyncAt.takeIf { it > 0 }?.let { "마지막 업데이트 " + timeLabel(it) }).joinToString(" · "),
                        color = WARN_INK, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (ui.lastSyncAt > 0) GREEN else c.mut))
                Text(if (ui.lastSyncAt > 0) "최신 상태 · " + timeLabel(ui.lastSyncAt) else "아직 맞추기 전이에요",
                    color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp).weight(1f))
                Text("새로고침", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { family.syncSoon() }.padding(10.dp))
            }
        }
        // 구성원
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(horizontal = 16.dp, vertical = 4.dp)) {
            ui.members.forEachIndexed { i, m ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                val mine = m.uid == ui.user?.uid
                Row(Modifier.fillMaxWidth().then(if (ui.isOwner && !mine) Modifier.clickable { sheet = m } else Modifier).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(m.name.take(1).ifEmpty { "?" }, colorOf[m.uid] ?: c.mut, 44.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.name, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            if (mine) Text("나", color = c.mut, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
                            if (m.owner) Text("관리자", color = c.priInk, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp)).background(c.priSoft).padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        val sub = if (mine) ui.user?.email.orEmpty() else if (m.joinedAt > 0) "${dayLabel(m.joinedAt)}부터" else ""
                        if (sub.isNotEmpty()) Text(sub, color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (ui.isOwner && !mine) Text("•••", color = c.mut, fontSize = 14.sp)
                }
            }
        }
        // 초대 코드 (관리자)
        if (ui.isOwner) {
            val inv = ui.invite?.takeIf { it.valid() }
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c).padding(18.dp)) {
                if (inv == null) {
                    Text("가족 초대하기", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("코드를 만들어 보내면 24시간 안에 들어올 수 있어요", color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Pill("초대 코드 만들기", c.ink, c.card, Modifier.fillMaxWidth().padding(top = 14.dp), enabled = !ui.busy) { run("코드를 만들지", { family.makeInvite() }) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("초대 코드", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        val hours = ((inv.expiresAt - System.currentTimeMillis() + 3_599_999) / 3_600_000).coerceAtLeast(1)
                        Text("${hours}시간 남음", color = c.sub, fontSize = 13.sp)
                    }
                    Text(Remote.showCode(inv.code), color = c.ink, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp, modifier = Modifier.padding(top = 8.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("복사", c.ink, c.card2, Modifier.weight(1f)) {
                            clipboard.setText(AnnotatedString(Remote.showCode(inv.code)))
                            Toast.makeText(context, "코드를 복사했어요", Toast.LENGTH_SHORT).show()
                        }
                        Pill("보내기", c.card, c.ink, Modifier.weight(1f)) {
                            val text = "bud. 가족 가계부 '${ui.name}' 초대 코드예요\n${Remote.showCode(inv.code)}\n\nbud. › 더보기 › 가족 가계부 › 초대받았어요 에서 넣어 주세요. 24시간 동안 쓸 수 있어요."
                            AppLock.skipNext()
                            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "초대 코드 보내기")) }
                        }
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(c.card2).clickable(enabled = !ui.busy) { run("코드를 지우지", { family.deleteInvite() }) },
                            contentAlignment = Alignment.Center) { Icon(Icons.Close, c.sub, 18.dp) }
                    }
                }
            }
        }
        // 나가기 · 삭제
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).card(c)) {
            if (ui.isOwner) {
                Text("가족 가계부 삭제", color = c.priInk, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth().clickable { confirmDelete = true }.padding(18.dp))
            } else {
                Row(Modifier.fillMaxWidth().clickable { confirmLeave = true }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("가족 가계부 나가기", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Icon(Icons.Chevron, c.mut, 16.dp)
                }
            }
        }
        Backups(family, ui, onRestore, Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp))
    }

    if (editing) {
        var fName by remember { mutableStateOf(ui.name) }
        var myName by remember { mutableStateOf(ui.me?.name ?: "") }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("이름 바꾸기") },
            text = {
                Column {
                    if (ui.isOwner) { NameField("가족 이름", fName) { fName = it }; Spacer(Modifier.height(10.dp)) }
                    NameField("가족에게 보일 내 이름", myName) { myName = it }
                }
            },
            confirmButton = { TextButton({ run("바꾸지", { family.rename(if (ui.isOwner) fName else null, myName) }) { editing = false } },
                enabled = !ui.busy && fName.isNotBlank() && myName.isNotBlank()) { Text("저장", color = c.pri) } },
            dismissButton = { TextButton({ editing = false }) { Text("취소") } })
    }
    sheet?.let { m ->
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = c.card) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(m.name.take(1).ifEmpty { "?" }, colorOf[m.uid] ?: c.mut, 52.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(m.name, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        if (m.joinedAt > 0) Text("${dayLabel(m.joinedAt)}부터 함께", color = c.sub, fontSize = 14.sp)
                    }
                }
                Text("내보내기", color = c.priInk, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(12.dp)).clickable { confirmKick = m; sheet = null }.padding(vertical = 14.dp))
                Text("내보내도 ${josa(m.name, "이", "가")} 쓴 내역은 그대로 남아요.", color = c.sub, fontSize = 13.sp)
            }
        }
    }
    confirmKick?.let { m ->
        AlertDialog(onDismissRequest = { confirmKick = null }, title = { Text("${josa(m.name, "을", "를")} 내보낼까요?") },
            text = { Text("${m.name} 폰에서는 더 이상 같이 바뀌지 않아요. 다시 들어오려면 새 초대 코드가 필요해요.") },
            confirmButton = { TextButton({ run("내보내지", { family.removeMember(m.uid) }) { confirmKick = null } }, enabled = !ui.busy) { Text("내보내기", color = c.pri) } },
            dismissButton = { TextButton({ confirmKick = null }) { Text("취소") } })
    }
    if (confirmLeave) AlertDialog(onDismissRequest = { confirmLeave = false }, title = { Text("가족 가계부에서 나갈까요?") },
        text = { Text("지금까지 받은 자료는 이 폰에 남고, 앞으로는 혼자 쓰는 가계부가 돼요.") },
        confirmButton = { TextButton({ run("나가지", { family.leave() }) { confirmLeave = false } }, enabled = !ui.busy) { Text("나가기", color = c.pri) } },
        dismissButton = { TextButton({ confirmLeave = false }) { Text("취소") } })
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("'${ui.name}'${if (hasBatchim(ui.name)) "을" else "를"} 삭제할까요?") },
        text = { Text("가족 모두의 연결이 끊겨요. 각자 폰에 있는 자료는 그대로 남아요. 되돌릴 수 없어요.") },
        confirmButton = { TextButton({ run("삭제하지", { family.deleteFamily() }) { confirmDelete = false } }, enabled = !ui.busy) { Text("삭제", color = c.pri) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("취소") } })
}

@Composable
private fun Pill(text: String, ink: Color, bg: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(bg).then(if (bg == c.card) Modifier.border(1.dp, c.line, RoundedCornerShape(16.dp)) else Modifier)
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** 받침 있으면 true (한글이 아니면 false) */
internal fun hasBatchim(word: String): Boolean {
    val ch = word.trimEnd().lastOrNull() ?: return false
    return ch in '\uAC00'..'\uD7A3' && (ch - '\uAC00') % 28 != 0
}

/** 이름 + 조사: josa("엄마", "이", "가") → "엄마가", josa("지민", "이", "가") → "지민이" */
internal fun josa(word: String, withBatchim: String, without: String) = word + if (hasBatchim(word)) withBatchim else without

/** 아이콘 모서리 동그라미 (결정 ①)와 같은 색. ring: 겹쳐 놓을 때 바탕색 테두리 */
@Composable
fun Avatar(letter: String, color: Color, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, ring: Boolean = false) {
    val c = LocalAppColors.current
    Box(modifier.size(size).clip(CircleShape).then(if (ring) Modifier.background(c.bg).padding(2.dp).clip(CircleShape) else Modifier).background(color), contentAlignment = Alignment.Center) {
        Text(letter, color = Color.White, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.ExtraBold)
    }
}
