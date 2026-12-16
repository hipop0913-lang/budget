package kr.co.chagok.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * 홈 · 통계의 계산 (0.30.0, 명세 3.2 · 3.3). 화면과 떼어 시험한다. 금액은 모두 원 단위 정수.
 * 지출 = 내역의 expenseAmount (지출은 실제 낸 돈, 이체는 수수료만, 수입 · 이체 금액 · 카드 대금 이체는 빠짐).
 */
object Insights {

    // ---------- 홈: 이번 달 예산 ----------

    data class Budget(
        /** 월 예산. 전체 예산이 없으면 분류 예산 합계, 둘 다 없으면 null (0%로 보이지 않게) */
        val budget: Long?,
        val fromCategories: Boolean,
        val spent: Long,
        /** 사용률 % (소수 한 자리용 실수). 예산 없으면 null */
        val usedPct: Double?,
        /** 남은 예산 = 예산 − 지출. 넘으면 음수 그대로 */
        val left: Long?,
        /** 아직 내역이 안 된 이번 기간 예정 지출 (이미 입력된 회차는 빠짐) */
        val upcoming: Long,
        /** 예정 지출에 금액이 바뀌는 요금(확인하고 입력)이 있어 추정인지 */
        val upcomingApprox: Boolean,
        /** 실질 사용 가능액 = 남은 예산 − 예정 지출 */
        val usable: Long?,
        /** 오늘 포함 남은 날 (지금 기간일 때만) */
        val daysLeft: Int?,
        /** 하루 예산 = 실질 사용 가능액 ÷ 남은 날 (지금 기간 · 0 이상일 때만, 원 단위 버림) */
        val perDay: Long?,
    )

    fun budget(spent: Long, whole: Long, categorySum: Long, upcoming: Long, approx: Boolean, start: LocalDate, end: LocalDate, today: LocalDate): Budget {
        val b = when { whole > 0 -> whole; categorySum > 0 -> categorySum; else -> null }
        val left = b?.let { it - spent }
        val usable = left?.let { it - upcoming }
        val current = !today.isBefore(start) && !today.isAfter(end)
        val days = if (current) (ChronoUnit.DAYS.between(today, end) + 1).toInt() else null
        val perDay = if (usable != null && days != null && days > 0 && usable >= 0) usable / days else null
        return Budget(b, b != null && whole <= 0, spent, b?.let { spent * 100.0 / it }, left, upcoming, approx, usable, days, perDay)
    }

    // ---------- 통계: 지금 달 vs 직전 완료 달 평균 ----------

    data class Row(val name: String, val now: Long, val avg: Long) {
        val diff: Long get() = now - avg
        /** 증감률 %. 평균이 0이면 null (현재가 양수면 "신규 지출", 둘 다 0이면 변화 없음) */
        val pct: Double? get() = if (avg > 0) diff * 100.0 / avg else null
        val isNew: Boolean get() = avg == 0L && now > 0
    }

    data class Compare(
        val now: Long,
        val avg: Long,
        /** 평균에 쓴 완료 달 수 (분모). 0이면 비교할 지난 기록 없음 */
        val months: Int,
        /** 같은 날짜까지만 비교했으면 그 날짜 수 (기간 시작부터 오늘까지 며칠째), 아니면 null */
        val sameDays: Int?,
        val rows: List<Row>,
        /** 평균에 쓴 달들 (오래된 것부터) */
        val used: List<YearMonth>,
    ) {
        val diff: Long get() = now - avg
        val pct: Double? get() = if (avg > 0) diff * 100.0 / avg else null
    }

    /** 반올림 나눗셈 (정수) */
    private fun avg(sum: Long, n: Int): Long = if (n <= 0) 0 else Math.floorDiv(sum * 2 + n, 2L * n)

