package kr.co.chagok.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.co.chagok.data.Periods
import kr.co.chagok.ui.common.ChoiceRow
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.theme.AppColors
import kr.co.chagok.ui.theme.DarkColors
import kr.co.chagok.ui.theme.LightColors
import kr.co.chagok.ui.theme.LocalAppColors
import java.time.LocalDate

/** 설정 안의 한 화면: 뒤로 · 제목 · 내용 */
@Composable
fun SettingPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.Left, "뒤로", onBack)
            Text(title, color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 2.dp))
        }
        content()
    }
}

val THEME_LABELS = mapOf("light" to "라이트", "dark" to "다크", "system" to "휴대폰 설정")

/** 테마: 라이트 · 다크 · 휴대폰 설정. 미리보기를 누르면 바로 바뀜 */
@Composable
fun ThemePage(current: String, onPick: (String) -> Unit, onBack: () -> Unit) = SettingPage("테마", onBack) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PreviewOption("라이트", null, current == "light", { onPick("light") }, Modifier.weight(1f)) { MiniHome(LightColors) }
        PreviewOption("다크", null, current == "dark", { onPick("dark") }, Modifier.weight(1f)) { MiniHome(DarkColors) }
        PreviewOption("휴대폰 설정", null, current == "system", { onPick("system") }, Modifier.weight(1f)) {
            MiniHome(LightColors)
            Box(Modifier.fillMaxSize().clip(RightHalf)) { MiniHome(DarkColors) }
        }
    }
    Note(when (current) {
        "light" -> "휴대폰이 다크 모드여도 밝은 화면으로 보여요."
        "dark" -> "휴대폰 설정과 상관없이 어두운 화면으로 보여요."
        else -> "휴대폰이 다크 모드로 바뀌면 moa.도 같이 어두워져요."
    })
}

/** 자산 화면: 목록형 · 카드 넘기기 */
@Composable
fun AssetViewPage(current: String, onPick: (String) -> Unit, onBack: () -> Unit) = SettingPage("자산 화면", onBack) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PreviewOption("목록형", "한 목록으로 한눈에", current != "cards", { onPick("list") }, Modifier.weight(1f), 0.6f) { MiniAssetsList() }
        PreviewOption("카드 넘기기", "카드를 넘기며 크게", current == "cards", { onPick("cards") }, Modifier.weight(1f), 0.6f) { MiniAssetsCards() }
    }
    Note("카드 넘기기에서는 카드를 눌러 뒷면을, 꾹 눌러 자세한 내용을 봐요.")
}

/** 한 주 시작: 일요일 · 월요일 (가족 가계부면 가족 모두 같이, 웹과 같은 값) */
@Composable
fun WeekStartPage(current: Int, onPick: (Int) -> Unit, onBack: () -> Unit) = SettingPage("한 주 시작", onBack) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ChoiceRow("일요일", "달력 · 주간 보기가 일요일부터", current == 0) { onPick(0) }
        ChoiceRow("월요일", "달력 · 주간 보기가 월요일부터", current == 1) { onPick(1) }
    }
}

/** 한 달 시작일: 위에 지금 한 달 기간, 아래 날짜 */
@Composable
fun MonthStartPage(current: Int, onPick: (Int) -> Unit, today: LocalDate = LocalDate.now(), onBack: () -> Unit) = SettingPage("한 달 시작일", onBack) {
    val c = LocalAppColors.current
    val p = Periods(current)
    val m = p.period(today)
    val next = m.plusMonths(1)
    fun md(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일"
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).card(c).padding(16.dp)
        .semantics(mergeDescendants = true) {}) {
        Text("지금 한 달", color = c.sub, fontSize = 13.sp)
        Text("${md(p.start(m))} ~ ${md(p.end(m))}", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
        // 기간 막대: 오늘이 어디쯤인지
        val total = java.time.temporal.ChronoUnit.DAYS.between(p.start(m), p.end(m)) + 1
        val passed = java.time.temporal.ChronoUnit.DAYS.between(p.start(m), today) + 1
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(c.card2)) {
            Box(Modifier.fillMaxWidth((passed.toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(c.pri))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("오늘 ${md(today)} · ${passed}일째", color = c.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("${total - passed}일 남음", color = c.sub, fontSize = 12.sp)
        }
        Text("다음 한 달은 ${md(p.start(next))} ~ ${md(p.end(next))}", color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).card(c).padding(10.dp)) {
        for (w in 0 until 5) {
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val d = w * 7 + i + 1
                    val on = d == current
                    Box(Modifier.weight(1f).height(42.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.pri else Color.Transparent)
                        .then(if (d <= 31) Modifier.clickable(role = Role.RadioButton) { onPick(d) }.semantics { selected = on } else Modifier),
                        contentAlignment = Alignment.Center) {
                        if (d <= 31) Text("$d", fontSize = 15.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal, color = if (on) c.onPri else c.ink)
                    }
                }
            }
        }
    }
    Note("월급날 등 한 달을 시작할 날을 고르세요. 29~31일로 정하면 그 날이 없는 달은 말일부터 시작해요.")
}

