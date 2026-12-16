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
 * - 같은 종류(지출 · 수입), 금액이 정기지출의 ±10% 안, 돌아오는 날이 문자 날짜 앞뒤 5일 안이면 같은 거래로 봄. 매일 반복은 뺌
 * - 0.46.0: 이체로 읽힌 출금 알림도 지출 정기지출과 비교(월세처럼 직접 이체하는 정기지출). 이름이 맞으면 금액이 달라도(절반~두 배) 같은 건.
 *   한 번 합치면 문자에 찍힌 이름을 정기지출 거래처로 기억(비어 있을 때만) → 다음 달부터 이름으로 바로 찾음
 * - auto: 이름이 맞거나, 금액이 똑같고 하루 안 → 알림이 오면 묻지 않고 합침(되돌리기 가능)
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
        /** 묻지 않고 바로 합쳐도 되는 것 */
        val auto: Boolean = false,
    )

    /** 문자 날짜 앞뒤 며칠까지 같은 회차로 볼지 */
    const val WINDOW = 5L

    private fun kindOf(k: String) = when (k) { "expense", "transfer" -> Kind.EXPENSE; "income" -> Kind.INCOME; else -> null }
    private fun norm(s: String) = s.replace(" ", "").lowercase()
    fun sameName(party: String, s: ScheduleEntity): Boolean {
        val p = norm(party); if (p.length < 2) return false
        return listOf(s.name, s.counterparty, s.note).map(::norm).any { it.length >= 2 && (it.contains(p) || p.contains(it)) }
    }
    /** ±10% (원 단위 반올림) */
    fun near(amount: Long, planned: Long) = planned > 0 && amount > 0 && abs(amount - planned) * 10 <= planned
    /** 금액이 맞는지: ±10%, 이름이 맞으면 절반~두 배(요금이 바뀌는 정기지출) */
    fun amountOk(amount: Long, planned: Long, named: Boolean) =
        near(amount, planned) || (named && planned > 0 && amount > 0 && amount * 2 >= planned && amount <= planned * 2)

    /**
     * 내 알림과 비교할 정기지출인지 (0.47.0): 가족 공통 · 내 것 · 가족을 나간 사람 것. 다른 구성원 것(보험료처럼 각자 내는 것)은 빼서
     * 같은 금액의 남의 정기지출에 묶이지 않게. me 가 비면(가족 가계부가 아니면) 모두
     */
    fun forMe(s: ScheduleEntity, me: String, members: Set<String>) = me.isEmpty() || s.owner.isEmpty() || s.owner == me || s.owner !in members

    /** 합친 뒤 기억할 이름: 정기지출 거래처가 비어 있고, 이름이 아직 안 맞을 때만 */
    fun learn(s: ScheduleEntity, party: String): ScheduleEntity? {
        val p = party.trim()
        return if (p.length >= 2 && s.counterparty.isBlank() && !sameName(p, s)) s.copy(counterparty = p) else null
    }

    fun find(kind: String, amount: Long, party: String, date: String, schedules: List<ScheduleEntity>, runs: List<ScheduleRunEntity>,
             entries: List<EntryEntity>, today: LocalDate = LocalDate.now()): Match? {
        val k = kindOf(kind) ?: return null
        val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val runOf = runs.associateBy { it.scheduleId to it.date }
        val byId = entries.associateBy { it.id }
        val found = ArrayList<Pair<Match, Long>>()
        for (s in schedules) {
            val named = sameName(party, s)
            if (!s.enabled || s.kind != k || s.freq == Freq.DAILY || !amountOk(amount, s.amount, named)) continue
            val start = runCatching { LocalDate.parse(s.startDate) }.getOrNull() ?: continue
            for (at in Recur.between(start, s.freq, s.anchor, d.minusDays(WINDOW), d.plusDays(WINDOW))) {
                val run = runOf[s.id to at.toString()]
                val dist = abs(at.toEpochDay() - d.toEpochDay())
                val strong = amount == s.amount || named
                val auto = named || (amount == s.amount && dist <= 1)
                val m = when {
                    run == null -> Match(s, at.toString(), if (at.isAfter(today)) State.EARLY else State.WAITING, null, strong, auto)
                    run.entryId == -1L -> null
                    run.entryId == 0L -> Match(s, at.toString(), State.WAITING, null, strong, auto)
                    else -> byId[run.entryId]?.takeIf { it.time.isEmpty() && it.kind == k }?.let { Match(s, at.toString(), State.POSTED, it, strong, auto) }
                } ?: continue
                found += m to dist
            }
        }
        return found.sortedWith(compareByDescending<Pair<Match, Long>> { sameName(party, it.first.schedule) }
            .thenByDescending { it.first.schedule.amount == amount }.thenBy { it.second }).firstOrNull()?.first
    }

    /** 회차 창의 '맞을 만한 알림' 한 줄 */
    data class Cand<T>(val item: T, val why: String)

    /**
     * 회차 창(0.46.0): 이 정기지출 회차와 맞을 만한 알림. 같은 종류(지출 정기지출엔 지출 · 이체), 앞뒤 7일,
     * 금액 ±30% 이거나 이름이 맞음. 이름 → 금액 똑같음 → 금액 차이 → 날짜 차이 순
     */
    fun <T> candidates(s: ScheduleEntity, date: String, items: List<T>, kind: (T) -> String, amount: (T) -> Long, party: (T) -> String, day: (T) -> String,
                       alt: (T) -> String = { "" }): List<Cand<T>> {
        val at = runCatching { LocalDate.parse(date) }.getOrNull() ?: return emptyList()
        return items.mapNotNull { it ->
            val d = runCatching { LocalDate.parse(day(it)) }.getOrNull() ?: return@mapNotNull null
            val a = amount(it)
            val named = sameName(party(it), s) || sameName(alt(it), s)
            val dist = d.toEpochDay() - at.toEpochDay()
            if (kindOf(kind(it)) != s.kind || a <= 0 || abs(dist) > 7) return@mapNotNull null
            if (!named && abs(a - s.amount) * 10 > s.amount * 3) return@mapNotNull null
            val why = listOfNotNull(
                if (named) "이름이 맞아요" else null,
                if (a == s.amount) "금액이 같아요" else "%,d원 차이".format(abs(a - s.amount)),
                when { dist == 0L -> "같은 날"; dist < 0 -> "${-dist}일 먼저"; else -> "${dist}일 늦게" },
            ).joinToString(" · ")
            Triple(Cand(it, why), named, a) to abs(dist)
        }.sortedWith(compareByDescending<Pair<Triple<Cand<T>, Boolean, Long>, Long>> { it.first.second }
            .thenByDescending { it.first.third == s.amount }.thenBy { abs(it.first.third - s.amount) }.thenBy { it.second })
            .map { it.first.first }
    }

    /** 회차 창에서 고른 알림과 합칠 때 쓰는 회차 (이미 문자로 확인한 날은 null). 0.48.0: 건너뛴 날도 직접 고르면 연결 */
    fun occurrence(s: ScheduleEntity, date: String, runs: List<ScheduleRunEntity>, entries: List<EntryEntity>, today: LocalDate = LocalDate.now()): Match? {
        val at = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val run = runs.firstOrNull { it.scheduleId == s.id && it.date == date }
        return when {
            run == null -> Match(s, date, if (at.isAfter(today)) State.EARLY else State.WAITING, null, strong = true, auto = false)
            run.entryId <= 0L -> Match(s, date, State.WAITING, null, strong = true, auto = false)
            else -> entries.firstOrNull { it.id == run.entryId }?.takeIf { it.time.isEmpty() }?.let { Match(s, date, State.POSTED, it, strong = true, auto = false) }
        }
    }

    // ---------- 이미 적은 내역 ↔ 정기지출 회차 (0.48.0, 시안 ①). 웹 recur.ts 의 freeEntries · entryLinks 와 같은 규칙 ----------

    /**
     * 정기지출 회차에 묶을 수 있는 내역: 지출 · 수입만, 다른 회차 · 할부 회차에 안 묶였고,
     * 정기지출 · 할부가 만든 내역(sch_ · ins_)이 아닌 것
     */
    fun freeEntries(entries: List<EntryEntity>, runs: List<ScheduleRunEntity>, parts: List<kr.co.chagok.data.InstallmentPartEntity>): List<EntryEntity> {
        val used = runs.mapNotNull { it.entryId.takeIf { id -> id > 0 } }.toSet() + parts.map { it.entryId }
        return entries.filter { (it.kind == Kind.EXPENSE || it.kind == Kind.INCOME) && it.amount > 0 && it.id !in used && !it.uid.startsWith("sch_") && !it.uid.startsWith("ins_") }
    }

    private fun kindName(k: Int) = if (k == Kind.INCOME) "income" else "expense"

    /** 회차 창 '이미 적은 내역': 알림 후보와 같은 규칙(앞뒤 7일, ±30% 이거나 이름) */
    fun entryCandidates(s: ScheduleEntity, date: String, free: List<EntryEntity>) =
        candidates(s, date, free, { kindName(it.kind) }, { it.amount }, { it.counterparty }, { it.date }, { it.note })

    data class Link(val schedule: ScheduleEntity, val date: String, val entry: EntryEntity, val prev: ScheduleRunEntity?)

    /**
     * 알아서 연결할 것: 확인 전(기록 없음 · 확인 대기) 회차와 아직 안 묶인 내역 중
     * 금액이 똑같고 하루 안이거나, 이름이 맞고 금액이 절반~두 배이며 5일 안인 것. 매일 반복 · 이체 일정은 뺌.
     * 회차는 40일 전 ~ 5일 뒤. 한 회차에 한 건, 한 내역은 한 회차에만. 이름 → 금액 똑같음 → 날짜 차이 순으로 먼저 묶음.
     * 다른 구성원 것인 일정은 그 사람이 쓴(또는 쓴 사람이 없는) 내역만. 되돌린 내역(skip)은 다시 안 묶음
     */
    fun entryLinks(schedules: List<ScheduleEntity>, runs: List<ScheduleRunEntity>, parts: List<kr.co.chagok.data.InstallmentPartEntity>,
                   entries: List<EntryEntity>, today: LocalDate, members: Set<String>, skip: Set<Long>): List<Link> {
        val runOf = runs.associateBy { it.scheduleId to it.date }
        val free = freeEntries(entries, runs, parts).filter { it.id !in skip }
        val from = today.minusDays(40); val to = today.plusDays(WINDOW)
        data class P(val link: Link, val named: Boolean, val exact: Boolean, val dist: Long)
        val pairs = ArrayList<P>()
        for (s in schedules) {
            if (!s.enabled || s.freq == Freq.DAILY || s.kind == Kind.TRANSFER || s.amount <= 0) continue
            val start = runCatching { LocalDate.parse(s.startDate) }.getOrNull() ?: continue
            for (at in Recur.between(start, s.freq, s.anchor, from, to)) {
                val run = runOf[s.id to at.toString()]
                if (run != null && run.entryId != 0L) continue
                for (e in free) {
                    if (e.kind != s.kind) continue
                    if (s.owner.isNotEmpty() && s.owner in members && e.createdBy.isNotEmpty() && e.createdBy != s.owner) continue
                    val d = runCatching { LocalDate.parse(e.date) }.getOrNull() ?: continue
                    val dist = abs(d.toEpochDay() - at.toEpochDay())
                    val named = sameName(e.counterparty, s) || sameName(e.note.ifBlank { e.counterparty }, s)
                    val exact = e.amount == s.amount
                    if (!((exact && dist <= 1) || (named && dist <= WINDOW && amountOk(e.amount, s.amount, true)))) continue
                    pairs += P(Link(s, at.toString(), e, run), named, exact, dist)
                }
            }
        }
        val usedRun = HashSet<Pair<Long, String>>(); val usedEntry = HashSet<Long>()
        val out = ArrayList<Link>()
        for (p in pairs.sortedWith(compareByDescending<P> { it.named }.thenByDescending { it.exact }.thenBy { it.dist })) {
            val k = p.link.schedule.id to p.link.date
            if (k in usedRun || p.link.entry.id in usedEntry) continue
            usedRun += k; usedEntry += p.link.entry.id; out += p.link
        }
        return out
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
