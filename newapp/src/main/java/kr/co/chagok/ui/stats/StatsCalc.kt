package kr.co.chagok.ui.stats

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind

/** 통계 계산 (화면과 떼어 시험할 수 있게) */
object StatsCalc {
    /** 포인트 · 할인으로 아낀 돈 */
    fun points(entries: List<kr.co.chagok.data.EntryEntity>): Long = entries.sumOf { it.points }

    const val FEE = "이체 수수료"
    const val NONE = "미분류"
    const val OTHER = "기타"

    /** 지출이 들어가는 대분류 이름 (이체는 수수료만) */
    fun rootOf(e: EntryEntity): String = if (e.kind == Kind.TRANSFER) FEE else e.rootCategory.ifBlank { NONE }

    /** 대분류별 지출, 큰 순 */
    fun byRoot(list: List<EntryEntity>): List<Pair<String, Long>> =
        list.filter { it.expenseAmount > 0 }.groupBy { rootOf(it) }.mapValues { (_, l) -> l.sumOf { it.expenseAmount } }
            .toList().sortedByDescending { it.second }

    /** 비율 막대용: 위에서 n개 + 나머지는 "기타"로 묶음 (분류 색은 늘 같은 순서로 n개만) */
    fun topWithOther(rows: List<Pair<String, Long>>, n: Int = 5): List<Pair<String, Long>> {
        if (rows.size <= n + 1) return rows
        val rest = rows.drop(n).sumOf { it.second }
        return rows.take(n) + (OTHER to rest)
    }

    /** 반올림한 % (합이 100 이 되게 가장 큰 칸에서 맞춤) */
    fun percents(values: List<Long>): List<Int> {
        val total = values.sum()
        if (total <= 0) return values.map { 0 }
        val p = values.map { Math.round(it * 100.0 / total).toInt() }.toMutableList()
        val diff = 100 - p.sum()
        if (diff != 0 && p.isNotEmpty()) { val i = values.indexOf(values.max()); p[i] += diff }
        return p
    }

    /** 지난달 대비 변화 % (지난달 0이면 null = "새로") */
    fun change(now: Long, before: Long): Int? = if (before <= 0) null else Math.round((now - before) * 100.0 / before).toInt()

    /** 하위 분류별 (대분류 이름 → "점심식대" 같은 끝 이름, 하위 없으면 "그 밖") */
    fun bySub(list: List<EntryEntity>, root: String): List<Pair<String, Long>> =
        list.filter { it.expenseAmount > 0 && rootOf(it) == root }
            .groupBy { if (it.kind == Kind.TRANSFER) FEE else it.subCategory.ifBlank { "그 밖" } }
            .mapValues { (_, l) -> l.sumOf { it.expenseAmount } }.toList().sortedByDescending { it.second }
}
