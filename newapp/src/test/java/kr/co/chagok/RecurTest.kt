package kr.co.chagok

import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.LegacyRecur
import kr.co.chagok.data.Recur
import kr.co.chagok.data.RecurRunner
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import kr.co.chagok.ui.RecurData
import kr.co.chagok.ui.recur.PlanCalc
import kr.co.chagok.ui.recur.PlanStatus
import kr.co.chagok.ui.recur.FixedState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecurTest {
    private fun d(s: String): LocalDate = LocalDate.parse(s)
    private lateinit var app: ChagokApp

    @Before fun clean() {
        app = RuntimeEnvironment.getApplication() as ChagokApp
        val w = app.db.openHelper.writableDatabase
        listOf("entries", "schedules", "schedule_runs", "installments", "installment_parts", "favorites").forEach { w.execSQL("DELETE FROM $it") }
    }

    @Test fun dates() {
        assertEquals(d("2027-02-28"), Recur.next(d("2027-01-31"), Freq.MONTHLY, 31)) // 31일 → 2월 말일
        assertEquals(d("2027-03-31"), Recur.next(d("2027-02-28"), Freq.MONTHLY, 31)) // 다시 31일
        assertEquals(d("2026-12-25"), Recur.firstOnOrAfter(d("2026-12-03"), Freq.MONTHLY, 25))
        assertEquals(d("2027-01-01"), Recur.firstOnOrAfter(d("2026-12-03"), Freq.MONTHLY, 1))
        assertEquals(d("2026-12-07"), Recur.firstOnOrAfter(d("2026-12-03"), Freq.WEEKLY, 1)) // 다음 월요일
        assertEquals(d("2027-03-05"), Recur.firstOnOrAfter(d("2026-12-03"), Freq.YEARLY, 305))
        assertEquals(listOf("2026-12-07", "2026-12-14", "2026-12-21", "2026-12-28"), Recur.between(d("2026-11-01"), Freq.WEEKLY, 1, d("2026-12-01"), d("2026-12-31")).map { it.toString() })
        assertEquals("매월 말일", Recur.label(Freq.MONTHLY, 31))
        // 할부: 회차 합 = 총액, 나머지는 1회차
        assertEquals(2_390_000L, (1..12).sumOf { Recur.partAmount(2_390_000, 12, it) })
        assertEquals(199_174L, Recur.partAmount(2_390_000, 12, 1)); assertEquals(199_166L, Recur.partAmount(2_390_000, 12, 2))
        assertEquals(d("2027-02-28"), Recur.partDate(d("2026-12-31"), 3))
    }

    @Test fun runnerCatchesUpOnceAndConfirmWaits() = runBlocking {
        val dao = app.db.dao()
        val auto = dao.saveSchedule(ScheduleEntity(name = "넷플릭스", amount = 17_000, category = "문화", freq = Freq.MONTHLY, anchor = 17, startDate = "2026-10-17", nextDate = "2026-10-17"))
        val conf = dao.saveSchedule(ScheduleEntity(name = "관리비", amount = 180_000, category = "고정", freq = Freq.MONTHLY, anchor = 31, startDate = "2026-11-30", nextDate = "2026-11-30", mode = ScheduleMode.CONFIRM))
        dao.saveInstallment(InstallmentEntity(name = "노트북", total = 2_390_000, months = 12, startDate = "2026-10-10", category = "문화", account = "카드"))
        val runner = RecurRunner(dao)
        val today = d("2026-12-20")
        val made = runner.run(today)
        assertEquals(3 + 3, made) // 넷플릭스 10·11·12월, 할부 1~3회
        val entries = dao.allEntries()
        assertEquals(3, entries.count { it.note == "넷플릭스" }) // 10/17, 11/17, 12/17
        assertEquals(3, entries.count { it.note.startsWith("노트북 (") }) // 10/10, 11/10, 12/10
        assertTrue(entries.any { it.note == "노트북 (1/12)" && it.amount == 199_174L })
        assertEquals(0, entries.count { it.note == "관리비" }) // 확인하고 입력: 기다림
        assertEquals(0L, dao.allScheduleRuns().single { it.scheduleId == conf }.entryId)
        assertEquals("2027-01-17", dao.allSchedules().single { it.id == auto }.nextDate)
        // 다시 돌려도 두 번 들어가지 않음
        assertEquals(0, runner.run(today))
        assertEquals(entries.size, dao.allEntries().size)
        // 이번 달 계획: 관리비 확인 필요, 넷플릭스 자동 입력됨, 할부 자동 입력됨
        val r = RecurData(dao.allSchedules(), dao.allScheduleRuns(), dao.allInstallments(), dao.allInstallmentParts(), emptyList())
        val plan = PlanCalc.plan(r, d("2026-12-01"), d("2026-12-31"), today)
        assertEquals(PlanStatus.AUTO_DONE, plan.items.single { it.title == "넷플릭스" }.status)
        assertEquals(PlanStatus.AUTO_DONE, plan.items.single { it.title == "노트북 할부" }.status)
        assertEquals(17_000L + 199_166L, plan.paid)
        assertEquals(17_000L + 199_166L + 180_000L, plan.total)
        assertEquals(2_390_000L - 199_174L - 199_166L * 2, plan.installmentLeft)
        // 통계 정기지출: 할부는 빼고 정기 일정 지출만
        val fixed = PlanCalc.fixed(r, dao.allEntries(), d("2026-12-01"), d("2026-12-31"), today)
        assertEquals(listOf("넷플릭스", "관리비"), fixed.items.map { it.name })
        assertEquals(listOf(FixedState.DONE, FixedState.PLANNED), fixed.items.map { it.state })
        assertEquals(17_000L, fixed.done); assertEquals(197_000L, fixed.total)
        // 지난달: 관리비는 날이 지났는데 아직 확인 안 함
        val nov = PlanCalc.fixed(r, dao.allEntries(), d("2026-11-01"), d("2026-11-30"), today)
        assertEquals(FixedState.CONFIRM, nov.items.single { it.name == "관리비" }.state)
    }

    @Test fun fixedCountsOnlyScheduledExpenses() {
        val s = { id: Long, name: String, kind: Int, enabled: Boolean -> ScheduleEntity(id = id, name = name, kind = kind, amount = 50_000, category = "금융 › 보험료", freq = Freq.MONTHLY, anchor = 5, startDate = "2026-10-05", nextDate = "2027-01-05", enabled = enabled) }
        val r = RecurData(
            schedules = listOf(s(1, "실손보험", Kind.EXPENSE, true), s(2, "적금", Kind.TRANSFER, true), s(3, "월급", Kind.INCOME, true), s(4, "멈춘 구독", Kind.EXPENSE, false), s(5, "건너뛴 회비", Kind.EXPENSE, true)),
            runs = listOf(kr.co.chagok.data.ScheduleRunEntity(1, "2026-12-05", 10), kr.co.chagok.data.ScheduleRunEntity(4, "2026-12-05", 11), kr.co.chagok.data.ScheduleRunEntity(5, "2026-12-05", -1)),
            installments = listOf(InstallmentEntity(id = 1, name = "노트북", total = 1_200_000, months = 12, startDate = "2026-12-10")),
        )
        // 실제로 입력된 금액(보험료가 올랐음)을 셈
        val entries = listOf(EntryEntity(id = 10, kind = Kind.EXPENSE, amount = 52_000, category = "금융 › 보험료", date = "2026-12-05"), EntryEntity(id = 11, kind = Kind.EXPENSE, amount = 9_900, category = "문화/여가", date = "2026-12-05"))
        val f = PlanCalc.fixed(r, entries, d("2026-12-01"), d("2026-12-31"), d("2026-12-20"))
        assertEquals(listOf("멈춘 구독", "실손보험"), f.items.map { it.name }) // 이체 · 수입 · 건너뜀 · 할부 빠짐, 멈춘 일정도 입력된 날은 셈
        assertEquals(52_000L + 9_900L, f.total)
        // 멈춘 일정은 다음 달 예정에 안 들어감 (건너뛴 건 12월 한 번만)
        assertEquals(listOf("건너뛴 회비", "실손보험"), PlanCalc.fixed(r, entries, d("2027-01-01"), d("2027-01-31"), d("2026-12-20")).items.map { it.name })
    }

    @Test fun staleRunsAreNotUnconfirmed() {
        // 정수기 구독료를 11일 → 10일로 바꿨는데 11일 확인 대기가 남은 경우 · 꺼진 일정 (0.49.10)
        val water = ScheduleEntity(id = 1, name = "정수기 구독료", kind = Kind.EXPENSE, amount = 48_900, category = "고정", freq = Freq.MONTHLY, anchor = 10, startDate = "2026-10-10", nextDate = "2027-01-10", mode = kr.co.chagok.data.ScheduleMode.CONFIRM)
        val off = ScheduleEntity(id = 2, name = "멈춘 구독", kind = Kind.EXPENSE, amount = 9_900, category = "문화", freq = Freq.MONTHLY, anchor = 5, startDate = "2026-10-05", nextDate = "2027-01-05", mode = kr.co.chagok.data.ScheduleMode.CONFIRM, enabled = false)
        val runs = listOf(kr.co.chagok.data.ScheduleRunEntity(1, "2026-12-10", 7), kr.co.chagok.data.ScheduleRunEntity(1, "2026-12-11", 0),
            kr.co.chagok.data.ScheduleRunEntity(1, "2026-11-10", 0), kr.co.chagok.data.ScheduleRunEntity(2, "2026-12-05", 0))
        val plan = PlanCalc.plan(RecurData(listOf(water, off), runs, emptyList(), emptyList(), emptyList()), d("2026-12-16"), d("2027-01-25"), d("2026-12-16"))
        assertEquals(listOf("2026-11-10"), plan.items.filter { it.status == PlanStatus.CONFIRM && it.date < d("2026-12-16") }.map { it.date.toString() })
    }

    @Test fun looseInstallments() {
        val e = { id: Long, note: String, date: String -> EntryEntity(id = id, kind = Kind.EXPENSE, amount = 104_400, category = "건강 › 영양제", note = note, date = date, account = "생활 신용카드") }
        assertEquals(Triple("유산균 4개월치", 2, 2), kr.co.chagok.ui.recur.LooseInstallments.partOfNote("유산균 4개월치(2/2)"))
        assertEquals(null, kr.co.chagok.ui.recur.LooseInstallments.partOfNote("반반 (3/2)"))
        val entries = listOf(e(1, "유산균 4개월치(1/2)", "2026-11-27"), e(2, "유산균 4개월치(2/2)", "2026-12-27"), e(3, "예전 TV (3/3)", "2026-10-05"))
        val g = kr.co.chagok.ui.recur.LooseInstallments.find(entries, RecurData(), d("2026-12-16"))
        assertEquals(1, g.size)
        assertEquals(d("2026-11-27"), g[0].start); assertEquals(d("2026-12-27"), g[0].last); assertEquals(208_800L, g[0].total)
        assertEquals(listOf(1, 2), g[0].found.map { it.first })
        assertEquals(d("2026-11-27"), kr.co.chagok.ui.recur.LooseInstallments.find(listOf(entries[1]), RecurData(), d("2026-12-16")).single().start)
        val linked = RecurData(parts = listOf(kr.co.chagok.data.InstallmentPartEntity(9, 2, 2, "2026-12-27")))
        assertEquals(0, kr.co.chagok.ui.recur.LooseInstallments.find(listOf(entries[1]), linked, d("2026-12-16")).size)
    }

    @Test fun installmentTab() {
        val i = InstallmentEntity(id = 1, name = "노트북", total = 1_200_000, months = 3, startDate = "2026-11-10")
        val part = { n: Int -> kr.co.chagok.data.InstallmentPartEntity(1, n, 100L + n, "2026-12-10") }
        val r = { parts: List<kr.co.chagok.data.InstallmentPartEntity> -> RecurData(emptyList(), emptyList(), listOf(i), parts, emptyList()) }
        assertEquals(d("2027-01-10"), PlanCalc.lastDate(i))
        assertEquals(2, PlanCalc.nextPart(i, r(listOf(part(1)))))
        assertEquals(false, PlanCalc.finished(i, r(listOf(part(1), part(2)))))
        assertEquals(true, PlanCalc.finished(i, r(listOf(part(1), part(2), part(3))), d("2027-01-10")))
        assertEquals(null, PlanCalc.nextPart(i, r(listOf(part(1), part(2), part(3))), d("2027-01-10")))
        // 예전 앱이 앞으로 회차까지 미리 적어 둔 할부: 회차 수가 다 차도 마지막 날 전에는 진행 중 (0.49.4)
        val all = r(listOf(part(1), part(2), part(3)))
        assertEquals(false, PlanCalc.finished(i, all, d("2026-12-20")))
        assertEquals(2, PlanCalc.doneCount(i, all, d("2026-12-20")))
        assertEquals(3, PlanCalc.nextPart(i, all, d("2026-12-20")))
        assertEquals(400_000L, PlanCalc.remaining(i, all, d("2026-12-20")))
        assertEquals(PlanStatus.LATER, PlanCalc.plan(all, d("2027-01-01"), d("2027-01-31"), d("2026-12-20")).items.first { it.part == 3 }.status)
        assertEquals(400_000L, PlanCalc.plan(all, d("2026-12-01"), d("2026-12-31"), d("2026-12-20")).installmentLeft)
        assertEquals(true, PlanCalc.finished(i.copy(closed = true), r(emptyList())))
        // 12월 합계: 2회차 400,000 중 들어간 것 400,000
        val plan = PlanCalc.plan(r(listOf(part(1), part(2))), d("2026-12-01"), d("2026-12-31"), d("2026-12-20"))
        assertEquals(400_000L to 400_000L, PlanCalc.sum(plan.items))
    }

    @Test fun legacyAdopt() = runBlocking {
        val dao = app.db.dao()
        // 이미 새 앱으로 옮긴 내역 (번호는 기존 앱과 다름)
        dao.saveEntry(EntryEntity(kind = Kind.EXPENSE, amount = 104_400, category = "건강 › 영양제", note = "유산균 4개월치(1/2)", date = "2026-11-27", account = "현금"))
        val legacy = JSONObject()
            .put("assets", JSONArray().put(JSONObject().put("id", 7).put("name", "월급통장")))
            .put("entries", JSONArray().put(JSONObject().put("id", 99).put("amount", 104_400).put("category", "건강 › 영양제").put("note", "유산균 4개월치(1/2)").put("date", "2026-11-27").put("account", "현금")))
            .put("recurring", JSONArray().put(JSONObject().put("template", JSONObject().put("amount", 500_000).put("transfer", true).put("account", "월급통장").put("to", "적금").put("note", "적금").put("anchor_day", 1).toString())
                .put("frequency", "매월").put("next_date", "2027-01-01").put("enabled", 1)))
            .put("auto_debit_plans", JSONArray().put(JSONObject().put("id", 1).put("name", "통신비").put("amount", 55_000).put("asset_id", 7).put("day", 25).put("archived", 0)))
            .put("installments", JSONArray().put(JSONObject().put("id", 3).put("total_amount", 208_800).put("months", 2).put("start_date", "2026-11-27")))
            .put("installment_entries", JSONArray().put(JSONObject().put("entry_id", 99).put("installment_id", 3).put("number", 1)))
            .put("favorites", JSONArray().put(JSONObject().put("name", "점심").put("template", JSONObject().put("amount", 9_500).put("income", false).put("category", "식비 › 점심식대").put("note", "점심").toString()).put("position", 0)))
        val res = LegacyRecur(dao).adopt(legacy, d("2026-12-03"))
        assertEquals(LegacyRecur.Result(2, 1, 1), res)
        val s = dao.allSchedules()
        assertEquals(Kind.TRANSFER, s.single { it.name == "적금" }.kind)
        val bill = s.single { it.name == "통신비" }
        assertEquals("월급통장", bill.account); assertEquals(ScheduleMode.CONFIRM, bill.mode); assertEquals("2026-12-25", bill.nextDate)
        val part = dao.allInstallmentParts().single()
        assertEquals(1, part.number); assertEquals(dao.allEntries().single().id, part.entryId) // 날짜·금액·내용으로 찾아 연결
        assertEquals("유산균 4개월치", dao.allInstallments().single().name)
        assertEquals("점심", dao.allFavorites().single().name)
        // 2회차(12/27)는 아직이라 이후 자동 입력, 1회차는 다시 들어가지 않음
        assertEquals(0, RecurRunner(dao).run(d("2026-12-03")))
        assertEquals(1, RecurRunner(dao).run(d("2026-12-27")) - 0) // 2회차만 (적금은 1월)
    }
}
