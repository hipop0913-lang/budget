package kr.co.chagok.ui.recur

import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.ui.RecurData
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 이번 기간 일정 한 줄 */
data class PlanItem(
    val date: LocalDate,
    val title: String,
    val sub: String,
    val amount: Long,
    val kind: Int,
    /** 금액이 바뀌는 요금 (확인하고 입력) */
    val approx: Boolean,
    val status: PlanStatus,
    val daysLeft: Long = 0,
    val schedule: ScheduleEntity? = null,
    val installment: InstallmentEntity? = null,
    val part: Int = 0,
)

enum class PlanStatus { AUTO_DONE, DONE, CONFIRM, SKIPPED, TODAY, SOON, LATER }

data class Plan(val items: List<PlanItem>, val total: Long, val paid: Long, val installmentLeft: Long) {
    val remaining: Long get() = total - paid
}

object PlanCalc {
    /** [from, to] 기간의 일정 · 할부 회차. 수입은 합계에서 뺌 */
    fun plan(r: RecurData, from: LocalDate, to: LocalDate, today: LocalDate = LocalDate.now()): Plan {
        val runs = r.runs.associateBy { it.scheduleId to it.date }
        val parts = r.parts.associateBy { it.installmentId to it.number }
        val items = ArrayList<PlanItem>()
        fun future(d: LocalDate): Pair<PlanStatus, Long> {
            val left = ChronoUnit.DAYS.between(today, d)
            return when { left == 0L -> PlanStatus.TODAY to 0; left in 1..7 -> PlanStatus.SOON to left; else -> PlanStatus.LATER to left }
        }
        for (s in r.schedules.filter { it.enabled }) {
            for (d in Recur.between(java.time.LocalDate.parse(s.startDate), s.freq, s.anchor, from, to)) {
                val run = runs[s.id to d.toString()]
                val (st, left) = when {
                    run == null -> if (d.isAfter(today)) future(d) else (if (s.mode == ScheduleMode.CONFIRM) PlanStatus.CONFIRM else PlanStatus.TODAY) to 0L
                    run.entryId > 0 -> (if (s.mode == ScheduleMode.AUTO) PlanStatus.AUTO_DONE else PlanStatus.DONE) to 0L
                    run.entryId < 0 -> PlanStatus.SKIPPED to 0L
                    else -> PlanStatus.CONFIRM to 0L
                }
                val sub = Recur.label(s.freq, s.anchor) + " · " + if (s.mode == ScheduleMode.CONFIRM) "확인하고 입력" else when (s.kind) { Kind.TRANSFER -> "${s.account} → ${s.toAccount}"; else -> "자동 입력" }
                items += PlanItem(d, s.name, sub, s.amount, s.kind, s.mode == ScheduleMode.CONFIRM, st, left, schedule = s)
            }
        }
        for (i in r.installments) {
            val start = LocalDate.parse(i.startDate)
            for (n in 1..i.months) {
                val d = Recur.partDate(start, n)
                if (d.isBefore(from)) continue
                if (d.isAfter(to)) break
                val made = parts[i.id to n]
                if (i.closed && made == null) continue
                val (st, left) = if (made != null) PlanStatus.AUTO_DONE to 0L else future(d)
                items += PlanItem(d, i.name + " 할부", "${i.months}개월 중 ${n}회차", Recur.partAmount(i.total, i.months, n), Kind.EXPENSE, false, st, left, installment = i, part = n)
            }
        }
        items.sortWith(compareBy<PlanItem> { it.date }.thenBy { it.title })
        val counted = items.filter { it.kind != Kind.INCOME && it.status != PlanStatus.SKIPPED }
        // 지난달 이전에 확인하지 않은 일정은 맨 위에 (이번 달 합계에는 안 넣음)
        val byId = r.schedules.associateBy { it.id }
        val overdue = r.runs.filter { it.entryId == 0L && it.date < from.toString() }.mapNotNull { run ->
            val s = byId[run.scheduleId] ?: return@mapNotNull null
            PlanItem(LocalDate.parse(run.date), s.name, "${LocalDate.parse(run.date).monthValue}월 ${LocalDate.parse(run.date).dayOfMonth}일 · 아직 확인 안 함", s.amount, s.kind, s.mode == ScheduleMode.CONFIRM, PlanStatus.CONFIRM, schedule = s)
        }.sortedBy { it.date }
        items.addAll(0, overdue)
        val total = counted.sumOf { it.amount }
        val paid = counted.filter { it.status == PlanStatus.AUTO_DONE || it.status == PlanStatus.DONE }.sumOf { it.amount }
        val left = r.installments.filter { !it.closed }.sumOf { i -> remaining(i, r) }
        return Plan(items, total, paid, left)
    }

    /** 할부 남은 금액 (아직 입력 안 된 회차) */
    fun remaining(i: InstallmentEntity, r: RecurData): Long {
        if (i.closed) return 0
        val made = r.parts.filter { it.installmentId == i.id }.map { it.number }.toSet()
        return (1..i.months).filter { it !in made }.sumOf { Recur.partAmount(i.total, i.months, it) }
    }

    fun doneCount(i: InstallmentEntity, r: RecurData): Int = r.parts.count { it.installmentId == i.id }
}
