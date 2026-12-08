package kr.co.chagok.ui.search

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Periods
import java.time.LocalDate
import java.time.YearMonth

/** 기간 칩 */
enum class SearchPeriod(val label: String) { ALL("전체 기간"), YEAR("올해"), MONTHS3("최근 3개월"), MONTH("이번 달") }

/** 찾기 조건. 검색 화면에서 내역을 고치고 돌아와도 그대로 남게 ViewModel에 둔다 */
data class SearchQuery(
    val text: String = "",
    val period: SearchPeriod = SearchPeriod.ALL,
    val category: String = "",
    val categoryIncome: Boolean = false,
    val account: String = "",
    val minAmount: Long = 0,
    val maxAmount: Long = 0,
    /** -1 상관없음, Kind.EXPENSE 지출만, Kind.INCOME 수입만 */
    val kind: Int = -1,
) {
    val hasFilter: Boolean get() = period != SearchPeriod.ALL || category.isNotEmpty() || account.isNotEmpty() || minAmount > 0 || maxAmount > 0 || kind >= 0
    val active: Boolean get() = text.isNotBlank() || hasFilter
}

/** 찾은 한 건: 어느 칸에서 찾았는지 함께 */
data class SearchHit(val entry: EntryEntity, val field: String, val value: String)

data class SearchResult(
    val hits: List<SearchHit>,
    val expense: Long,
    val income: Long,
    /** 기간 안 달 수 (첫 결과 달 ~ 마지막 결과 달) */
    val months: Int,
    val topMonth: YearMonth?,
    val topMonthAmount: Long,
) {
    val net: Long get() = income - expense
    /** 지출이 있으면 지출 기준, 없으면 수입 기준 월 평균 */
    val monthlyAverage: Long get() = if (months <= 0) 0 else (if (expense > 0) expense else income) / months
}

object SearchCalc {
    private fun digits(s: String) = s.filter { it.isDigit() }

    /** 찾을 말 하나가 이 내역에 맞는지. 맞으면 (칸 이름, 칸 값) */
    fun match(e: EntryEntity, token: String, display: (String) -> String): Pair<String, String>? {
        val t = token.trim()
        if (t.isEmpty()) return "" to ""
        // 금액 범위 10000~50000 (반점 · 원 써도 됨)
        val range = Regex("^([0-9,]*)원?\\s*[~-]\\s*([0-9,]*)원?$").find(t)
        if (range != null && (range.groupValues[1].isNotEmpty() || range.groupValues[2].isNotEmpty())) {
            val lo = digits(range.groupValues[1]).toLongOrNull() ?: 0
            val hi = digits(range.groupValues[2]).toLongOrNull() ?: Long.MAX_VALUE
            return if (e.amount in lo..hi) "금액" to "" else null
        }
        // #태그
        if (t.startsWith("#") && t.length > 1) {
            val tag = t.drop(1)
            if (e.tags.contains(tag, true)) return "태그" to e.tags
            if (e.memo.contains(t, true) || e.memo.contains(tag, true)) return "메모" to e.memo
            return null
        }
        val fields = listOf(
            "내용" to e.note,
            (if (e.kind == Kind.INCOME) "수입처" else "지출처") to e.counterparty,
            "메모" to e.memo,
            "비고" to e.remark,
            "태그" to e.tags,
            "분류" to e.category,
            "자산" to display(e.account),
            "자산" to display(e.toAccount),
            "자산" to e.account,
        )
        fields.firstOrNull { it.second.isNotEmpty() && it.second.contains(t, ignoreCase = true) }?.let { return it }
        // 숫자만 쓰면 금액 (반점 · 원 빼고)
        val n = t.removeSuffix("원").replace(",", "")
        if (n.isNotEmpty() && n.all { it.isDigit() } && e.amount.toString().contains(n)) return "금액" to ""
        return null
    }

    fun inPeriod(date: String, q: SearchQuery, p: Periods, today: LocalDate): Boolean = when (q.period) {
        SearchPeriod.ALL -> true
        SearchPeriod.YEAR -> date.startsWith("${today.year}-")
        SearchPeriod.MONTHS3 -> date >= p.start(p.period(today).minusMonths(2)).toString()
        SearchPeriod.MONTH -> p.period(today).let { m -> date >= p.start(m).toString() && date <= p.end(m).toString() }
    }

    fun search(entries: List<EntryEntity>, q: SearchQuery, p: Periods, display: (String) -> String = { it }, today: LocalDate = LocalDate.now()): SearchResult {
        val tokens = q.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val hits = ArrayList<SearchHit>()
        for (e in entries) {
            if (!inPeriod(e.date, q, p, today)) continue
            if (q.kind >= 0 && e.kind != q.kind) continue
            if (q.category.isNotEmpty() && (e.kind == Kind.INCOME) != q.categoryIncome) continue
            if (q.category.isNotEmpty() && e.category != q.category && !e.category.startsWith(q.category + " › ")) continue
            if (q.account.isNotEmpty() && e.account != q.account && e.toAccount != q.account) continue
            if (q.minAmount > 0 && e.amount < q.minAmount) continue
            if (q.maxAmount > 0 && e.amount > q.maxAmount) continue
            var field = ""; var value = ""; var ok = true
            for (t in tokens) {
                val m = match(e, t, display)
                if (m == null) { ok = false; break }
                if (field.isEmpty()) { field = m.first; value = m.second }
            }
            if (ok) hits += SearchHit(e, field, value)
        }
        hits.sortWith(compareByDescending<SearchHit> { it.entry.date }.thenByDescending { it.entry.time }.thenByDescending { it.entry.id })
        val expense = hits.sumOf { it.entry.expenseAmount }
        val income = hits.sumOf { it.entry.incomeAmount }
        val byMonth = hits.groupBy { p.period(LocalDate.parse(it.entry.date)) }
        val useExpense = expense > 0
        val top = byMonth.maxByOrNull { (_, l) -> l.sumOf { if (useExpense) it.entry.expenseAmount else it.entry.incomeAmount } }
        val months = if (byMonth.isEmpty()) 0 else {
            val first = byMonth.keys.min(); val last = byMonth.keys.max()
            ((last.year - first.year) * 12 + last.monthValue - first.monthValue + 1)
        }
        return SearchResult(hits, expense, income, months, top?.key, top?.value?.sumOf { if (useExpense) it.entry.expenseAmount else it.entry.incomeAmount } ?: 0)
    }

    /** 최근 찾은 말에 넣기 (같은 말은 맨 앞으로) */
    fun remember(recent: List<String>, text: String): List<String> {
        val t = text.trim()
        if (t.isEmpty()) return recent
        return (listOf(t) + recent.filter { it != t }).take(8)
    }
}
