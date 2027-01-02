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
    /** 할부 회차가 이미 내역으로 적혀 있음 (미리 적은 앞날 회차 포함). 그 내역이 '다가올 내역'으로 세지므로 예정 지출에서는 뺌 */
    val written: Boolean = false,
    /** 지난달 이전에 확인하지 않은 회차 (0.58.2: 따로 묶고 날짜를 '12/31'로) */
    val overdue: Boolean = false,
)

enum class PlanStatus { AUTO_DONE, DONE, CONFIRM, SKIPPED, TODAY, SOON, LATER }

/** 통계의 정기지출 한 줄. 완료면 실제 입력된 금액 */
data class FixedItem(val date: LocalDate, val name: String, val category: String, val amount: Long, val approx: Boolean, val state: FixedState, val schedule: ScheduleEntity)

/** 완료 · 확인 필요(날은 지났는데 아직 입력 안 함) · 예정 */
enum class FixedState { DONE, CONFIRM, PLANNED }

data class Fixed(val items: List<FixedItem>) {
    val total: Long get() = items.sumOf { it.amount }
    val done: Long get() = items.filter { it.state == FixedState.DONE }.sumOf { it.amount }
    val planned: Long get() = total - done
}

/** total · paid 는 지출만 (수입 · 이체 · 건너뜀 뺌, 0.58.2). transfer 는 저축 · 이체 합계, approx 는 남은 것에 '약' 금액이 있음 */
data class Plan(val items: List<PlanItem>, val total: Long, val paid: Long, val installmentLeft: Long, val transfer: Long = 0, val approx: Boolean = false) {
    val remaining: Long get() = total - paid
}

