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
import kotlinx.coroutines.sync.withLock
import kr.co.chagok.ChagokApp
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.FavoriteEntity
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.InstallmentPartEntity
import kr.co.chagok.data.Recur
import kr.co.chagok.data.RecurRunner
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleRunEntity
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.InboxStatus
import kr.co.chagok.collect.Collector
import kr.co.chagok.collect.Suggest
import kr.co.chagok.collect.Suggestion
import kr.co.chagok.data.AssetGroupEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.CardVault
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

data class RecurData(
    val schedules: List<ScheduleEntity> = emptyList(),
    val runs: List<ScheduleRunEntity> = emptyList(),
    val installments: List<InstallmentEntity> = emptyList(),
    val parts: List<InstallmentPartEntity> = emptyList(),
    val favorites: List<FavoriteEntity> = emptyList(),
)

data class ViewState(
    val month: YearMonth,
    val tab: Int = 0,
    val selected: LocalDate,
    /** 화면이 알고 있는 오늘. 자정이 지나면 rollDay()가 바꾼다 */
    val day: LocalDate = selected,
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

    /** 오늘 날짜. 앱을 켜 둔 채 자정을 넘겨도 맞게 매번 새로 읽는다 (테스트에서 바꿔 끼움) */
    internal var clock: () -> LocalDate = { LocalDate.now() }
    private val today: LocalDate get() = clock()

    /** 검색 조건 (내역 고치고 돌아와도 남게) */
    val search = MutableStateFlow(kr.co.chagok.ui.search.SearchQuery())

    /** 위젯 · 알림에서 "바로 입력"으로 열었을 때 */
    val requestNew = MutableStateFlow(false)

    // ---------- 월 메모 ----------
    val notes: StateFlow<List<kr.co.chagok.data.NoteEntity>> = dao.notes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun saveNote(month: YearMonth, id: Long, body: String) = viewModelScope.launch {
        val b = body.trim()
        if (b.isEmpty()) { if (id != 0L) dao.deleteNote(kr.co.chagok.data.NoteEntity(id, month.toString(), "")); return@launch }
        dao.saveNote(kr.co.chagok.data.NoteEntity(id, month.toString(), b))
    }

    fun deleteNote(n: kr.co.chagok.data.NoteEntity) = viewModelScope.launch { dao.deleteNote(n) }

    /** 앱 잠금 중인지. 앱을 처음 켤 때 잠금이 켜져 있으면 잠긴 채로 시작 */
    val locked = MutableStateFlow(settings.lockOn && kr.co.chagok.ui.lock.AppLock.deviceSecure(app))
    val view = MutableStateFlow(ViewState(month = periods.period(today), selected = today))

    fun refreshPeriods() {
        periods = settings.periods()
        view.value = view.value.copy(month = periods.period(view.value.selected))
    }

    fun moveMonth(delta: Long) {
        val v = view.value
        val m = v.month.plusMonths(delta)
        val start = periods.start(m)
        val t = today
        val sel = if (m == periods.period(t)) t else start
        view.value = v.copy(month = m, selected = sel)
    }

    /** 통계에서 막대를 눌러 그 달 보기 (가계부 탭 종류는 그대로) */
    fun showMonth(m: YearMonth) {
        val t = today
        val sel = if (m == periods.period(t)) t else periods.start(m)
        view.value = view.value.copy(month = m, selected = sel)
    }

    fun moveYear(delta: Long) = moveMonth(12 * delta)
    fun goToday() { val t = today; view.value = view.value.copy(month = periods.period(t), selected = t, day = t) }

    /** 날짜가 바뀌었으면 화면을 새 오늘에 맞춘다. 어제(그때의 오늘)를 보고 있었으면 오늘로 옮기고, 다른 날을 보고 있었으면 그대로 둔다 */
    fun rollDay() {
        val t = today; val v = view.value
        if (v.day == t) return
        view.value = if (v.selected == v.day) v.copy(month = periods.period(t), selected = t, day = t) else v.copy(day = t)
    }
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

    // ---------- 예산 ----------
    fun saveBudget(month: YearMonth, category: String, amount: Long) = viewModelScope.launch {
        if (amount > 0) dao.saveBudgets(listOf(BudgetEntity(month.toString(), category, amount))) else dao.deleteBudget(month.toString(), category)
    }

    fun deleteBudget(month: YearMonth, category: String) = viewModelScope.launch { dao.deleteBudget(month.toString(), category) }

    /** 지난달 예산을 이 달로 (이 달 예산은 지난달 것으로 바뀜) */
    fun copyBudgets(from: YearMonth, to: YearMonth) = viewModelScope.launch {
        val src = dao.allBudgets().filter { it.month == from.toString() }
        if (src.isEmpty()) return@launch
        dao.deleteBudgetsOfMonth(to.toString())
        dao.saveBudgets(src.map { it.copy(month = to.toString()) })
    }

    fun balances(d: LedgerData): List<AssetBalance> = balancesOf(d.entries, d.assets)

    companion object {
        /** 자산별 잔액: 시작 잔액 + 수입 − 지출, 이체는 출금 쪽에서 금액 + 수수료를 빼고 입금 쪽에 금액을 더함 */
        fun balancesOf(entries: List<EntryEntity>, assets: List<AssetEntity>): List<AssetBalance> {
            val map = HashMap<String, Long>()
            for (e in entries) {
                when (e.kind) {
                    Kind.INCOME -> map[e.account] = (map[e.account] ?: 0) + e.amount
                    Kind.EXPENSE -> map[e.account] = (map[e.account] ?: 0) - e.amount
                    Kind.TRANSFER -> {
                        map[e.account] = (map[e.account] ?: 0) - e.amount - e.fee
                        map[e.toAccount] = (map[e.toAccount] ?: 0) + e.amount
                    }
                }
            }
            return assets.filter { !it.archived }.map { AssetBalance(it, it.openingBalance + (map[it.name] ?: 0)) }
        }
    }

    // ---------- 저장 ----------
    fun save(entry: EntryEntity, done: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = dao.saveEntry(entry)
        done(if (entry.id != 0L) entry.id else id)
    }

    /** 새 내역 처음 날짜 (EntryDate 참고) */
    fun newEntryDate(calendarDay: LocalDate?, today: LocalDate = LocalDate.now()): LocalDate =
        kr.co.chagok.data.EntryDate.default(today, calendarDay, settings.lastEntryDate, settings.lastEntrySavedOn)

    /** 새로 입력한 내역의 날짜를 기억 (다음 입력의 처음 날짜) */
    fun rememberEntryDate(date: String, today: LocalDate = LocalDate.now()) {
        settings.lastEntryDate = date; settings.lastEntrySavedOn = today.toString()
    }

    fun delete(entry: EntryEntity) = viewModelScope.launch { dao.deleteEntry(entry) }

    // ---------- 정기 · 할부 · 즐겨찾기 ----------
    val recur: StateFlow<RecurData> = combine(
        dao.schedules(), dao.scheduleRuns(), dao.installments(), dao.installmentParts(), dao.favorites(),
    ) { s, r, i, p, f -> RecurData(s, r, i, p, f) }.stateIn(viewModelScope, SharingStarted.Eagerly, RecurData())

    /** 그날이 온 일정 · 할부 회차 입력 (앱을 열 때마다). 기존 앱 자료는 처음 한 번 옮김 */
    fun processDue(afterImport: Boolean = false) = viewModelScope.launch {
        if (!settings.started) return@launch
        runCatching { chagok.backup.adoptLegacyRecurOnce(settings) }
        splitCategories(force = afterImport)
        RecurRunner(dao).run()
    }

    /** 고정지출 분류 정리 (이 폰에서 처음 한 번 · 백업을 불러온 뒤). 바뀌었으면 가족에게도 */
    private suspend fun splitCategories(force: Boolean) {
        if (!force && settings.categorySplitDone) return
        val r = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { kr.co.chagok.data.CategorySplit.run(chagok.db) } }
        if (r.isSuccess) {
            settings.categorySplitDone = true
            if (r.getOrDefault(false)) chagok.family.syncSoon()
        }
    }

    fun saveSchedule(s: ScheduleEntity, done: () -> Unit = {}) = viewModelScope.launch {
        val start = LocalDate.parse(s.startDate)
        // 시작일 · 반복을 바꾸면 다음 날짜를 다시 계산 (오늘 이전이면 오늘부터)
        val next = Recur.firstOnOrAfter(maxOf(start, if (s.id == 0L) start else LocalDate.now()), s.freq, s.anchor)
        dao.saveSchedule(s.copy(nextDate = next.toString(), position = if (s.id == 0L) (recur.value.schedules.maxOfOrNull { it.position } ?: 0) + 1 else s.position))
        RecurRunner(dao).run()
        done()
    }

    fun deleteSchedule(s: ScheduleEntity) = viewModelScope.launch { dao.deleteRunsOf(s.id); dao.deleteSchedule(s) }

    /** 확인하고 입력: 저장한 내역 번호를 그날 기록에 */
    fun markRun(scheduleId: Long, date: String, entryId: Long) = viewModelScope.launch { dao.saveRun(ScheduleRunEntity(scheduleId, date, entryId)) }

    /** 할부 등록: 첫 회 = 고른 날짜, 지난 회차는 바로 입력 */
    /**
     * 할부 만들기. replace 가 있으면 그 내역(일시불로 저장했던 것)을 지우고 할부로 바꿈.
     * 메모 · 사진 · 시각은 1회차 내역에 붙임. done 에 1회차 내역 번호 (아직 날이 안 왔으면 0)
     */
    fun createInstallment(entry: EntryEntity, months: Int, replace: EntryEntity? = null, done: (Long) -> Unit = {}) = viewModelScope.launch {
        if (replace != null && replace.id > 0) dao.deleteEntry(replace)
        val id = dao.saveInstallment(InstallmentEntity(
            name = entry.note.ifBlank { entry.counterparty.ifBlank { entry.subCategory.ifBlank { entry.rootCategory.ifBlank { "할부" } } } },
            total = entry.amount, months = months, startDate = entry.date, category = entry.category, account = entry.account,
            note = entry.note.ifBlank { entry.counterparty }, counterparty = entry.counterparty,
        ))
        RecurRunner(dao).run()
        val first = dao.allInstallmentParts().firstOrNull { it.installmentId == id && it.number == 1 }?.entryId ?: 0
        if (first > 0 && (entry.memo.isNotBlank() || entry.photoUri.isNotBlank() || entry.time.isNotBlank())) {
            dao.allEntries().firstOrNull { it.id == first }?.let { dao.saveEntry(it.copy(memo = entry.memo, photoUri = entry.photoUri, time = entry.time)) }
        }
        done(first)
    }

    /** 할부로 안 묶인 회차 내역을 할부 하나로 묶음 (0.49.10). 있는 내역은 회차에 잇고, 내역 없는 지난 회차는 '이미 입력됨'으로 둬서 다시 안 들어가게 함 */
    fun bindInstallment(g: kr.co.chagok.ui.recur.LooseInstallment) = viewModelScope.launch {
        val id = dao.saveInstallment(InstallmentEntity(name = g.name, total = g.total, months = g.months, startDate = g.start.toString(),
            category = g.category, account = g.account, note = g.name, counterparty = g.counterparty))
        val today = LocalDate.now()
        for (n in 1..g.months) {
            val hit = g.found.firstOrNull { it.first == n }?.second
            val d = Recur.partDate(g.start, n)
            if (hit != null) dao.addPart(InstallmentPartEntity(id, n, hit.id, hit.date))
            else if (!d.isAfter(today)) dao.addPart(InstallmentPartEntity(id, n, 0, d.toString()))
        }
    }

    /** 남은 금액 한 번에 정리 */
    fun payOffInstallment(i: InstallmentEntity, remaining: Long) = viewModelScope.launch {
        if (remaining > 0) dao.saveEntry(EntryEntity(kind = Kind.EXPENSE, amount = remaining, category = i.category, note = "${i.note.ifBlank { i.name }} (남은 금액)",
            date = LocalDate.now().toString(), account = i.account, counterparty = i.counterparty, createdAt = System.currentTimeMillis()))
        dao.saveInstallment(i.copy(closed = true))
    }

    /** 앞으로 회차 멈춤 (입력된 내역은 그대로) */
    fun stopInstallment(i: InstallmentEntity) = viewModelScope.launch { dao.saveInstallment(i.copy(closed = true)) }

    /** 할부와 입력된 회차 내역까지 삭제 */
    fun deleteInstallment(i: InstallmentEntity, withEntries: Boolean) = viewModelScope.launch {
        if (withEntries) dao.deleteEntriesById(recur.value.parts.filter { it.installmentId == i.id && it.entryId > 0 }.map { it.entryId })
        dao.deletePartsOf(i.id); dao.deleteInstallment(i)
    }

    fun saveFavorite(f: FavoriteEntity, done: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val same = recur.value.favorites.any { it.id != f.id && it.kind == f.kind && it.amount == f.amount && it.category == f.category && it.note == f.note && it.counterparty == f.counterparty && it.account == f.account }
        if (same) { done(false); return@launch }
        dao.saveFavorite(if (f.id == 0L) f.copy(position = (recur.value.favorites.maxOfOrNull { it.position } ?: 0) + 1) else f)
        done(true)
    }

    fun deleteFavorite(f: FavoriteEntity) = viewModelScope.launch { dao.deleteFavorite(f) }

    // ---------- 은행·카드 알림 보관함 ----------
    val pendingInbox: StateFlow<List<InboxEntity>> = dao.pendingInbox().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val handledInbox: StateFlow<List<InboxEntity>> = dao.handledInbox().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun suggest(item: InboxEntity, d: LedgerData = data.value): Suggestion =
        Suggest.of(item, d.entries, d.categories, d.assets, Collector.assetFor(getApplication(), item.pkg),
            chagok.family.ui.value.let { f -> if (f.inFamily) f.user?.uid ?: "" else "" })

    fun duplicateOf(entry: EntryEntity): kr.co.chagok.collect.Matching.Dup? = kr.co.chagok.collect.Matching.duplicate(entry, data.value.entries)

    /** 알림을 내역으로 저장 (두 번 눌러도 한 번만). done(true) = 저장함 */
    fun saveInbox(item: InboxEntity, entry: EntryEntity, done: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val id = runCatching { dao.saveFromInbox(item.id, entry, System.currentTimeMillis()) }.getOrDefault(-1L)
        done(id > 0)
    }

    /** 이 알림과 같은 정기지출 (0.40.0) */
    fun recurMatch(item: InboxEntity, d: LedgerData = data.value, r: RecurData = recur.value): kr.co.chagok.collect.RecurMatch.Match? =
        kr.co.chagok.collect.RecurMatch.find(item.kind, item.amount, item.party, item.date, mySchedules(r), r.runs, d.entries)

    /** 내 알림과 비교할 정기지출 (가족 공통 · 내 것) */
    private fun mySchedules(r: RecurData = recur.value): List<ScheduleEntity> {
        val f = chagok.family.ui.value
        val me = if (f.inFamily) f.user?.uid ?: "" else ""
        val members = f.members.map { it.uid }.toSet()
        return r.schedules.filter { kr.co.chagok.collect.RecurMatch.forMe(it, me, members) }
    }

    /** 정기지출과 합치기: 이미 적힌 정기지출을 실제 금액 · 날짜 · 시각 · 카드로 고치거나, 아직이면 정기지출로 적음 */
    fun mergeInbox(item: InboxEntity, m: kr.co.chagok.collect.RecurMatch.Match, sms: EntryEntity, done: (Boolean) -> Unit = {}) = viewModelScope.launch {
        done(mergeNow(item, m, sms))
    }

    /** 합치고, 문자에 찍힌 이름을 정기지출 거래처로 기억 (0.46.0, 거래처가 비어 있을 때만) */
    private suspend fun mergeNow(item: InboxEntity, m: kr.co.chagok.collect.RecurMatch.Match, sms: EntryEntity): Boolean {
        val (entry, run) = kr.co.chagok.collect.RecurMatch.merged(m, sms)
        val id = runCatching { dao.mergeFromInbox(item.id, entry, run, System.currentTimeMillis()) }.getOrDefault(-1L)
        if (id <= 0) return false
        val fresh = recur.value.schedules.firstOrNull { it.id == m.schedule.id } ?: m.schedule
        kr.co.chagok.collect.RecurMatch.learn(fresh, item.party)?.let { runCatching { dao.saveSchedule(it) } }
        return true
    }

    // ---------- 회차 창 (0.46.0): 홈의 정기지출 줄을 누르면 ----------
    /** 이 회차와 맞을 만한 확인 대기 알림 */
    fun occurrenceCandidates(s: ScheduleEntity, date: String, items: List<InboxEntity> = pendingInbox.value) =
        kr.co.chagok.collect.RecurMatch.candidates(s, date, items.filter { it.kind != "cancel" }, { it.kind }, { it.amount }, { it.party }, { it.date })

    /** 고른 알림과 이 회차를 합침 (이름도 기억) */
    fun linkOccurrence(item: InboxEntity, s: ScheduleEntity, date: String, done: (Boolean) -> Unit) = viewModelScope.launch {
        val m = kr.co.chagok.collect.RecurMatch.occurrence(s, date, recur.value.runs, data.value.entries)
        done(m != null && mergeNow(item, m, suggest(item).entry))
    }

    /** 이대로 입력: 정기지출 금액 그대로 그날 내역으로 */
    fun enterOccurrence(s: ScheduleEntity, date: String, done: () -> Unit = {}) = viewModelScope.launch {
        val id = dao.saveEntry(Recur.entryOf(s, LocalDate.parse(date)))
        dao.saveRun(ScheduleRunEntity(s.id, date, id))
        done()
    }

    /** 이번 달 건너뛰기 */
    fun skipOccurrence(s: ScheduleEntity, date: String) = viewModelScope.launch { dao.saveRun(ScheduleRunEntity(s.id, date, -1)) }

    // ---------- 이미 적은 내역 ↔ 정기지출 회차 (0.48.0) ----------
    /** 이 회차에 묶을 만한, 아직 안 묶인 내역 */
    fun entryCandidates(s: ScheduleEntity, date: String, d: LedgerData = data.value, r: RecurData = recur.value) =
        kr.co.chagok.collect.RecurMatch.entryCandidates(s, date, kr.co.chagok.collect.RecurMatch.freeEntries(d.entries, r.runs, r.parts))

    /** 고른 내역을 이 회차로 (건너뛴 회차도). 내역 이름을 정기지출 거래처로 기억(비어 있을 때만) */
    fun linkEntry(s: ScheduleEntity, date: String, e: EntryEntity, done: () -> Unit = {}) = viewModelScope.launch {
        dao.saveRun(ScheduleRunEntity(s.id, date, e.id))
        val fresh = recur.value.schedules.firstOrNull { it.id == s.id } ?: s
        kr.co.chagok.collect.RecurMatch.learn(fresh, e.counterparty.ifBlank { e.note })?.let { runCatching { dao.saveSchedule(it) } }
        done()
    }

    /** 연결 풀기: 회차는 확인 대기로, 내역은 그대로 두고 다시 자동으로 묶지 않음 */
    fun unlinkRun(s: ScheduleEntity, date: String, entryId: Long, done: () -> Unit = {}) = viewModelScope.launch {
        if (entryId > 0) settings.noAutoEntry = settings.noAutoEntry + entryId
        dao.saveRun(ScheduleRunEntity(s.id, date, 0))
        done()
    }

    /** 건너뛰기 취소: 지난 날이면 확인 대기, 앞날이면 기록을 지움 */
    fun unskipRun(s: ScheduleEntity, date: String, done: () -> Unit = {}) = viewModelScope.launch {
        if (date > LocalDate.now().toString()) dao.deleteRun(ScheduleRunEntity(s.id, date, -1)) else dao.saveRun(ScheduleRunEntity(s.id, date, 0))
        done()
    }

    /** 방금 알아서 연결한 내역들 (되돌리기 줄) */
    val lastEntryLinks = MutableStateFlow<List<kr.co.chagok.collect.RecurMatch.Link>>(emptyList())

    /** 확인 전 회차와 이미 적은 내역 중 확실한 것만 알아서 연결 (시안 ①) */
    private suspend fun autoLinkEntries() = autoLock.withLock {
        val d = data.value; val r = recur.value
        if (!settings.recurAutoLink || !d.loaded || r.schedules.isEmpty() || d.entries.isEmpty()) return@withLock
        val members = chagok.family.ui.value.members.map { it.uid }.toSet()
        val links = kr.co.chagok.collect.RecurMatch.entryLinks(r.schedules, r.runs, r.parts, d.entries, LocalDate.now(), members, settings.noAutoEntry)
        if (links.isEmpty()) return@withLock
        links.forEach { dao.saveRun(ScheduleRunEntity(it.schedule.id, it.date, it.entry.id)) }
        lastEntryLinks.value = links
    }

    fun undoEntryLinks(links: List<kr.co.chagok.collect.RecurMatch.Link>) = viewModelScope.launch {
        settings.noAutoEntry = settings.noAutoEntry + links.map { it.entry.id }
        links.forEach { l -> l.prev?.let { dao.saveRun(it) } ?: dao.deleteRun(ScheduleRunEntity(l.schedule.id, l.date, l.entry.id)) }
        lastEntryLinks.value = emptyList()
    }

    /** 정기지출과 합친 알림인지 (그 알림 내역이 정기지출 회차 기록에 남아 있음) */
    fun mergedEntryIds(r: RecurData = recur.value): Set<Long> = r.runs.mapNotNull { it.entryId.takeIf { id -> id > 0 } }.toSet()

    /** 알아서 연결한 정기지출 이름들 (토스트용) */
    val autoLinked = kotlinx.coroutines.flow.MutableSharedFlow<List<String>>(extraBufferCapacity = 4)
    private val autoLock = kotlinx.coroutines.sync.Mutex()

    /**
     * 확실한 건 알아서 연결 (0.46.0, 시안 ①): 이름이 맞거나 금액이 똑같고 하루 안. 되돌린 알림 · 몇 분 안에 두 번 온 알림은 뺌.
     * 한 회차에는 한 건만
     */
    private suspend fun autoLink() = autoLock.withLock {
        val d = data.value; val r = recur.value
        if (!settings.recurAutoLink || !d.loaded || r.schedules.isEmpty()) return@withLock
        val items = pendingInbox.value
        if (items.isEmpty()) return@withLock
        val skip = settings.noAutoInbox
        val twice = kr.co.chagok.collect.Matching.sameInInbox(items)
        val used = HashSet<Pair<Long, String>>()
        val names = ArrayList<String>()
        for (item in items.sortedBy { it.postedAt }) {
            if (item.id in skip || item.id in twice || item.kind == "cancel" || item.amount <= 0) continue
            val m = recurMatch(item, data.value, recur.value) ?: continue
            if (!m.auto || !used.add(m.schedule.id to m.date)) continue
            if (mergeNow(item, m, suggest(item, data.value).entry)) names += m.schedule.name
        }
        if (names.isNotEmpty()) autoLinked.tryEmit(names)
    }

    /** 취소 알림을 원래 내역에 반영. 결과 문구를 돌려줌 */
    fun applyCancel(item: InboxEntity, original: EntryEntity, force: Boolean = false, done: (String, Boolean) -> Unit) = viewModelScope.launch {
        when (val r = kr.co.chagok.collect.Matching.applyCancel(original, item.amount, item.date, force)) {
            is kr.co.chagok.collect.Matching.Cancel.TooMuch -> done("취소 금액이 남은 금액(${kr.co.chagok.ui.common.num(r.remaining)}원)보다 커요", false)
            kr.co.chagok.collect.Matching.Cancel.Already -> done("같은 날 같은 금액 취소가 이미 반영됐어요", false)
            is kr.co.chagok.collect.Matching.Cancel.Remove -> {
                val ok = dao.applyCancelFromInbox(item.id, null, r.original, System.currentTimeMillis())
                done(if (ok) "전액 취소라 원래 내역을 지웠어요" else "이미 처리한 알림이에요", ok)
            }
            is kr.co.chagok.collect.Matching.Cancel.Reduce -> {
                val ok = dao.applyCancelFromInbox(item.id, r.updated, null, System.currentTimeMillis())
                done(if (ok) "원래 내역을 ${kr.co.chagok.ui.common.num(r.updated.amount)}원으로 줄였어요" else "이미 처리한 알림이에요", ok)
            }
        }
    }

    /** 저장한 알림 되돌리기: 그 알림으로 만든 내역을 지우고 다시 확인 대기로 (취소 반영은 되돌릴 수 없어 막음) */
    fun unsaveInbox(item: InboxEntity, done: (Boolean) -> Unit) = viewModelScope.launch {
        if (item.kind == "cancel") { done(false); return@launch }
        // 정기지출과 합친 것: 그 회차는 지난 날이면 확인 대기, 앞날이면 기록을 지움. 다시 자동으로 묶지 않음
        val runs = if (item.entryId > 0) dao.allScheduleRuns().filter { it.entryId == item.entryId } else emptyList()
        if (runs.isNotEmpty()) {
            val today = LocalDate.now().toString()
            runs.forEach { if (it.date > today) dao.deleteRun(it) else dao.saveRun(it.copy(entryId = 0)) }
            settings.noAutoInbox = settings.noAutoInbox + item.id
        }
        dao.entry(item.entryId)?.let { dao.deleteEntry(it) }
        dao.markInbox(item.id, InboxStatus.PENDING, 0, 0)
        done(true)
    }

    /** 이미 다른 화면(입력 화면)에서 저장한 경우 표시만 */
    fun markInboxSaved(item: InboxEntity, entryId: Long) = viewModelScope.launch { dao.markInbox(item.id, InboxStatus.SAVED, entryId, System.currentTimeMillis()) }
    fun ignoreInbox(item: InboxEntity) = viewModelScope.launch { dao.markInbox(item.id, InboxStatus.IGNORED, 0, System.currentTimeMillis()) }
    fun restoreInbox(item: InboxEntity) = viewModelScope.launch { dao.markInbox(item.id, InboxStatus.PENDING, 0, 0) }
    fun clearInboxHistory() = viewModelScope.launch { dao.clearHandledInbox() }

    /** 추천대로 모두 저장 (확실한 것만, 중복 의심은 남김). 결과: 저장 수 to 남긴 수 */
    fun saveAllSuggested(done: (Int, Int) -> Unit) = viewModelScope.launch {
        val d = data.value
        var saved = 0; var left = 0
        val added = ArrayList<EntryEntity>()
        val sameInbox = kr.co.chagok.collect.Matching.sameInInbox(pendingInbox.value)
        for (item in pendingInbox.value) {
            val sg = suggest(item, d)
            // 정기지출과 확실히 같으면(금액이 같거나 이름이 맞음) 새로 적지 않고 합침
            val rm = kr.co.chagok.collect.RecurMatch.find(item.kind, item.amount, item.party, item.date, mySchedules(), recur.value.runs, d.entries + added)
            if (rm != null && item.id !in sameInbox) {
                if (!rm.strong) { left++; continue }
                val (entry, _) = kr.co.chagok.collect.RecurMatch.merged(rm, sg.entry)
                if (!mergeNow(item, rm, sg.entry)) { left++; continue }
                added += entry; saved++; continue
            }
            if (!sg.quick) { left++; continue }
            if (item.id in sameInbox || kr.co.chagok.collect.Matching.duplicate(sg.entry, d.entries + added) != null) { left++; continue }
            val id = runCatching { dao.saveFromInbox(item.id, sg.entry, System.currentTimeMillis()) }.getOrDefault(-1L)
            if (id <= 0) { left++; continue } // 이미 처리됨 · 저장 실패 → 다시 눌러도 겹치지 않음
            added += sg.entry
            saved++
        }
        done(saved, left)
    }

    fun pasteToInbox(text: String, done: (String?) -> Unit) = viewModelScope.launch { done(Collector.paste(dao, text)) }

    // ---------- 여러 건 선택 (D-2) ----------
    val selection = MutableStateFlow<Set<Long>>(emptySet())
    /** 방금 지운 내역 (되돌리기용) */
    val lastDeleted = MutableStateFlow<List<EntryEntity>>(emptyList())

    fun toggleSelect(id: Long) { selection.value = selection.value.let { if (id in it) it - id else it + id } }
    /** 한 묶음(그날 전부 등): 모두 골라져 있으면 빼고, 아니면 모두 고르기 */
    fun toggleGroup(ids: Collection<Long>) { selection.value = selection.value.let { if (it.containsAll(ids)) it - ids.toSet() else it + ids } }
    fun selectAll(ids: Collection<Long>) { selection.value = ids.toSet() }
    fun clearSelection() { selection.value = emptySet() }

    fun deleteSelected() = viewModelScope.launch {
        val ids = selection.value
        val items = data.value.entries.filter { it.id in ids }
        dao.deleteEntries(items)
        lastDeleted.value = items
        selection.value = emptySet()
    }

    fun undoDelete() = viewModelScope.launch {
        val items = lastDeleted.value
        if (items.isNotEmpty()) dao.restoreEntries(items)
        lastDeleted.value = emptyList()
    }

    /** 방금 쓴 사람을 바꾼 내역 (바꾸기 전 모습, 되돌리기용) 과 바꾼 사람 이름 */
    val lastReassigned = MutableStateFlow<Pair<List<EntryEntity>, String>>(emptyList<EntryEntity>() to "")

    /** 고른 내역의 쓴 사람을 한 번에 바꿈 (가족을 만든 사람만, 0.50.0). 이미 그 사람 것은 그대로 */
    fun reassignSelected(uid: String, name: String, done: (Int) -> Unit) = viewModelScope.launch {
        val ids = selection.value
        val before = data.value.entries.filter { it.id in ids && it.createdBy != uid }
        for (e in before) dao.saveEntry(e.copy(createdBy = uid))
        selection.value = emptySet()
        if (before.isNotEmpty()) lastReassigned.value = before to name
        done(before.size)
    }

    fun undoReassign() = viewModelScope.launch {
        val items = lastReassigned.value.first
        for (e in items) dao.saveEntry(e)
        lastReassigned.value = emptyList<EntryEntity>() to ""
    }

    /** 고른 내역을 오늘 날짜로 다시 입력 */
    fun copySelectedToToday(done: (Int) -> Unit) = viewModelScope.launch {
        val ids = selection.value
        val now = System.currentTimeMillis()
        val items = data.value.entries.filter { it.id in ids }.map { it.copy(id = 0, date = LocalDate.now().toString(), createdAt = now, time = "") }
        dao.insertEntries(items)
        selection.value = emptySet()
        done(items.size)
    }

    // ---------- 내역 합치기 (0.57.0) ----------
    /** 고른 내역을 합칠 수 있으면 Plan, 아니면 안 되는 이유 */
    fun mergePlan(): Any = kr.co.chagok.collect.EntryMerge.plan(data.value.entries.filter { it.id in selection.value }, recur.value.runs, recur.value.parts)
    /** 방금 합친 것 (되돌리기용) */
    val lastMerged = MutableStateFlow<kr.co.chagok.collect.EntryMerge.Plan?>(null)

    /** 바탕 내역을 합친 값으로 고치고 나머지는 지움 */
    fun merge(p: kr.co.chagok.collect.EntryMerge.Plan) = viewModelScope.launch {
        dao.saveEntry(p.merged)
        dao.deleteEntries(p.rest)
        selection.value = emptySet()
        lastMerged.value = p
    }

    fun undoMerge() = viewModelScope.launch {
        val p = lastMerged.value ?: return@launch
        dao.saveEntry(p.base)
        dao.restoreEntries(p.rest)
        lastMerged.value = null
    }

    // ---------- 내역 ↔ 정기지출 (0.57.0) ----------
    /** 이 내역이 묶인 정기지출 회차 */
    fun recurLinkOf(entryId: Long, r: RecurData = recur.value) = kr.co.chagok.collect.RecurMatch.linkOf(entryId, r.schedules, r.runs)
    /** 이 내역을 묶을 만한 정기지출 회차 */
    fun slotsFor(e: EntryEntity, me: String = "", members: Set<String> = emptySet(), r: RecurData = recur.value) =
        kr.co.chagok.collect.RecurMatch.slotsFor(e, r.schedules, r.runs, r.parts, me, members)

    // ---------- 자산 관리 ----------
    /** 저장. 이름이 바뀌면 그 이름을 쓰던 내역도 같이 바꾼다. 실패하면 이유를 돌려준다 */
    fun saveAsset(old: AssetEntity?, edited: AssetEntity, done: (String?) -> Unit) = viewModelScope.launch {
        val name = edited.name.trim()
        if (name.isEmpty()) { done("이름을 입력해주세요"); return@launch }
        val all = dao.allAssets()
        if (all.any { it.name == name && it.id != edited.id }) { done("같은 이름의 자산이 이미 있어요"); return@launch }
        val group = if (old != null && old.kind == edited.kind) old.groupName else groupFor(edited.kind)
        val pos = if (old == null) (all.maxOfOrNull { it.position } ?: 0) + 1 else edited.position
        dao.renameAsset(edited.copy(name = name, bankName = edited.bankName.trim(), groupName = group, position = pos), old?.name ?: name)
        done(null)
    }

    private suspend fun groupFor(kind: String): String {
        val groups = dao.allAssetGroups().sortedBy { it.position }
        val found = when (kind) {
            AssetKind.CARD -> groups.firstOrNull { it.isCard }
            AssetKind.CASH -> groups.firstOrNull { it.name == "현금" }
            else -> groups.firstOrNull { it.name == "은행" } ?: groups.firstOrNull { !it.isCard && it.name != "현금" }
        }
        if (found != null) return found.name
        val name = when (kind) { AssetKind.CARD -> "카드"; AssetKind.CASH -> "현금"; else -> "은행" }
        dao.insertAssetGroups(listOf(AssetGroupEntity(name = name, isCard = kind == AssetKind.CARD, position = (groups.maxOfOrNull { it.position } ?: 0) + 1)))
        return name
    }

    suspend fun assetUsage(name: String): Int = dao.entriesUsingAsset(name)

    /** 삭제. moveTo 가 있으면 내역을 그 자산으로 옮긴 뒤 지운다 */
    fun deleteAsset(asset: AssetEntity, moveTo: String?) = viewModelScope.launch {
        dao.deleteAssetMoving(asset, moveTo)
        CardVault(getApplication()).remove(asset.id); kr.co.chagok.data.CvcStore(getApplication()).remove(asset.id)
    }

    // ---------- 분류 관리 ----------
    /** 추가·수정. parent 가 있으면 하위 분류. 이름이 바뀌면 내역·예산의 분류도 같이 바꾼다 */
    fun saveCategory(old: CategoryEntity?, income: Boolean, parent: String?, leaf: String, icon: String, archived: Boolean, done: (String?) -> Unit) = viewModelScope.launch {
        val l = leaf.trim().replace("›", "")
        if (l.isEmpty()) { done("이름을 입력해주세요"); return@launch }
        val full = if (parent != null) "$parent › $l" else l
        val all = dao.allCategories().filter { it.income == income }
        if (all.any { it.name == full && it.id != (old?.id ?: -1) }) { done("같은 이름의 분류가 이미 있어요"); return@launch }
        if (old == null) {
            val siblings = all.filter { if (parent == null) it.isRoot else !it.isRoot && it.parent == parent }
            dao.saveCategory(CategoryEntity(income = income, name = full, icon = icon, archived = archived, position = (siblings.maxOfOrNull { it.position } ?: 0) + 1))
        } else {
            val children = if (old.isRoot) all.filter { !it.isRoot && it.parent == old.name } else emptyList()
            dao.renameCategory(old.copy(name = full, icon = icon, archived = archived), old.name, children)
        }
        done(null)
    }

    suspend fun categoryUsage(c: CategoryEntity): Int = dao.entriesUsingCategory(c.name, c.income)

    /** 삭제(하위 분류 포함). moveTo 가 있으면 내역을 그 분류로 옮긴다 */
    fun deleteCategory(c: CategoryEntity, moveTo: String?) = viewModelScope.launch {
        dao.deleteCategoryMoving(c, moveTo)
    }

    /** 순서 바꾸기: 받은 순서대로 position 1, 2, 3… */
    fun reorderCategories(items: List<CategoryEntity>) = viewModelScope.launch {
        dao.saveCategories(items.mapIndexed { i, c -> c.copy(position = i + 1) })
    }

    /** 내역까지 함께 삭제 (되돌릴 수 없음). 이 자산이 출금·입금인 이체도 지운다 */
    fun deleteAssetWithEntries(asset: AssetEntity) = viewModelScope.launch {
        dao.deleteEntriesOfAsset(asset.name)
        dao.movePayAccount(asset.name, "")
        dao.deleteAsset(asset)
        CardVault(getApplication()).remove(asset.id); kr.co.chagok.data.CvcStore(getApplication()).remove(asset.id)
    }

    fun setAssetHidden(asset: AssetEntity, hidden: Boolean) = viewModelScope.launch { dao.saveAsset(asset.copy(hidden = hidden)) }

    /** 이 자산을 쓴 내역 (최근 순) */
    fun entriesOf(d: LedgerData, name: String): List<EntryEntity> = d.entries.filter { it.account == name || it.toAccount == name }

    fun reorderAssets(items: List<AssetEntity>) = viewModelScope.launch {
        dao.saveAssets(items.mapIndexed { i, a -> a.copy(position = i + 1) })
    }

    fun startFresh() = viewModelScope.launch {
        if (dao.allCategories().isEmpty()) dao.insertCategories(Defaults.categories())
        if (dao.allAssetGroups().isEmpty()) dao.insertAssetGroups(Defaults.assetGroups())
        if (dao.allAssets().isEmpty()) dao.insertAssets(Defaults.assets())
        settings.started = true
        started.value = true
    }

    val started = MutableStateFlow(settings.started)

    init {
        // 가족이 달 시작일을 바꾸면 기간 다시 계산
        chagok.family.onConfigChanged = { viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) { refreshPeriods() } }
        // 저장된 자료가 있으면(백업을 불러왔거나 이미 쓰던 중) 처음 화면을 건너뛴다
        viewModelScope.launch {
            data.collect { if (it.loaded && it.categories.isNotEmpty() && !started.value) { settings.started = true; started.value = true } }
        }
        // 0.30.0: 예전 카드번호 · CVC · 유효기간 정리 (뒤 4자리가 이미 있는 카드는 바로, 없는 카드는 뒷면에서 고를 때까지 둠)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { val all = dao.allAssets(); CardVault(getApplication()).cleanup(all); kr.co.chagok.data.CvcStore(getApplication()).cleanup(all) }
        }
        // 예전 버전에서 지출처를 못 읽은 알림을 다시 읽기
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { kr.co.chagok.collect.Collector.refillParties(dao) } }
        // 어느 내역에도 안 쓰는 영수증 사진 정리 (앱을 열 때 한 번)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { kr.co.chagok.data.Receipts.cleanup(getApplication(), kr.co.chagok.data.Receipts.referenced(dao.allEntries())) }
        }
        // 확인 대기 알림 · 정기지출 · 내역이 바뀌면 (잠깐 모아서) 확실한 정기지출 알림을 알아서 연결
        viewModelScope.launch {
            var job: kotlinx.coroutines.Job? = null
            combine(pendingInbox, data, recur) { i, d, r -> Triple(i.size, d.loaded, r.schedules.size to r.runs.size) }.collect { (n, loaded, _) ->
                if (n == 0 || !loaded) return@collect
                job?.cancel()
                job = launch { kotlinx.coroutines.delay(600); kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { runCatching { autoLink() } } }
            }
        }
        // 내역 · 정기지출이 바뀌면 (잠깐 모아서) 이미 적은 내역도 확인 전 회차와 알아서 연결 (0.48.0)
        viewModelScope.launch {
            var job: kotlinx.coroutines.Job? = null
            combine(data, recur) { d, r -> Triple(d.loaded, d.entries.size to d.entries.sumOf { it.amount }, Triple(r.schedules.size, r.runs.size, r.schedules.sumOf { it.amount })) }.collect { (loaded, _, _) ->
                if (!loaded) return@collect
                job?.cancel()
                job = launch { kotlinx.coroutines.delay(900); kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { runCatching { autoLinkEntries() } } }
            }
        }
        // 내역 · 예산이 바뀌면 홈 화면 위젯도 (잠깐 모아서) 새로 그림
        viewModelScope.launch {
            var job: kotlinx.coroutines.Job? = null
            data.collect { d ->
                if (!d.loaded) return@collect
                job?.cancel()
                job = launch { kotlinx.coroutines.delay(700); kr.co.chagok.widget.Widgets.refresh(getApplication()) }
            }
        }
    }

    fun importBackup(text: String, done: (Result<ImportResult>) -> Unit) = viewModelScope.launch {
        val r = runCatching { chagok.backup.import(text, settings) }
        if (r.isSuccess) { started.value = true; refreshPeriods(); CardVault(getApplication()).clearAll(); kr.co.chagok.data.CvcStore(getApplication()).clearAll(); processDue(afterImport = true) }
        done(r)
    }

    fun inspectBackup(text: String): Result<Map<String, Int>> = runCatching { chagok.backup.inspect(text) }

    fun currentCounts(done: (Map<String, Int>) -> Unit) = viewModelScope.launch { done(chagok.backup.currentCounts()) }

    fun exportBackup(done: (String) -> Unit) = viewModelScope.launch { done(chagok.backup.export(settings)) }
}
