package kr.co.chagok.ui.common

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kr.co.chagok.ui.entry.Calc
import kr.co.chagok.ui.theme.LocalAppColors
import kr.co.chagok.ui.theme.Pretendard

/*
 * 앱 모양 창 (0.22.0, 기본 창 시안 ①): 휴대폰 기본 대화상자 대신 아래에서 올라오는 창.
 *  - BudSheet: 손잡이 + 제목 + ×, 아래에 내용
 *  - ConfirmSheet: 확인 (취소 · 실행 두 버튼)
 *  - ChoiceRow: 고르기 한 줄 (동그라미 선택)
 *  - AmountSheet: 금액 · 숫자 넣기 (앱 숫자판, 숫자판의 큰 버튼이 저장)
 *  - TextSheet: 글자 넣기 (휴대폰 키보드)
 *  - NumberPad: 금액 숫자판 (내역 입력 화면과 같은 것)
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudSheet(
    onDismiss: () -> Unit,
    title: String,
    text: String? = null,
    showClose: Boolean = true,
    secure: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalAppColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = c.card,
        properties = if (secure) ModalBottomSheetProperties(securePolicy = SecureFlagPolicy.SecureOn) else ModalBottomSheetDefaults.properties,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 12.dp).width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.line)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(end = 8.dp))
                if (showClose) Box(Modifier.size(34.dp).clip(CircleShape).background(c.card2).clickable(role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = "닫기" }, contentAlignment = Alignment.Center) { Icon(Icons.Close, c.sub, 16.dp) }
            }
            if (!text.isNullOrEmpty()) Text(text, color = c.sub, fontSize = 14.5.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
            content()
        }
    }
}

/** 창 아래 버튼: 취소(회색) + 실행(코랄). cancel 이 null 이면 실행 하나만 넓게 */
@Composable
fun SheetButtons(confirm: String, onConfirm: () -> Unit, onCancel: (() -> Unit)?, cancel: String = "취소", enabled: Boolean = true, modifier: Modifier = Modifier.padding(top = 22.dp)) {
    val c = LocalAppColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onCancel != null) SheetButton(cancel, c.card2, c.sub, Modifier.weight(1f), onClick = onCancel)
        SheetButton(confirm, if (enabled) c.pri else c.card2, if (enabled) c.onPri else c.mut, Modifier.weight(1f), enabled, onConfirm)
    }
}