object PlanCalc {
    /** [from, to] 기간의 일정 · 할부 회차. 수입은 합계에서 뺌 */
    fun plan(r: RecurData, from: LocalDate, to: LocalDate, today: LocalDate = LocalDate.now(), entries: List<kr.co.chagok.data.EntryEntity> = emptyList()): Plan {
        // 입력을 마친 회차는 실제 입력한 금액 (0.58.2)
        val real = entries.associate { it.id to it.amount }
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
                val done = run != null && run.entryId > 0
                val amount = if (done) real[run!!.entryId] ?: s.amount else s.amount
                items += PlanItem(d, s.name, sub, amount, s.kind, !done && s.mode == ScheduleMode.CONFIRM, st, left, schedule = s)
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
                // 예전 앱이 미리 적어 둔 앞으로 회차는 '예정'으로 (0.49.4)
                val (st, left) = if (made != null && !d.isAfter(today)) PlanStatus.AUTO_DONE to 0L else future(d)
                items += PlanItem(d, i.name + " 할부", "${i.months}개월 중 ${n}회차", Recur.partAmount(i.total, i.months, n), Kind.EXPENSE, false, st, left, installment = i, part = n, written = made != null)
            }
        }
        items.sortWith(compareBy<PlanItem> { it.date }.thenBy { it.title })
        val counted = countedOf(items)
        // 지난달 이전에 확인하지 않은 일정은 맨 위에 (이번 달 합계에는 안 넣음)
        val byId = r.schedules.associateBy { it.id }
        val overdue = r.runs.filter { it.entryId == 0L && it.date < from.toString() }.mapNotNull { run ->
            val s = byId[run.scheduleId] ?: return@mapNotNull null
            // 꺼진 일정이거나, 날짜를 바꿔서 지금은 그날 나가는 일정이 아니면 남은 '확인 대기'는 보이지 않음 (0.49.10)
            val day = LocalDate.parse(run.date)
            if (!s.enabled || kr.co.chagok.data.Recur.between(LocalDate.parse(s.startDate), s.freq, s.anchor, day, day).isEmpty()) return@mapNotNull null
            PlanItem(LocalDate.parse(run.date), s.name, "${LocalDate.parse(run.date).monthValue}월 ${LocalDate.parse(run.date).dayOfMonth}일 · 아직 확인 안 함", s.amount, s.kind, s.mode == ScheduleMode.CONFIRM, PlanStatus.CONFIRM, schedule = s, overdue = true)
        }.sortedBy { it.date }
        items.addAll(0, overdue)
        val total = counted.sumOf { it.amount }
        val paid = counted.filter { it.status == PlanStatus.AUTO_DONE || it.status == PlanStatus.DONE }.sumOf { it.amount }
        val left = r.installments.filter { !it.closed }.sumOf { i -> remaining(i, r, today) }
        return Plan(items, total, paid, left, transfer(items), approx(items))
    }

    /**
     * 정기지출: 정기 일정에 등록한 "지출"만 (할부 · 이체 · 수입 · 건너뛴 날은 뺌).
     * 완료는 실제 입력된 내역 금액, 아직이면 일정 금액. 멈춘 일정도 이미 입력된 날은 셈.
     */
    fun fixed(r: RecurData, entries: List<kr.co.chagok.data.EntryEntity>, from: LocalDate, to: LocalDate, today: LocalDate = LocalDate.now()): Fixed {
        val runs = r.runs.associateBy { it.scheduleId to it.date }
        val amountOf = entries.associate { it.id to it.expenseAmount }
        val items = ArrayList<FixedItem>()
        for (s in r.schedules.filter { it.kind == Kind.EXPENSE }) {
            for (d in Recur.between(LocalDate.parse(s.startDate), s.freq, s.anchor, from, to)) {
                val run = runs[s.id to d.toString()]
                val item = when {
                    run != null && run.entryId > 0 -> FixedItem(d, s.name, s.category, amountOf[run.entryId] ?: s.amount, false, FixedState.DONE, s)
                    run != null && run.entryId < 0 -> null
                    !s.enabled -> null
                    else -> FixedItem(d, s.name, s.category, s.amount, s.mode == ScheduleMode.CONFIRM,
                        if (run != null || d.isBefore(today)) FixedState.CONFIRM else FixedState.PLANNED, s)
                }
                if (item != null) items += item
            }
        }
        items.sortWith(compareBy<FixedItem> { it.date }.thenBy { it.name })
        return Fixed(items)
    }

    /**
     * 할부 회차가 지난 것으로 볼지: 입력됐고 그 날이 지났음. 예전 차곡 앱은 앞으로 회차 내역까지 미리 적어 둬서
     * 회차 수만 세면 진행 중인 할부가 '끝'으로 보였음 (0.49.4)
     */
    fun paid(i: InstallmentEntity, r: RecurData, n: Int, today: LocalDate = LocalDate.now()): Boolean =
        !Recur.partDate(LocalDate.parse(i.startDate), n).isAfter(today) && r.parts.any { it.installmentId == i.id && it.number == n }

    /** 할부 남은 금액 (아직 안 지난 회차) */
    fun remaining(i: InstallmentEntity, r: RecurData, today: LocalDate = LocalDate.now()): Long {
        if (i.closed) return 0
        return (1..i.months).filter { !paid(i, r, it, today) }.sumOf { Recur.partAmount(i.total, i.months, it) }
    }

    fun doneCount(i: InstallmentEntity, r: RecurData, today: LocalDate = LocalDate.now()): Int = (1..i.months).count { paid(i, r, it, today) }

    /** 끝난 할부: 멈췄거나 모든 회차가 지남 */
    fun finished(i: InstallmentEntity, r: RecurData, today: LocalDate = LocalDate.now()): Boolean = i.closed || doneCount(i, r, today) >= i.months

    /** 마지막 회차 날짜 */
    fun lastDate(i: InstallmentEntity): LocalDate = Recur.partDate(LocalDate.parse(i.startDate), i.months)

    /** 아직 안 지난 다음 회차 (없으면 null) */
    fun nextPart(i: InstallmentEntity, r: RecurData, today: LocalDate = LocalDate.now()): Int? = (1..i.months).firstOrNull { !paid(i, r, it, today) }

    /** 정기 · 할부 탭의 합계 (수입 · 건너뜀은 뺌. 지난달 미확인 줄은 호출 쪽에서 뺌) */
    fun sum(items: List<PlanItem>): Pair<Long, Long> {
        val counted = countedOf(items)
        return counted.sumOf { it.amount } to counted.filter { paid(it) }.sumOf { it.amount }
    }

    /** 합계에 넣는 것: 지출만 (수입 · 저축 · 이체 · 건너뜀 뺌) */
    private fun countedOf(items: List<PlanItem>) = items.filter { it.kind == Kind.EXPENSE && it.status != PlanStatus.SKIPPED }
    private fun paid(p: PlanItem) = p.status == PlanStatus.AUTO_DONE || p.status == PlanStatus.DONE

    /** 저축 · 이체 일정 합계 */
    fun transfer(items: List<PlanItem>): Long = items.filter { it.kind == Kind.TRANSFER && it.status != PlanStatus.SKIPPED && !it.overdue }.sumOf { it.amount }

    /** 아직 안 낸 지출에 '약' 금액이 있음 */
    fun approx(items: List<PlanItem>): Boolean = countedOf(items).any { !paid(it) && it.approx && !it.overdue }

    /** 줄의 딱지와 아래 글 (0.58.2, 예산 화면처럼 '완료' · 'D-N' · '확인 필요' + 결제수단) */
    fun line(p: PlanItem): Pair<String, String> {
        val label = when (p.status) {
            PlanStatus.AUTO_DONE, PlanStatus.DONE -> "완료"
            PlanStatus.SKIPPED -> "건너뜀"
            PlanStatus.CONFIRM -> "확인 필요"
            PlanStatus.TODAY -> "오늘"
            else -> "D-${p.daysLeft}"
        }
        fun pay(a: String?) = a?.takeIf { it.isNotBlank() && it != "미지정" } ?: ""
        val s = p.schedule; val i = p.installment
        val detail = when {
            s != null && s.kind == Kind.TRANSFER -> listOf(pay(s.account), pay(s.toAccount)).filter { it.isNotEmpty() }.joinToString(" → ")
            s != null -> pay(s.account)
            i != null -> listOf("${p.part}/${i.months}회차", pay(i.account)).filter { it.isNotEmpty() }.joinToString(" · ")
            else -> ""
        }
        return label to if (detail.isEmpty()) label else "$label · $detail"
    }
}

