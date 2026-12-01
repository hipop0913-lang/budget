package kr.co.chagok

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.Welcome
import kr.co.chagok.ui.assets.AssetsScreen
import kr.co.chagok.ui.common.EmptyNote
import kr.co.chagok.ui.common.FloatingNav
import kr.co.chagok.ui.entry.EntryEditor
import kr.co.chagok.ui.home.HomeScreen
import kr.co.chagok.ui.more.MoreScreen
import kr.co.chagok.ui.theme.ChagokTheme
import kr.co.chagok.ui.theme.LocalAppColors

class MainActivity : ComponentActivity() {
    private val vm: LedgerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            var theme by remember { mutableStateOf(vm.settings.theme) }
            ChagokTheme(theme) { AppRoot(vm) { theme = it } }
        }
    }
}

/** 화면 전환: 하단 탭 + 입력 화면 */
@Composable
fun AppRoot(vm: LedgerViewModel, onThemeChange: (String) -> Unit) {
    val c = LocalAppColors.current
    val started by vm.started.collectAsStateWithLifecycle()
    val view by vm.view.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var editing by remember { mutableStateOf<EntryEntity?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    if (!started) { Welcome(vm); return }
    if (creating || editing != null) {
        EntryEditor(vm, editing, if (view.tab == 1) view.selected else java.time.LocalDate.now()) { creating = false; editing = null }
        return
    }
    BackHandler(tab != 0) { tab = 0 }
    val bottom = WindowInsets.navigationBars.asPaddingValues()
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            when (tab) {
                0 -> HomeScreen(vm, bottom) { editing = it }
                1 -> Column(Modifier.padding(top = 24.dp)) { EmptyNote("통계는 다음 업데이트에서", "지금은 가계부 → 결산에서 분류별 지출을 볼 수 있어요.") }
                2 -> AssetsScreen(vm, bottom)
                else -> MoreScreen(vm, bottom, onThemeChange)
            }
        }
        FloatingNav(tab, { tab = it }, { creating = true }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}
