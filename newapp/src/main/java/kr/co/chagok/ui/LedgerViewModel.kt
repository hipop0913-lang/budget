package kr.co.chagok.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kr.co.chagok.ChagokApp
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetGroupEntity
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.Defaults
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.ImportResult
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Periods
import java.time.LocalDate
import java.time.YearMonth

data class Summary(val expense: Long = 0, val income: Long = 0) {
    val balance: Long get() = income - expense
}

data class DayGroup(val date: LocalDate, val entries: List<EntryEntity>) {
    val income: Long get() = entries.sumOf { it.incomeAmount }
    val expense: Long get() = entries.sumOf { it.expenseAmount }
}

data class AssetBalance(val asset: AssetEntity, val balance: Long)

data class LedgerData(
    val loaded: Boolean = false,
    val entries: List<EntryEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val assets: List<AssetEntity> = emptyList(),
    val groups: List<AssetGroupEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
)

data class ViewState(
    val month: YearMonth,
    val tab: Int = 0,
    val selected: LocalDate,
)

class LedgerViewModel(app: Application) : AndroidViewModel(app) {
    private val chagok = app as ChagokApp
    private val dao = chagok.db.dao()
    val settings = chagok.settings
    var periods: Periods = settings.periods()
        private set

    val data: StateFlow<LedgerData> = combine(
        dao.entries(), dao.categories(), dao.assets(), dao.assetGroups(), dao.budgets(),
    ) { e, c, a, g, b -> LedgerData(true, e, c, a, g, b) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LedgerData())

    private val today = LocalDate.now()
    val view = MutableStateFlow(ViewState(month = periods.period(today), selected = today))

    fun refreshPeriods() {
        periods = settings.periods()
        view.value = view.value.copy(month = periods.period(view.value.selected))
    }

    fun moveMonth(delta: Long) {
        val v = view.value
        val m = v.month.plusMonths(delta)
        val start = periods.start(m)
        val sel = if (m == periods.period(today)) today else start
        view.value = v.copy(month = m, selected = sel)
    }

    fun moveYear(delta: Long) = moveMonth(12 * delta)
    fun goToday() { view.value = view.value.copy(month = periods.period(today), selected = today) }
    fun setTab(t: Int) { view.value = view.value.copy(tab = t) }
    fun select(d: LocalDate) { view.value = view.value.copy(selected = d, month = periods.period(d)) }
    fun openMonth(m: YearMonth) { view.value = view.value.copy(month = m, tab = 0, selected = periods.start(m)) }

    // ---------- 계산 ----------
    fun inPeriod(entries: List<EntryEntity>, month: YearMonth): List<EntryEntity> {
        val s = periods.start(month).toString(); val e = periods.end(month).toString()
        return entries.filter { it.date >= s && it.date <= e }
    }

    fun summary(list: List<EntryEntity>) = Summary(list.sumOf { it.expenseAmount }, list.sumOf { it.incomeAmount })

    fun groups(list: List<EntryEntity>): List<DayGroup> =
        list.groupBy { LocalDate.parse(it.date) }.toSortedMap(compareByDescending { it }).map { (d, l) -> DayGroup(d, l) }

    fun wholeBudget(budgets: List<BudgetEntity>, month: YearMonth): Long =
        budgets.firstOrNull { it.month == month.toString() && it.category.isEmpty() }?.amount ?: 0

    fun balances(d: LedgerData): List<AssetBalance> {
        val map = HashMap<String, Long>()
        for (e in d.entries) {
            when (e.kind) {
                Kind.INCOME -> map[e.account] = (map[e.account] ?: 0) + e.amount
                Kind.EXPENSE -> map[e.account] = (map[e.account] ?: 0) - e.amount
                Kind.TRANSFER -> {
                    map[e.account] = (map[e.account] ?: 0) - e.amount - e.fee
                    map[e.toAccount] = (map[e.toAccount] ?: 0) + e.amount
                }
            }
        }
        return d.assets.filter { !it.archived }.map { AssetBalance(it, it.openingBalance + (map[it.name] ?: 0)) }
    }

    // ---------- 저장 ----------
    fun save(entry: EntryEntity, done: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = dao.saveEntry(entry)
        done(if (entry.id != 0L) entry.id else id)
    }

    fun delete(entry: EntryEntity) = viewModelScope.launch { dao.deleteEntry(entry) }

    fun startFresh() = viewModelScope.launch {
        if (dao.allCategories().isEmpty()) dao.insertCategories(Defaults.categories())
        if (dao.allAssetGroups().isEmpty()) dao.insertAssetGroups(Defaults.assetGroups())
        if (dao.allAssets().isEmpty()) dao.insertAssets(Defaults.assets())
        settings.started = true
        started.value = true
    }

    val started = MutableStateFlow(settings.started)

    init {
        // 저장된 자료가 있으면(백업을 불러왔거나 이미 쓰던 중) 처음 화면을 건너뛴다
        viewModelScope.launch {
            data.collect { if (it.loaded && it.categories.isNotEmpty() && !started.value) { settings.started = true; started.value = true } }
        }
    }

    fun importBackup(text: String, done: (Result<ImportResult>) -> Unit) = viewModelScope.launch {
        val r = runCatching { chagok.backup.import(text, settings) }
        if (r.isSuccess) { started.value = true; refreshPeriods() }
        done(r)
    }

    fun inspectBackup(text: String): Result<Map<String, Int>> = runCatching { chagok.backup.inspect(text) }

    fun exportBackup(done: (String) -> Unit) = viewModelScope.launch { done(chagok.backup.export(settings)) }
}