/** 백업에 영수증 사진: 넣음 · 안 넣음 */
@Composable
fun PhotosPage(on: Boolean, count: Int, bytes: Long, onPick: (Boolean) -> Unit, onBack: () -> Unit) = SettingPage("백업에 영수증 사진", onBack) {
    val c = LocalAppColors.current
    val size = sizeLabel(bytes)
    // 백업 파일 미리보기: 무엇이 들어가는지
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).card(c).padding(16.dp)) {
        Text("백업 파일에 들어가는 것", color = c.sub, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        FileLine("내역 · 분류 · 자산 · 예산", "항상", true)
        FileLine("정기 일정 · 할부 · 메모", "항상", true)
        FileLine("영수증 사진 ${count}장", if (on) (size?.let { "약 $it" } ?: "넣음") else "안 넣음", on)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ChoiceRow("넣음", "다른 폰에서 불러와도 사진이 보여요. 사진이 많으면 파일이 커질 수 있어요.", on) { onPick(true) }
        ChoiceRow("안 넣음", "사진은 이 폰에만 남고 백업 파일이 가벼워요.", !on) { onPick(false) }
    }
    Note("사진은 어디에도 올라가지 않아요. 백업 파일을 저장할 때만 파일 안에 같이 들어가요.")
}

fun sizeLabel(bytes: Long): String? = when {
    bytes <= 0 -> null
    bytes < 1_000_000 -> "${maxOf(1, bytes / 1000)}KB"
    else -> String.format(java.util.Locale.US, "%.1fMB", bytes / 1_000_000.0)
}

@Composable
private fun FileLine(title: String, state: String, on: Boolean) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) c.priSoft else c.card2), contentAlignment = Alignment.Center) {
            if (on) Text("✓", color = c.priInk, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            else Box(Modifier.width(8.dp).height(2.dp).background(c.mut))
        }
        Text(title, color = if (on) c.ink else c.mut, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp).weight(1f))
        Text(state, color = c.sub, fontSize = 13.sp)
    }
}

@Composable
private fun Note(text: String) {
    val c = LocalAppColors.current
    Text(text, color = c.mut, fontSize = 12.sp, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp))
}

/** 미리보기 + 선택 동그라미 + 이름 */
@Composable
private fun PreviewOption(label: String, desc: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier, ratio: Float = 0.52f, preview: @Composable () -> Unit) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.RadioButton, onClick = onClick)
        .semantics(mergeDescendants = true) { this.selected = selected }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(shape)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) c.pri else c.line, shape)) {
            Box(Modifier.fillMaxSize().padding(if (selected) 2.5.dp else 1.dp).clip(RoundedCornerShape(14.dp))) { preview() }
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp).clip(CircleShape).then(
                if (selected) Modifier.background(c.pri) else Modifier.border(2.dp, c.mut, CircleShape)), contentAlignment = Alignment.Center) {
                if (selected) Box(Modifier.size(7.dp).clip(CircleShape).background(c.card))
            }
            Text(label, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp))
        }
        if (desc != null) Text(desc, color = c.sub, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp))
    }
}

private val RightHalf = GenericShape { size, _ -> addRect(Rect(size.width / 2, 0f, size.width, size.height)) }

@Composable
private fun Bar(color: Color, frac: Float, h: Dp, modifier: Modifier = Modifier) =
    Box(modifier) { Box(Modifier.fillMaxWidth(frac).height(h).clip(RoundedCornerShape(50)).background(color)) }

/** 작은 가계부 첫 화면 (색만 받아 그림) */
@Composable
private fun MiniHome(p: AppColors) {
    Column(Modifier.fillMaxSize().background(p.bg).padding(7.dp)) {
        Bar(p.ink, 0.42f, 6.dp, Modifier.padding(top = 2.dp))
        Column(Modifier.padding(top = 7.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.card).padding(6.dp)) {
            Bar(p.mut, 0.4f, 3.dp)
            Bar(p.ink, 0.72f, 6.dp, Modifier.padding(top = 4.dp))
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(p.card2)) {
                Box(Modifier.fillMaxWidth(0.6f).fillMaxHeight().background(p.pri))
            }
        }
        Column(Modifier.padding(top = 5.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.card).padding(horizontal = 6.dp, vertical = 3.dp)) {
            for (i in 0 until 4) {
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(p.tones[i].first))
                    Column(Modifier.padding(start = 4.dp).weight(1f)) {
                        Bar(p.ink.copy(alpha = 0.8f), 0.7f, 3.dp)
                        Bar(p.mut, 0.45f, 2.dp, Modifier.padding(top = 2.dp))
                    }
                    Box(Modifier.width(12.dp).height(3.dp).clip(RoundedCornerShape(50)).background(if (i == 1) p.inc else p.expInk))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        MiniNav(p)
    }
}