    /**
     * @param range 달 → (시작일, 끝일). 달 시작일 설정을 따름
     * @param rootOf 내역 → 묶을 이름 (대분류)
     * @param sameDay true 면 지금 달은 오늘까지, 지난 달들도 같은 날짜 수까지만 (월 중간 비교)
     * 기록이 시작되기 전 달(첫 내역보다 앞선 달)은 0원으로 치지 않고 분모에서 뺀다. 기록이 시작된 뒤 내역이 없는 달은 0원으로 센다.
     */
    fun compare(entries: List<EntryEntity>, month: YearMonth, range: (YearMonth) -> Pair<LocalDate, LocalDate>, rootOf: (EntryEntity) -> String,
                today: LocalDate, sameDay: Boolean, back: Int = 6): Compare {
        val first = entries.minOfOrNull { it.date }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val (curStart, curEnd) = range(month)
        val days = if (sameDay) (ChronoUnit.DAYS.between(curStart, minOf(today, curEnd)) + 1).toInt().coerceAtLeast(1) else null
        fun window(m: YearMonth): Pair<String, String> {
            val (s, e) = range(m)
            val end = if (days != null) minOf(e, s.plusDays(days - 1L)) else e
            return s.toString() to end.toString()
        }
        fun sums(m: YearMonth): Map<String, Long> {
            val (s, e) = window(m)
            return entries.filter { it.date >= s && it.date <= e && it.expenseAmount > 0 }.groupBy(rootOf).mapValues { (_, l) -> l.sumOf { it.expenseAmount } }
        }
        val used = (1..back).map { month.minusMonths(it.toLong()) }
            .filter { m -> first != null && !range(m).second.isBefore(first) && range(m).first.isBefore(curStart) }
            .sorted()
        val nowRows = sums(month)
        val past = used.map { sums(it) }
        val names = (nowRows.keys + past.flatMap { it.keys }).toSet()
        val rows = names.map { n -> Row(n, nowRows[n] ?: 0, avg(past.sumOf { it[n] ?: 0 }, used.size)) }
            .sortedWith(compareByDescending<Row> { it.now }.thenByDescending { it.avg }.thenBy { it.name })
        val total = nowRows.values.sum()
        val avgTotal = avg(past.sumOf { it.values.sum() }, used.size)
        return Compare(total, avgTotal, used.size, days, rows, used)
    }

    /** 늘어난 순 (증가액이 큰 분류부터, 0 이하 제외) — 원인을 단정하지 않고 "많이 늘어난 분류"로만 보여 줌 */
    fun increases(c: Compare, n: Int = 3): List<Row> = c.rows.filter { it.diff > 0 }.sortedByDescending { it.diff }.take(n)

    /** "+14.2%" · "-3.0%" · "0.0%" (평균 0이면 "신규 지출" 또는 "변화 없음") */
    fun pctLabel(pct: Double?, isNew: Boolean): String = when {
        pct == null -> if (isNew) "신규 지출" else "변화 없음"
        pct > 0 -> "+%.1f%%".format(pct)
        pct < 0 -> "-%.1f%%".format(-pct)
        else -> "0.0%"
    }

    /** 사람별 지출 (통계 '누가 썼나요', 0.50.0, 웹 byMember 와 같음). 구성원이 아닌 사람 · 빈 칸은 "" 한 묶음. 많은 순, 0원은 빼고 */
    fun byMember(entries: List<EntryEntity>, members: List<String>): List<Pair<String, Long>> {
        val known = members.toSet()
        val m = LinkedHashMap<String, Long>()
        for (e in entries) {
            val v = e.expenseAmount
            if (v <= 0) continue
            val k = if (e.createdBy in known) e.createdBy else ""
            m[k] = (m[k] ?: 0L) + v
        }
        return m.entries.map { it.key to it.value }.sortedWith(compareByDescending<Pair<String, Long>> { it.second }
            .thenBy { if (it.first.isEmpty()) Int.MAX_VALUE else members.indexOf(it.first) })
    }
}
