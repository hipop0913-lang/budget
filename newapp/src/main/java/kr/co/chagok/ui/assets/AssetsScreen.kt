package kr.co.chagok.ui.assets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.co.chagok.ui.LedgerViewModel
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.common.won
import kr.co.chagok.ui.theme.LocalAppColors

@Composable
fun AssetsScreen(vm: LedgerViewModel, bottom: PaddingValues) {
    val c = LocalAppColors.current
    val data by vm.data.collectAsStateWithLifecycle()
    val balances = vm.balances(data).filter { !it.asset.hidden }
    val total = balances.sumOf { it.balance }
    val groupOrder = data.groups.sortedBy { it.position }.map { it.name }
    val grouped = balances.groupBy { it.asset.groupName }.toList().sortedBy { (g, _) -> groupOrder.indexOf(g).let { if (it < 0) 999 else it } }
    LazyColumn(Modifier.fillMaxSize().background(c.bg), contentPadding = PaddingValues(bottom = bottom.calculateBottomPadding() + 96.dp)) {
        item {
            Text("자산", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(18.dp)) {
                Text("순자산", color = c.sub, fontSize = 13.sp)
                Text(won(total), color = c.ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            }
        }
        grouped.forEach { (group, items) ->
            item {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card(c).padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
                        Text(group, color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(won(items.sumOf { it.balance }), color = c.sub, fontSize = 13.sp)
                    }
                    items.sortedBy { it.asset.position }.forEach { b ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(b.asset.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(won(b.balance), color = if (b.balance < 0) c.pri else c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