@Composable
private fun MiniNav(p: AppColors, active: Int = -1) {
    Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(p.navBg).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 0 until 5) {
            when {
                i == 2 -> Box(Modifier.size(9.dp).clip(CircleShape).background(p.pri))
                i == active -> Box(Modifier.width(12.dp).height(6.dp).clip(RoundedCornerShape(50)).background(p.navActiveBg))
                else -> Box(Modifier.size(4.dp).clip(CircleShape).background(p.navInactive))
            }
        }
    }
}

private val navy = Color(0xFF3A4566)
private val coral = Color(0xFFF26B5B)
private val chip = Color(0xFFF2CF7A)

@Composable
private fun MiniTitle(p: AppColors) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Bar(p.ink, 0.3f, 6.dp, Modifier.weight(1f))
        Box(Modifier.width(22.dp).height(10.dp).clip(RoundedCornerShape(50)).background(p.card))
    }
}

@Composable
private fun MiniRow(p: AppColors, pill: Color) {
    Row(Modifier.padding(vertical = 3.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(15.dp).height(8.dp).clip(RoundedCornerShape(50)).background(pill))
        Bar(p.ink.copy(alpha = 0.8f), 0.5f, 3.dp, Modifier.padding(start = 5.dp).weight(1f))
        Box(Modifier.size(3.dp).clip(CircleShape).background(p.mut))
    }
}

@Composable
private fun MiniCardRow(p: AppColors, color: Color) {
    Row(Modifier.padding(vertical = 3.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(17.dp).height(11.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Column(Modifier.padding(start = 5.dp).weight(1f)) {
            Bar(p.ink.copy(alpha = 0.8f), 0.55f, 3.dp)
            Bar(p.mut, 0.35f, 2.dp, Modifier.padding(top = 2.dp))
        }
        Box(Modifier.size(3.dp).clip(CircleShape).background(p.mut))
    }
}

@Composable
private fun MiniGroup(p: AppColors, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.card).padding(horizontal = 6.dp, vertical = 3.dp), content = content)
}

/** 작은 자산 목록형 */
@Composable
private fun MiniAssetsList() {
    val p = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(p.bg).padding(8.dp)) {
        MiniTitle(p)
        Bar(p.sub, 0.2f, 3.dp, Modifier.padding(top = 9.dp))
        MiniGroup(p) {
            MiniRow(p, p.card2)
            MiniRow(p, Color(0xFF1FA463))
            MiniRow(p, p.card2)
            MiniRow(p, Color(0xFFF2B53A))
        }
        Bar(p.sub, 0.2f, 3.dp, Modifier.padding(top = 8.dp))
        MiniGroup(p) {
            MiniCardRow(p, navy)
            MiniCardRow(p, coral)
        }
        Spacer(Modifier.weight(1f))
        MiniNav(p, 3)
    }
}

/** 작은 자산 카드 넘기기 */
@Composable
private fun MiniAssetsCards() {
    val p = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(p.bg).padding(8.dp)) {
        MiniTitle(p)
        Bar(p.sub, 0.2f, 3.dp, Modifier.padding(top = 9.dp))
        Row(Modifier.padding(top = 5.dp).fillMaxWidth()) {
            Column(Modifier.weight(1f).aspectRatio(1.55f).clip(RoundedCornerShape(6.dp)).background(navy).padding(5.dp)) {
                Bar(Color.White, 0.45f, 3.5.dp)
                Box(Modifier.padding(top = 4.dp).width(11.dp).height(8.dp).clip(RoundedCornerShape(2.dp)).background(chip))
                Spacer(Modifier.weight(1f))
                Bar(Color.White.copy(alpha = 0.8f), 0.5f, 2.5.dp)
            }
            Box(Modifier.padding(start = 4.dp).width(8.dp).aspectRatio(0.16f).clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)).background(coral))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
            Box(Modifier.width(8.dp).height(3.dp).clip(RoundedCornerShape(50)).background(p.pri))
            Box(Modifier.padding(start = 2.dp).size(3.dp).clip(CircleShape).background(p.line))
        }
        MiniGroup(p) {
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Bar(p.ink.copy(alpha = 0.8f), 0.5f, 3.dp, Modifier.weight(1f))
                Box(Modifier.width(14.dp).height(8.dp).clip(RoundedCornerShape(50)).background(p.card2))
            }
        }
        Bar(p.sub, 0.25f, 3.dp, Modifier.padding(top = 8.dp))
        MiniGroup(p) {
            MiniRow(p, p.card2)
            MiniRow(p, Color(0xFF1FA463))
            MiniRow(p, p.card2)
        }
        Spacer(Modifier.weight(1f))
        MiniNav(p, 3)
    }
}