@Composable
fun SheetButton(label: String, bg: Color, ink: Color, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.height(52.dp).clip(RoundedCornerShape(16.dp)).background(bg).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** 세 번째 고르기 (예: "내역까지 삭제"): 버튼 아래 글자만 있는 넓은 버튼 */
@Composable
fun SheetTextButton(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(44.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(label, color = if (danger) c.pri else c.sub, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** 확인 창: 제목 · 설명 + 취소 / 실행 */
@Composable
fun ConfirmSheet(title: String, text: String?, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, cancel: String? = "취소", enabled: Boolean = true) {
    BudSheet(onDismiss, title, text) {
        SheetButtons(confirm, onConfirm, if (cancel != null) onDismiss else null, cancel ?: "", enabled)
    }
}

/** 고르기 한 줄: 동그라미 + 제목 · 설명 */
@Composable
fun ChoiceRow(title: String, desc: String?, selected: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(if (selected) c.priSoft else c.card2)
            .then(if (selected) Modifier.border(1.5.dp, c.pri, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.padding(top = 1.dp).size(20.dp).clip(CircleShape).then(
            if (selected) Modifier.background(c.pri) else Modifier.border(2.dp, c.mut, CircleShape)), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(c.card))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = if (danger) c.pri else c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            if (!desc.isNullOrEmpty()) Text(desc, color = c.sub, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/**
 * 금액 · 숫자 넣기 창. 앱 숫자판으로 넣고 숫자판의 큰 버튼이 저장.
 * money = true 면 천 단위 반점 + "원" + 계산 기호, false 면 숫자만(suffix 붙임).
 * check 는 저장 전에 값 확인: 문제가 있으면 안내 문구를 돌려줌.
 */
@Composable
fun AmountSheet(
    title: String, hint: String?, initial: Long, onSave: (Long) -> Unit, onDismiss: () -> Unit,
    money: Boolean = true, suffix: String = "원", maxDigits: Int = 12,
    extraLabel: String? = null, onExtra: (() -> Unit)? = null,
    check: (Long) -> String? = { if (it <= 0) "금액을 넣어 주세요" else null },
    /** 금액 아래 덧붙이는 칸 (지금 입력한 값을 받음) */
    below: (@Composable (Long?) -> Unit)? = null,
) {
    val c = LocalAppColors.current
    var expr by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    var error by remember { mutableStateOf("") }
    val calc = money && Calc.hasOp(expr)
    val value = if (calc) Calc.eval(expr) else expr.toLongOrNull()
    BudSheet(onDismiss, title) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp).semantics(mergeDescendants = true) {
            contentDescription = "$title ${value ?: 0}$suffix"
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            // 입력 막대는 다음 숫자가 들어갈 자리(숫자 바로 뒤, 단위 앞). 비어 있으면 맨 앞
            if (calc) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Calc.pretty(expr), color = c.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Box(Modifier.padding(start = 2.dp).width(2.dp).height(16.dp).background(c.pri))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val shown = when { expr.isEmpty() -> "0"; value == null -> "?"; else -> if (money) num(value) else value.toString() }
                val big = if (shown.length > 11) 30.sp else 38.sp
                if (expr.isEmpty()) Box(Modifier.padding(end = 3.dp).width(2.dp).height(34.dp).background(c.pri))
                Text((if (calc) "= " else "") + shown, color = if (expr.isEmpty()) c.mut else c.ink, fontSize = big, fontWeight = FontWeight.Black, maxLines = 1)
                if (!calc && expr.isNotEmpty()) Box(Modifier.padding(start = 2.dp, end = 1.dp).width(2.dp).height(34.dp).background(c.pri))
                Text(suffix, color = c.sub, fontSize = 24.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 3.dp, top = 6.dp))
            }
            if (error.isNotEmpty()) Text(error, color = c.pri, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            else if (!hint.isNullOrEmpty()) Text(hint, color = c.sub, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            if (extraLabel != null && onExtra != null) Box(Modifier.padding(top = 10.dp).height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.card2)
                .clickable(role = Role.Button, onClick = onExtra).padding(horizontal = 14.dp).semantics { contentDescription = extraLabel }, contentAlignment = Alignment.Center) {
                Text(extraLabel, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        below?.invoke(value)
        Spacer(Modifier.height(14.dp))
        NumberPad(c.pri, ops = money, doneLabel = "저장", onClose = null, onKey = { k ->
            error = ""
            expr = if (money) Calc.press(expr, k) else when (k) { "C" -> ""; "⌫" -> expr.dropLast(1); else -> (expr + k).trimStart('0').take(maxDigits) }
        }, onDone = {
            val v = if (money && Calc.hasOp(expr)) Calc.eval(expr) else expr.toLongOrNull() ?: 0
            if (v == null) { error = "계산할 수 없는 식이에요"; return@NumberPad }
            val e = check(v)
            if (e != null) error = e else onSave(v)
        })
    }
}

/** 창 안 글자 칸: 위에 작은 이름, 누르면 코랄 테두리 (휴대폰 키보드) */
@Composable
fun SheetField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    maxLen: Int = 20, placeholder: String = "", multiline: Boolean = false, minHeight: Dp = 0.dp,
    keyboard: KeyboardOptions = KeyboardOptions.Default, focus: FocusRequester? = null, visual: VisualTransformation = VisualTransformation.None,
) {
    val c = LocalAppColors.current
    var focused by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Text(label, color = c.sub, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = maxOf(minHeight, 52.dp)).clip(RoundedCornerShape(14.dp)).background(c.card2)
            .border(if (focused) 2.dp else 1.dp, if (focused) c.pri else c.line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 14.dp)) {
            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, color = c.mut, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard,
                modifier = Modifier.padding(start = if (focused) 5.dp else 0.dp))
            BasicTextField(value, { onChange(it.take(maxLen)) }, singleLine = !multiline, keyboardOptions = keyboard, visualTransformation = visual,
                textStyle = TextStyle(color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard), cursorBrush = SolidColor(c.pri),
                modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                    .onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label })
        }
    }
}

/** 글자 넣기 창 (휴대폰 키보드). multiline 이면 여러 줄 */
@Composable
fun TextSheet(
    title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit,
    placeholder: String = "", maxLen: Int = 20, multiline: Boolean = false, confirm: String = "저장", text: String? = null,
    label: String = title, allowEmpty: Boolean = false,
) {
    val c = LocalAppColors.current
    var value by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(200); runCatching { focus.requestFocus() } }
    BudSheet(onDismiss, title, text) {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = if (multiline) 140.dp else 58.dp).clip(RoundedCornerShape(16.dp)).background(c.card2)
            .border(2.dp, c.pri, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 16.dp)) {
            if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, color = c.mut, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard,
                modifier = Modifier.padding(start = 5.dp)) // 이 창은 열리면 바로 입력 중
            BasicTextField(value, { value = it.take(maxLen) }, singleLine = !multiline,
                textStyle = TextStyle(color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = Pretendard), cursorBrush = SolidColor(c.pri),
                modifier = Modifier.fillMaxWidth().padding(end = if (multiline) 0.dp else 44.dp).focusRequester(focus).semantics { contentDescription = label })
            if (!multiline) Text("${value.length}/$maxLen", color = c.mut, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterEnd))
        }
        SheetButtons(confirm, { onSave(value.trim()) }, onDismiss, enabled = allowEmpty || value.isNotBlank(), modifier = Modifier.padding(top = 18.dp))
    }
}

