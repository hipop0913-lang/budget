package kr.co.chagok.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 기존 차곡 가계부의 반복 내역 · 정기지출 일정 · 할부 · 즐겨찾기를 새 앱으로 옮김 (한 번만).
 * 기존 앱 내역 번호는 새 앱에서 바뀌었으므로 할부 회차는 날짜 · 금액 · 내용으로 찾아 연결.
 * 연결 못 한 지난 회차도 "이미 입력됨"으로 표시해 두 번 들어가지 않게 함.
 */
class LegacyRecur(private val dao: LedgerDao) {
    data class Result(val schedules: Int, val installments: Int, val favorites: Int)

    suspend fun adopt(tables: JSONObject, today: LocalDate = LocalDate.now()): Result {
        fun rows(name: String): List<JSONObject> { val a = tables.optJSONArray(name) ?: JSONArray(); return (0 until a.length()).map { a.getJSONObject(it) } }
        val legacyAssets = rows("assets").associate { it.optLong("id") to it.optString("name") }
        val legacyEntries = rows("entries").associateBy { it.optLong("id") }
        var sc = 0; var ins = 0; var fav = 0

        // 반복 내역
        for (r in rows("recurring")) {
            val t = runCatching { JSONObject(r.getString("template")) }.getOrNull() ?: continue
            val next = runCatching { LocalDate.parse(r.getString("next_date")) }.getOrNull() ?: continue
            val freq = when (r.optString("frequency")) { "매일" -> Freq.DAILY; "매주" -> Freq.WEEKLY; else -> Freq.MONTHLY }
            val anchor = when (freq) { Freq.WEEKLY -> next.dayOfWeek.value; Freq.MONTHLY -> t.optInt("anchor_day", next.dayOfMonth); else -> 1 }
            val kind = kindOf(t)
            dao.saveSchedule(ScheduleEntity(
                name = t.optString("note").ifBlank { t.optString("party").ifBlank { t.optString("category").substringAfterLast(" › ").ifBlank { "반복 내역" } } },
                kind = kind, amount = t.optLong("amount"), category = if (kind == Kind.TRANSFER) "" else t.optString("category"),
                account = t.optString("account", "미지정"), toAccount = t.optString("to"), note = t.optString("note"), counterparty = t.optString("party"),
                fee = t.optLong("fee"), freq = freq, anchor = anchor, startDate = next.toString(), nextDate = next.toString(),
                mode = ScheduleMode.AUTO, enabled = r.optInt("enabled", 1) == 1,
            )); sc++
        }
        // 정기지출 일정 (예정 금액 · 결제일 · 결제수단) → 확인하고 입력
        val linksByPlan = rows("auto_debit_links").groupBy { it.optLong("plan_id") }
        for (p in rows("auto_debit_plans")) {
            if (p.optInt("archived", 0) == 1) continue
            val day = p.optInt("day", 1).coerceIn(1, 31)
            val last = linksByPlan[p.optLong("id")]?.mapNotNull { legacyEntries[it.optLong("entry_id")] }?.maxByOrNull { it.optString("date") }
            val next = Recur.firstOnOrAfter(today, Freq.MONTHLY, day)
            dao.saveSchedule(ScheduleEntity(
                name = p.optString("name"), kind = Kind.EXPENSE, amount = p.optLong("amount"), category = last?.optString("category") ?: "",
                account = legacyAssets[p.optLong("asset_id")] ?: last?.optString("account") ?: "미지정", note = p.optString("name"),
                freq = Freq.MONTHLY, anchor = day, startDate = next.toString(), nextDate = next.toString(), mode = ScheduleMode.CONFIRM,
            )); sc++
        }
        // 할부
        val current = dao.allEntries()
        val partsByInst = rows("installment_entries").groupBy { it.optLong("installment_id") }
        for (i in rows("installments")) {
            val start = runCatching { LocalDate.parse(i.getString("start_date")) }.getOrNull() ?: continue
            val months = i.optInt("months", 2).coerceIn(2, 120)
            val linked = partsByInst[i.optLong("id")].orEmpty().mapNotNull { pe -> legacyEntries[pe.optLong("entry_id")]?.let { pe.optInt("number") to it } }.sortedBy { it.first }
            val first = linked.firstOrNull()?.second
            val note = (first?.optString("note") ?: "").replace(Regex("\\s*\\(\\d+/\\d+\\)\\s*$"), "")
            val id = dao.saveInstallment(InstallmentEntity(
                name = note.ifBlank { first?.optString("category")?.substringAfterLast(" › ") ?: "할부" }, total = i.optLong("total_amount"), months = months,
                startDate = start.toString(), category = first?.optString("category") ?: "", account = first?.optString("account") ?: "미지정",
                note = note, counterparty = first?.optString("counterparty") ?: "",
            ))
            val used = HashSet<Long>()
            for (n in 1..months) {
                val date = Recur.partDate(start, n)
                val legacy = linked.firstOrNull { it.first == n }?.second
                val match = legacy?.let { le ->
                    current.firstOrNull { it.id !in used && it.date == le.optString("date") && it.amount == le.optLong("amount") && it.note == le.optString("note") }
                }
                if (match != null) { used += match.id; dao.addPart(InstallmentPartEntity(id, n, match.id, match.date)) }
                else if (!date.isAfter(today) || legacy != null) dao.addPart(InstallmentPartEntity(id, n, 0, date.toString())) // 이미 입력된 회차: 다시 넣지 않음
            }
            ins++
        }
        // 즐겨찾기
        for ((pos, f) in rows("favorites").sortedBy { it.optInt("position") }.withIndex()) {
            val t = runCatching { JSONObject(f.getString("template")) }.getOrNull() ?: continue
            val kind = kindOf(t)
            dao.saveFavorite(FavoriteEntity(
                name = f.optString("name").ifBlank { t.optString("note") }, kind = kind, amount = t.optLong("amount"), category = if (kind == Kind.TRANSFER) "" else t.optString("category"),
                account = t.optString("account"), toAccount = t.optString("to"), note = t.optString("note"), counterparty = t.optString("party"), fee = t.optLong("fee"), position = pos,
            )); fav++
        }
        return Result(sc, ins, fav)
    }

    private fun kindOf(t: JSONObject) = when { t.optBoolean("transfer", t.optInt("transfer", 0) == 1) -> Kind.TRANSFER; t.optBoolean("income", t.optInt("income", 0) == 1) -> Kind.INCOME; else -> Kind.EXPENSE }

    companion object {
        val TABLES = setOf("recurring", "auto_debit_plans", "auto_debit_links", "installments", "installment_entries", "favorites")
    }
}
