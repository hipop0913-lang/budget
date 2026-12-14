package kr.co.chagok.collect

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleRunEntity
import java.time.LocalDate
import kotlin.math.abs

/**
 * 정기지출 ↔ 카드·은행 문자 합치기 (0.40.0, 시안 ①). 웹 recur.ts 의 recurMatch 와 같은 규칙.
 * - 같은 종류(지출 · 수입), 금액이 정기지출의 ±10% 안, 돌아오는 날이 문자 날짜 앞뒤 3일 안이면 같은 거래로 봄. 매일 반복은 뺌
 * - 이미 그날 자동으로 적힌 내역이 있으면 그 내역을 실제 금액 · 날짜 · 시각 · 카드로 고치고(posted),
 *   아직 안 적혔으면(확인 대기 · 예정) 정기지출 내역으로 적고 그날 기록을 남겨 다시 적히지 않게 함
 * - 이미 문자로 확인한 내역(시각이 채워진 내역)은 다시 묶지 않음
 * - strong: 금액이 똑같거나 가게 이름이 정기지출 이름 · 거래처와 맞음. 이것만 일괄 저장에서 바로 합침
 */
object RecurMatch {
    enum class State { POSTED, WAITING, EARLY }

    data class Match(
        val schedule: ScheduleEntity,
        /** 정기지출이 돌아오는 날 */
        val date: String,
        val state: State,
        /** POSTED 일 때 그날 적힌 내역 */
        val entry: EntryEntity?,
        val strong: Boolean,
    )

    private fun kindOf(k: String) = when (k) { "expense" -> Kind.EXPENSE; "income" -> Kind.INCOME; else -> null }
    private fun norm(s: String) = s.replace(" ", "").lowercase()
    fun sameName(party: String, s: ScheduleEntity): Boolean {
        val p = norm(party); if (p.length < 2) return false
        return listOf(s.name, s.counterparty, s.note).map(::norm).any { it.length >= 2 && (it.contains(p) || p.contains(it)) }
    }
    /** ±10% (원 단위 반올림) */
    fun near(amount: Long, planned: Long) = planned > 0 && amount > 0 && abs(amount - planned) * 10 <= planned

    fun find(kind: String, amount: Long, party: String, date: String, schedules: List<ScheduleEntity>, runs: List<ScheduleRunEntity>,
             entries: List<EntryEntity>, today: LocalDate = LocalDate.now()): Match? {
        val k = kindOf(kind) ?: return null
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val runOf = runs.associateBy { it.scheduleId to it.date }
        val byId = entries.associateBy { it.id }
        val found = ArrayList<Pair<Match, Long>>()
        for (s in schedules) {
            if (!s.enabled || s.kind != k || s.freq == Freq.DAILY || !near(amount, s.amount)) continue
            val start = runCatching { LocalDate.parse(s.startDate) }.getOrNull() ?: continue
            for (at in Recur.between(start, s.freq, s.anchor, d.minusDays(3), d.plusDays(3))) {
                val run = runOf[s.id to at.toString()]
                val strong = amount == s.amount || sameName(party, s)
                val m = when {
                    run == null -> Match(s, at.toString(), if (at.isAfter(today)) State.EARLY else State.WAITING, null, strong)
                    run.entryId == -1L -> null
                    run.entryId == 0L -> Match(s, at.toString(), State.WAITING, null, strong)
                    else -> byId[run.entryId]?.takeIf { it.time.isEmpty() && it.kind == k }?.let { Match(s, at.toString(), State.POSTED, it, strong) }
                } ?: continue
                found += m to abs(at.toEpochDay() - d.toEpochDay())
            }
        }
        return found.sortedWith(compareByDescending<Pair<Match, Long>> { it.first.schedule.amount == amount }
            .thenByDescending { sameName(party, it.first.schedule) }.thenBy { it.second }).firstOrNull()?.first
    }

    /**
     * 합친 결과: 저장할 내역과 남길 기록(POSTED 는 기록 그대로라 null).
     * sms: 문자로 만든 내역(금액 · 날짜 · 시각 · 카드). 분류 · 메모 · 이름은 정기지출 것을 씀
     */
    fun merged(m: Match, sms: EntryEntity): Pair<EntryEntity, ScheduleRunEntity?> {
        val account = sms.account.takeIf { it.isNotBlank() && it != "미지정" }
        return if (m.state == State.POSTED && m.entry != null) {
            val e = m.entry
            e.copy(amount = sms.amount, date = sms.date, time = sms.time, account = account ?: e.account,
                counterparty = e.counterparty.ifBlank { sms.counterparty }) to null
        } else {
            val base = Recur.entryOf(m.schedule, LocalDate.parse(m.date), sms.amount)
            base.copy(date = sms.date, time = sms.time, account = account ?: base.account, counterparty = base.counterparty.ifBlank { sms.counterparty }) to
                ScheduleRunEntity(m.schedule.id, m.date, 0)
        }
    }

    /** 카드에 쓰는 한 줄 */
    fun describe(m: Match, amount: Long): String {
        val md = m.date.substring(5).split("-").let { "${it[0].toInt()}월 ${it[1].toInt()}일" }
        val diff = amount != m.schedule.amount
        fun won(v: Long) = "%,d원".format(v)
        return when (m.state) {
            State.POSTED -> if (diff) "${won(m.entry?.amount ?: m.schedule.amount)} → 실제 금액 ${won(amount)}으로 고쳐요" else "$md 자동으로 적힌 ${won(m.entry?.amount ?: amount)}"
            State.WAITING -> "$md 정기지출로 적어요" + if (diff) " · 실제 금액 ${won(amount)}" else ""
            State.EARLY -> "$md 예정 · 미리 적고 그날은 다시 안 적어요"
        }
    }
}