/** 할부로 안 묶인 회차 내역 한 묶음 (예: '유산균 4개월치(2/2)'), 0.49.10 */
data class LooseInstallment(
    val name: String, val months: Int, val account: String, val category: String, val counterparty: String,
    val start: LocalDate, val total: Long, val last: LocalDate, val found: List<Pair<Int, kr.co.chagok.data.EntryEntity>>,
)

/**
 * 예전 앱 등에서 회차 표시('(2/2)')만 있고 할부 기록은 없는 내역을 찾음 (웹 looseInstallments 와 같은 규칙).
 * 마지막 회차가 오늘 이후인 것만, 같은 이름의 할부가 이미 있으면 뺌.
 */
object LooseInstallments {
    private val PART_NOTE = Regex("^(.*?)\\s*\\((\\d{1,3})/(\\d{1,3})\\)\\s*$")

    fun partOfNote(note: String): Triple<String, Int, Int>? {
        val m = PART_NOTE.matchEntire(note.trim()) ?: return null
        val name = m.groupValues[1].trim(); val k = m.groupValues[2].toInt(); val n = m.groupValues[3].toInt()
        return if (name.isNotEmpty() && n in 2..120 && k in 1..n) Triple(name, k, n) else null
    }

    fun find(entries: List<kr.co.chagok.data.EntryEntity>, r: RecurData, today: LocalDate = LocalDate.now()): List<LooseInstallment> {
        val linked = r.parts.map { it.entryId }.filter { it > 0 }.toSet()
        val names = r.installments.map { it.name }.toSet()
        val groups = LinkedHashMap<Triple<String, Int, String>, MutableList<Pair<Int, kr.co.chagok.data.EntryEntity>>>()
        for (e in entries) {
            if (e.kind != Kind.EXPENSE || e.id in linked) continue
            val p = partOfNote(e.note) ?: continue
            if (p.first in names) continue
            groups.getOrPut(Triple(p.first, p.third, e.account)) { mutableListOf() } += p.second to e
        }
        return groups.mapNotNull { (key, list) ->
            val found = list.distinctBy { it.first }.sortedBy { it.first }
            val (k0, e0) = found.first()
            val d0 = LocalDate.parse(e0.date)
            val start = Recur.dayIn(java.time.YearMonth.from(d0).minusMonths((k0 - 1).toLong()), d0.dayOfMonth)
            val last = Recur.partDate(start, key.second)
            if (last.isBefore(today)) return@mapNotNull null
            val each = (found.firstOrNull { it.first > 1 } ?: found.first()).second.amount
            val total = (1..key.second).sumOf { n -> found.firstOrNull { it.first == n }?.second?.amount ?: each }
            LooseInstallment(key.first, key.second, e0.account, e0.category, e0.counterparty, start, total, last, found)
        }.sortedBy { it.last }
    }
}
