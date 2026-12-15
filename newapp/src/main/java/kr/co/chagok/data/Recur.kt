package kr.co.chagok.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** 반복 날짜 계산 (화면·DB 없이 시험 가능) */
object Recur {
    /** 매월 n일: 그 달에 없으면 말일 */
    fun dayIn(ym: YearMonth, day: Int): LocalDate = ym.atDay(minOf(day.coerceIn(1, 31), ym.lengthOfMonth()))

    private fun yearly(year: Int, mmdd: Int): LocalDate = dayIn(YearMonth.of(year, (mmdd / 100).coerceIn(1, 12)), mmdd % 100)

    /** from 당일 또는 그 뒤로 처음 돌아오는 날 */
    fun firstOnOrAfter(from: LocalDate, freq: String, anchor: Int): LocalDate = when (freq) {
        Freq.DAILY -> from
        Freq.WEEKLY -> { val target = DayOfWeek.of(anchor.coerceIn(1, 7)); var d = from; while (d.dayOfWeek != target) d = d.plusDays(1); d }
        Freq.YEARLY -> yearly(from.year, anchor).let { if (it.isBefore(from)) yearly(from.year + 1, anchor) else it }
        else -> dayIn(YearMonth.from(from), anchor).let { if (it.isBefore(from)) dayIn(YearMonth.from(from).plusMonths(1), anchor) else it }
    }

    /** date 다음 번 */
    fun next(date: LocalDate, freq: String, anchor: Int): LocalDate = when (freq) {
        Freq.DAILY -> date.plusDays(1)
        Freq.WEEKLY -> date.plusWeeks(1)
        Freq.YEARLY -> yearly(date.year + 1, anchor)
        else -> dayIn(YearMonth.from(date).plusMonths(1), anchor)
    }

    /** start 부터 돌아오는 날 중 [from, to] 안에 드는 날들 */
    fun between(start: LocalDate, freq: String, anchor: Int, from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var d = firstOnOrAfter(maxOf(start, from), freq, anchor)
        var guard = 0
        while (!d.isAfter(to) && guard++ < 800) { if (!d.isBefore(from) && !d.isBefore(start)) out += d; d = next(d, freq, anchor) }
        return out
    }

    fun label(freq: String, anchor: Int): String = when (freq) {
        Freq.DAILY -> "매일"
        Freq.WEEKLY -> "매주 " + listOf("월", "화", "수", "목", "금", "토", "일")[(anchor - 1).coerceIn(0, 6)] + "요일"
        Freq.YEARLY -> "매년 ${anchor / 100}월 ${anchor % 100}일"
        else -> if (anchor >= 31) "매월 말일" else "매월 ${anchor}일"
    }

    // ---------- 할부 ----------
    /** n회차 금액: 원 단위 나머지는 1회차에 */
    fun partAmount(total: Long, months: Int, n: Int): Long {
        val base = total / months
        return if (n == 1) total - base * (months - 1) else base
    }

    /** n회차 날짜: 첫 회와 같은 날(없는 달은 말일) */
    fun partDate(start: LocalDate, n: Int): LocalDate = dayIn(YearMonth.from(start).plusMonths((n - 1).toLong()), start.dayOfMonth)

    /** 일정 하나 → 그날 들어갈 내역 */
    fun entryOf(s: ScheduleEntity, date: LocalDate, amount: Long = s.amount) = EntryEntity(
        kind = s.kind, amount = amount, category = if (s.kind == Kind.TRANSFER) "" else s.category, note = s.note.ifBlank { s.name },
        date = date.toString(), account = s.account.ifBlank { "미지정" }, toAccount = if (s.kind == Kind.TRANSFER) s.toAccount else "",
        counterparty = if (s.kind == Kind.TRANSFER) "" else s.counterparty, fee = if (s.kind == Kind.TRANSFER) s.fee else 0,
        createdAt = System.currentTimeMillis(), uid = scheduleEntryUid(s.uid, date),
        // 구성원 것이면 그 사람이 쓴 내역으로 (가족 목록의 쓴 사람 동그라미)
        createdBy = s.owner,
    )

    /** 정기지출이 그날 만든 내역의 전역 id. 가족 폰 여러 대가 각자 입력해도 같은 id 라 한 건으로 합쳐짐 */
    fun scheduleEntryUid(scheduleUid: String, date: LocalDate) =
        if (scheduleUid.isBlank()) "" else "sch_${scheduleUid}_${date.toString().replace("-", "")}"

    /** 할부 n회차 내역의 전역 id */
    fun partEntryUid(installmentUid: String, n: Int) = if (installmentUid.isBlank()) "" else "ins_${installmentUid}_$n"

    fun partEntry(i: InstallmentEntity, n: Int) = EntryEntity(
        kind = Kind.EXPENSE, amount = partAmount(i.total, i.months, n), category = i.category,
        note = "${i.note.ifBlank { i.name }} ($n/${i.months})", date = partDate(LocalDate.parse(i.startDate), n).toString(),
        account = i.account.ifBlank { "미지정" }, counterparty = i.counterparty, createdAt = System.currentTimeMillis(),
        uid = partEntryUid(i.uid, n),
    )
}

/** 그날이 온 일정 · 할부 회차를 입력 (앱을 열 때마다). 만든 내역 수 */
class RecurRunner(private val dao: LedgerDao) {
    suspend fun run(today: LocalDate = LocalDate.now()): Int {
        var made = 0
        val runs = dao.allScheduleRuns().map { it.scheduleId to it.date }.toSet()
        for (s in dao.allSchedules()) {
            if (!s.enabled) continue
            var d = LocalDate.parse(s.nextDate)
            var guard = 0
            while (!d.isAfter(today) && guard++ < 500) {
                if ((s.id to d.toString()) !in runs) {
                    if (s.mode == ScheduleMode.AUTO) {
                        val e = Recur.entryOf(s, d)
                        // 가족 가계부에서 이미 받은 같은 내역이 있으면 새로 넣지 않고 연결만
                        val had = e.uid.takeIf { it.isNotEmpty() }?.let { dao.entryIdByUid(it) }
                        val id = had ?: dao.saveEntry(e).also { made++ }
                        dao.addRun(ScheduleRunEntity(s.id, d.toString(), id))
                    } else dao.addRun(ScheduleRunEntity(s.id, d.toString(), 0))
                }
                d = Recur.next(d, s.freq, s.anchor)
            }
            if (d.toString() != s.nextDate) dao.saveSchedule(s.copy(nextDate = d.toString()))
        }
        val parts = dao.allInstallmentParts().map { it.installmentId to it.number }.toSet()
        for (i in dao.allInstallments()) {
            if (i.closed) continue
            val start = LocalDate.parse(i.startDate)
            for (n in 1..i.months) {
                val date = Recur.partDate(start, n)
                if (date.isAfter(today)) break
                if ((i.id to n) in parts) continue
                val e = Recur.partEntry(i, n)
                val had = e.uid.takeIf { it.isNotEmpty() }?.let { dao.entryIdByUid(it) }
                val id = had ?: dao.saveEntry(e).also { made++ }
                dao.addPart(InstallmentPartEntity(i.id, n, id, date.toString()))
            }
        }
        return made
    }
}
