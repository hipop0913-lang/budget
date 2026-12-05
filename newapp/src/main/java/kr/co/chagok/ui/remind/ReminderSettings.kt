package kr.co.chagok.ui.remind

import android.Manifest
import android.content.Intent
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.remind.NEEDS_NOTIFICATION_PERMISSION
import kr.co.chagok.remind.Reminder
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.lock.AppLock
import kr.co.chagok.ui.theme.LocalAppColors

/** 매일 기록 알림 설정 (시안 ③) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSettings(vm: LedgerViewModel, onBack: () -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val s = vm.settings
    var on by remember { mutableStateOf(s.reminderOn) }
    var minutes by remember { mutableStateOf(s.reminderMinutes) }
    var days by remember { mutableStateOf(s.reminderDays) }
    var skip by remember { mutableStateOf(s.reminderSkipRecorded) }
    var picking by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(Reminder.canPost(context)) }
    BackHandler(onBack = onBack)
    fun apply() { Reminder.schedule(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = Reminder.canPost(context)
        if (ok) { on = true; s.reminderOn = true; apply() }
        else Toast.makeText(context, "알림을 허용해야 보낼 수 있어요", Toast.LENGTH_LONG).show()
    }
    fun toggle() {
        if (!on && NEEDS_NOTIFICATION_PERMISSION && !Reminder.canPost(context)) {
            AppLock.skipNext(); permission.launch(Manifest.permission.POST_NOTIFICATIONS); return
        }
        on = !on; s.reminderOn = on; apply()
    }
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text("매일 기록 알림", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 2.dp))
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).card(c).clickable(role = Role.Switch) { toggle() }.padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { contentDescription = "매일 기록 알림, " + if (on) "켜짐" else "꺼짐" }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("매일 기록 알림", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("정한 시간에 \"오늘 기록 아직 없어요\"", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Switch(on, { toggle() }, colors = SwitchDefaults.colors(checkedTrackColor = c.pri, checkedThumbColor = Color.White, uncheckedTrackColor = c.card2, uncheckedBorderColor = c.line, uncheckedThumbColor = c.mut))
        }
        if (on && !allowed) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).clip(RoundedCornerShape(16.dp)).background(c.priSoft)
            .clickable {
                AppLock.skipNext()
                runCatching { context.startActivity(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName)) }
            }.padding(14.dp)) {
            Text("휴대폰 설정에서 bud. 알림이 꺼져 있어요 · 눌러서 켜기", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(vertical = 4.dp).alpha(if (on) 1f else 0.45f)) {
            Row(Modifier.fillMaxWidth().clickable(enabled = on, role = Role.Button) { picking = true }.padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics { contentDescription = "알림 시간 ${Reminder.timeLabel(minutes)}, 눌러서 바꾸기" }, verticalAlignment = Alignment.CenterVertically) {
                Text("알림 시간", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(Reminder.timeLabel(minutes), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("요일", color = c.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(Reminder.daysLabel(days), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
                        val sel = days and (1 shl i) != 0
                        Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) c.pri else c.card2)
                            .clickable(enabled = on, role = Role.Checkbox) { days = days xor (1 shl i); s.reminderDays = days; apply() }
                            .semantics { contentDescription = "${d}요일" + if (sel) ", 켜짐" else "" }, contentAlignment = Alignment.Center) {
                            Text(d, color = if (sel) c.onPri else if (i == 0) c.sunday else c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().clickable(enabled = on, role = Role.Switch) { skip = !skip; s.reminderSkipRecorded = skip }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("이미 기록한 날은 안 보내기", color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (skip) "그날 내역이 하나라도 있으면 조용히 넘어가요" else "기록한 날도 \"더 있나요?\"로 보내요", color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                Switch(skip, { if (on) { skip = it; s.reminderSkipRecorded = it } }, enabled = on,
                    colors = SwitchDefaults.colors(checkedTrackColor = c.pri, checkedThumbColor = Color.White, uncheckedTrackColor = c.card2, uncheckedBorderColor = c.line, uncheckedThumbColor = c.mut))
            }
        }
        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).height(48.dp).clip(RoundedCornerShape(16.dp)).background(c.card)
            .clickable(role = Role.Button) {
                if (NEEDS_NOTIFICATION_PERMISSION && !Reminder.canPost(context)) { AppLock.skipNext(); permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                else { Reminder.fire(context, test = true); Toast.makeText(context, "알림을 보냈어요", Toast.LENGTH_SHORT).show() }
            }, contentAlignment = Alignment.Center) {
            Text("지금 한 번 보내 보기", color = c.priInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text("휴대폰 절전 상태에 따라 몇 분 늦게 올 수 있어요. 알림의 \"입력하기\"를 누르면 바로 입력 화면이 열려요.",
            color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp))
        Spacer(Modifier.height(24.dp))
    }
    if (picking) {
        val state = rememberTimePickerState(minutes / 60, minutes % 60, is24Hour = false)
        kr.co.chagok.ui.common.BudSheet({ picking = false }, "알림 시간") {
            Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                TimePicker(state, colors = TimePickerDefaults.colors(clockDialColor = c.card2, selectorColor = c.pri, timeSelectorSelectedContainerColor = c.priSoft,
                    timeSelectorSelectedContentColor = c.priInk, timeSelectorUnselectedContainerColor = c.card2, timeSelectorUnselectedContentColor = c.ink,
                    periodSelectorSelectedContainerColor = c.priSoft, periodSelectorSelectedContentColor = c.priInk, periodSelectorUnselectedContentColor = c.sub,
                    periodSelectorBorderColor = c.line, clockDialUnselectedContentColor = c.ink))
            }
            kr.co.chagok.ui.common.SheetButtons("확인", { minutes = state.hour * 60 + state.minute; s.reminderMinutes = minutes; apply(); picking = false }, { picking = false }, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