/**
 * 금액 숫자판 (0.21.0 시안 ① 다섯 줄 한 판).
 *  1 2 3 + ⌫ / 4 5 6 − C / 7 8 9 × [완료] / 00 0 ÷ [완료]
 * ops = false 면 계산 기호 칸이 빠지고 숫자 · 지우기 · C · 완료만.
 * onClose 가 있으면 맨 위 손잡이(누르거나 아래로 밀면 닫힘). 누르는 순간 키보드 진동(휴대폰 설정 따름).
 */
@Composable
fun NumberPad(
    accent: Color, onKey: (String) -> Unit, onDone: () -> Unit, onClose: (() -> Unit)?,
    doneLabel: String = "완료", ops: Boolean = true, modifier: Modifier = Modifier,
) {
    val c = LocalAppColors.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val keyH = 56.dp
    val labels = mapOf("/" to "÷", "*" to "×", "-" to "−", "+" to "+")
    val names = mapOf("/" to "나누기", "*" to "곱하기", "-" to "빼기", "+" to "더하기", "C" to "모두 지우기", "." to "소수점", "⌫" to "지우기", "완료" to doneLabel)

    @Composable
    fun Key(k: String, m: Modifier, height: Dp = keyH) {
        val bs = k == "⌫"
        val done = k == "완료"
        val op = k in labels
        Box(
            m.height(height).padding(3.5.dp).clip(RoundedCornerShape(14.dp))
                .background(when { done -> accent; op -> c.priSoft; else -> c.card2 })
                .pointerInput(k) {
                    detectTapGestures(onPress = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (bs) {
                            // 꾹 누르면 0.4초 뒤부터 연속으로 지움
                            var repeated = false
                            val job = scope.launch {
                                delay(400)
                                while (true) {
                                    repeated = true
                                    onKey("⌫")
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    delay(55)
                                }
                            }
                            val released = tryAwaitRelease()
                            job.cancel()
                            if (released && !repeated) onKey(k)
                        } else if (tryAwaitRelease()) {
                            if (done) onDone() else onKey(k)
                        }
                    })
                }.semantics { contentDescription = names[k] ?: "숫자 $k" },
            contentAlignment = Alignment.Center,
        ) {
            when {
                bs -> Icon(Icons.Backspace, c.ink, 22.dp)
                else -> Text(if (done) doneLabel else labels[k] ?: k, color = when { done -> c.onPri; op -> c.priInk; else -> c.ink },
                    fontSize = when { done -> 17.sp; op -> 24.sp; k == "C" -> 20.sp; else -> 23.sp },
                    fontWeight = if (done || op) FontWeight.ExtraBold else FontWeight.SemiBold)
            }
        }
    }

    Column(modifier.fillMaxWidth()) {
        if (onClose != null) Box(Modifier.fillMaxWidth().height(22.dp).pointerInput(Unit) { detectTapGestures { onClose() } }
            .pointerInput(Unit) { detectVerticalDragGestures { _, dy: Float -> if (dy > 12f) onClose() } }
            .semantics { contentDescription = "키패드 닫기"; role = Role.Button }, contentAlignment = Alignment.Center) {
            Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.line))
        }
        if (ops) {
            Row(Modifier.fillMaxWidth()) { listOf("1", "2", "3", "+", "⌫").forEach { Key(it, Modifier.weight(1f)) } }
            Row(Modifier.fillMaxWidth()) { listOf("4", "5", "6", "-", "C").forEach { Key(it, Modifier.weight(1f)) } }
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(4f)) {
                    Row(Modifier.fillMaxWidth()) { listOf("7", "8", "9", "*").forEach { Key(it, Modifier.weight(1f)) } }
                    // 0.56.0: 소수점 (예산 × 0.8 같은 계산)
                    Row(Modifier.fillMaxWidth()) { listOf("00", "0", ".", "/").forEach { Key(it, Modifier.weight(1f)) } }
                }
                Key("완료", Modifier.weight(1f), keyH * 2)
            }
        } else {
            Row(Modifier.fillMaxWidth()) { listOf("1", "2", "3", "⌫").forEach { Key(it, Modifier.weight(1f)) } }
            Row(Modifier.fillMaxWidth()) { listOf("4", "5", "6", "C").forEach { Key(it, Modifier.weight(1f)) } }
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(3f)) {
                    Row(Modifier.fillMaxWidth()) { listOf("7", "8", "9").forEach { Key(it, Modifier.weight(1f)) } }
                    Row(Modifier.fillMaxWidth()) { Key("0", Modifier.weight(3f)) }
                }
                Key("완료", Modifier.weight(1f), keyH * 2)
            }
        }
    }
}
