package kr.co.chagok.ui.inbox

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.collect.Collector
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.InboxStatus
import kr.co.chagok.data.Kind
import kr.co.chagok.data.NotificationParser
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.CategoryBadge
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.assetLabel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 알림 보낸 앱 표시 색 (앱마다 늘 같은 색) */
private val APP_COLORS = listOf(
    Color(0xFF16A36A) to Color.White, Color(0xFFFFBC00) to Color(0xFF3B2A06), Color(0xFF222428) to Color.White,
    Color(0xFF2176FF) to Color.White, Color(0xFF7B4DEB) to Color.White, Color(0xFFF25B50) to Color.White,
)

@Composable
fun AppPill(item: InboxEntity) {
    val (bg, fg) = if (item.pkg == "paste") Color(0xFF9AA0AA) to Color.White else APP_COLORS[Math.floorMod(item.pkg.hashCode(), APP_COLORS.size)]
    Box(Modifier.height(24.dp).clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
        Text(item.appName.ifBlank { item.pkg }, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

fun whenLabel(at: Long): String {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    val d = t.toLocalDate(); val today = LocalDate.now()
    val hm = t.format(DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN))
    return when (d) { today -> hm; today.minusDays(1) -> "어제 $hm"; else -> t.format(DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)) }
}

/** 확인할 알림 (시안 N-1 카드 목록) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(vm: LedgerViewModel, onBack: () -> Unit, onSettings: () -> Unit, onEdit: (InboxEntity, EntryEntity) -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val data by vm.data.collectAsStateWithLifecycle()
    val pending by vm.pendingInbox.collectAsStateWithLifecycle()
    val handled by vm.handledInbox.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var original by remember { mutableStateOf<InboxEntity?>(null) }
    var dup by remember { mutableStateOf<Triple<InboxEntity, EntryEntity, EntryEntity>?>(null) } // 알림, 저장할 내역, 비슷한 내역
    var askClear by remember { mutableStateOf(false) }
    val icons = remember(data.categories) { data.categories.filter { it.isRoot }.associate { (if (it.income) "1:" else "0:") + it.name to it.icon } }
    BackHandler(onBack = onBack)

    fun quickSave(item: InboxEntity, entry: EntryEntity) {
        val d = vm.duplicateOf(entry)
        if (d != null) dup = Triple(item, entry, d) else vm.saveInbox(item, entry)
    }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text(if (pending.isEmpty()) "은행·카드 알림" else "확인할 알림 ${pending.size}건", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 2.dp))
            IconButton(Icons.Gear, "알림 모으기 설정", onSettings, tint = c.sub)
        }
        Row(Modifier.padding(start = 16.dp, top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("확인 대기 ${pending.size}", "처리 내역").forEachIndexed { i, label ->
                val on = i == tab
                Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) c.pri else c.card).clickable(role = Role.Tab) { tab = i }
                    .padding(horizontal = 14.dp).semantics { contentDescription = label + if (on) ", 선택됨" else "" }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (on) c.onPri else c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (tab == 0) {
            val suggestions = pending.map { it to vm.suggest(it, data) }
            val quickCount = suggestions.count { it.second.quick }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (pending.isEmpty()) item { EmptyInbox(Collector.enabled(context), onSettings) }
                items(suggestions, key = { it.first.id }) { (item, sg) ->
                    InboxCard(item, sg, icons, onOriginal = { original = item },
                        onQuick = { quickSave(item, sg.entry) }, onEdit = { onEdit(item, sg.entry) }, onIgnore = { vm.ignoreInbox(item) })
                }
                if (quickCount >= 2) item {
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.ink)
                        .clickable(role = Role.Button) {
                            vm.saveAllSuggested { saved, left ->
                                Toast.makeText(context, "${saved}건 저장했어요" + if (left > 0) " · 확인이 필요한 ${left}건은 남겨뒀어요" else "", Toast.LENGTH_LONG).show()
                            }
                        }, contentAlignment = Alignment.Center) {
                        Text("추천대로 ${quickCount}건 모두 저장", color = c.bg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text("분류가 확실한 것만 저장하고, 중복 의심·확인 필요는 남겨요", color = c.mut, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (handled.isEmpty()) item { Text("처리한 알림이 없어요", color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(24.dp)) }
                items(handled, key = { it.id }) { item -> HistoryRow(item, onOriginal = { original = item }, onRestore = { vm.restoreInbox(item) }) }
                if (handled.isNotEmpty()) item {
                    Text("처리 내역 비우기", color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, top = 14.dp).clip(RoundedCornerShape(8.dp)).clickable { askClear = true }.padding(6.dp))
                }
            }
        }
    }

    original?.let { o -> OriginalSheet(o) { original = null } }
    dup?.let { (item, entry, same) ->
        ModalBottomSheet(onDismissRequest = { dup = null }, containerColor = c.card) {
            Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFF3CC)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⚠", color = Color(0xFF7A5600), fontSize = 16.sp)
                    Text("같은 날짜·금액 내역이 이미 있어요", color = Color(0xFF7A5600), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val root = same.category.substringBefore(" › ")
                    CategoryBadge(root, icons[(if (same.kind == Kind.INCOME) "1:" else "0:") + root] ?: "", same.kind, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(same.note.ifBlank { same.counterparty.ifBlank { same.category.ifBlank { "내역" } } }, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${same.category.ifBlank { "미분류" }} · ${same.date}", color = c.sub, fontSize = 12.sp)
                    }
                    Text(num(same.amount), color = if (same.kind == Kind.INCOME) c.inc else c.pri, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text("알림 원문", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 2.dp))
                Text((item.title + "\n" + item.body).trim(), color = c.ink, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(12.dp))
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).clickable(role = Role.Button) { vm.ignoreInbox(item); dup = null }, contentAlignment = Alignment.Center) {
                        Text("중복이라 무시", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(c.pri).clickable(role = Role.Button) { vm.saveInbox(item, entry); dup = null }, contentAlignment = Alignment.Center) {
                        Text("그래도 저장", color = c.onPri, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
    if (askClear) AlertDialog(onDismissRequest = { askClear = false }, title = { Text("처리 내역을 비울까요?") },
        text = { Text("저장하거나 무시한 알림 목록을 지워요. 가계부 내역과 확인 대기 알림은 그대로예요.") },
        confirmButton = { TextButton({ vm.clearInboxHistory(); askClear = false }) { Text("비우기", color = c.pri) } },
        dismissButton = { TextButton({ askClear = false }) { Text("취소") } })
}

@Composable
private fun EmptyInbox(enabled: Boolean, onSettings: () -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().padding(16.dp).card(c).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (enabled) "확인할 알림이 없어요" else "알림 모으기가 꺼져 있어요", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(if (enabled) "고른 은행·카드 앱에서 거래 알림이 오면 여기에 모여요." else "알림 접근을 허용하고 은행·카드 앱을 고르면\n새로 오는 거래 알림이 여기에 모여요.",
            color = c.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (!enabled) Box(Modifier.padding(top = 14.dp).height(44.dp).clip(RoundedCornerShape(14.dp)).background(c.pri).clickable(role = Role.Button, onClick = onSettings).padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center) { Text("설정하러 가기", color = c.onPri, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
    }
}

@Composable
private fun InboxCard(item: InboxEntity, sg: kr.co.chagok.collect.Suggestion, icons: Map<String, String>, onOriginal: () -> Unit, onQuick: () -> Unit, onEdit: () -> Unit, onIgnore: () -> Unit) {
    val c = LocalAppColors.current
    val e = sg.entry
    val income = e.kind == Kind.INCOME
    val kc = when (e.kind) { Kind.INCOME -> c.inc; Kind.TRANSFER -> c.transfer; else -> c.pri }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).card(c).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppPill(item)
            Text(whenLabel(item.postedAt), color = c.mut, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Text("원문 ›", color = c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOriginal).padding(4.dp))
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val root = e.category.substringBefore(" › ")
            CategoryBadge(root, icons[(if (income) "1:" else "0:") + root] ?: "", e.kind, 42.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.party.ifBlank { NotificationParser.label(item.kind) }, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(e.category.ifBlank { if (e.kind == Kind.TRANSFER) "이체" else "분류 고르기" }, assetLabel(e.account)).joinToString(" · "),
                    color = if (e.category.isBlank() && e.kind != Kind.TRANSFER) c.mut else c.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (item.amount > 0) (if (income) "+" else if (e.kind == Kind.TRANSFER) "" else "-") + num(item.amount) else "금액 ?", color = kc, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text(NotificationParser.label(item.kind), color = kc, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (sg.note.isNotEmpty()) Text("ⓘ " + sg.note, color = Color(0xFF8A5A00), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        else if (sg.reason.isNotEmpty()) Text("✨ " + sg.reason, color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sg.quick) Btn("바로 저장", kc, Color.White, 1.4f, onQuick)
            Btn("고쳐서 저장", if (sg.quick) c.card2 else c.pri, if (sg.quick) c.ink else c.onPri, 1.2f, onEdit)
            Btn("무시", c.card2, c.sub, 0.7f, onIgnore)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Btn(label: String, bg: Color, fg: Color, w: Float, onClick: () -> Unit) {
    Box(Modifier.weight(w).height(44.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center) { Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
}

@Composable
private fun HistoryRow(item: InboxEntity, onOriginal: () -> Unit, onRestore: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).card(c, 18.dp).clickable(onClick = onOriginal).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppPill(item)
                Text(whenLabel(item.postedAt), color = c.mut, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
            }
            Text(item.party.ifBlank { NotificationParser.label(item.kind) } + (if (item.amount > 0) " · ${num(item.amount)}원" else ""),
                color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
        }
        val saved = item.status == InboxStatus.SAVED
        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (saved) c.incSoft else c.card2).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(if (saved) "저장됨" else "무시함", color = if (saved) c.incInk else c.sub, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        if (!saved) Text("되돌리기", color = c.priInk, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onRestore).padding(6.dp).semantics { contentDescription = "다시 확인 대기로" })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OriginalSheet(item: InboxEntity, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppPill(item)
                Text("받은 시각 " + whenLabel(item.postedAt), color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
            Text("알림 원문", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
            SelectionContainer {
                Text((item.title + "\n" + item.body).trim(), color = c.ink, fontSize = 14.sp, lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()).clip(RoundedCornerShape(14.dp)).background(c.card2).padding(14.dp))
            }
            Text("읽은 값 · ${NotificationParser.label(item.kind)} · ${if (item.amount > 0) num(item.amount) + "원" else "금액 없음"} · ${item.date}${if (item.time.isNotEmpty()) " " + item.time else ""}" +
                (if (item.party.isNotEmpty()) " · ${item.party}" else ""), color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
}
