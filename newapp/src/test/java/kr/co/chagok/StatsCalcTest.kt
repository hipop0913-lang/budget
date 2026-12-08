package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.stats.StatsCalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsCalcTest {
    private fun e(cat: String, amount: Long, kind: Int = Kind.EXPENSE, fee: Long = 0) =
        EntryEntity(kind = kind, amount = amount, category = cat, note = "", date = "2026-11-03", account = "현금", toAccount = if (kind == Kind.TRANSFER) "통장" else "", fee = fee)

    @Test fun groupsAndOther() {
        val list = listOf(e("식비 › 점심식대", 9500), e("식비 › 외식", 20000), e("생활비", 5000), e("교통", 3000), e("문화", 2000), e("의료", 1500), e("통신", 1000), e("", 700),
            e("", 300000, Kind.TRANSFER, fee = 500), e("급여", 3_000_000, Kind.INCOME))
        val rows = StatsCalc.byRoot(list)
        assertEquals("식비" to 29500L, rows.first())
        assertEquals(500L, rows.toMap()[StatsCalc.FEE]) // 이체는 수수료만
        assertEquals(700L, rows.toMap()[StatsCalc.NONE])
        assertEquals(null, rows.toMap()["급여"]) // 수입은 빠짐
        val top = StatsCalc.topWithOther(rows)
        assertEquals(6, top.size); assertEquals(StatsCalc.OTHER, top.last().first)
        assertEquals(rows.sumOf { it.second }, top.sumOf { it.second })
        assertEquals(listOf("점심식대" to 9500L, "외식" to 20000L).sortedByDescending { it.second }, StatsCalc.bySub(list, "식비"))
    }

    @Test fun percentsAndChange() {
        assertEquals(100, StatsCalc.percents(listOf(1, 1, 1)).sum())
        assertEquals(listOf(50, 30, 20), StatsCalc.percents(listOf(500, 300, 200)))
        assertEquals(listOf(0, 0), StatsCalc.percents(listOf(0, 0)))
        assertEquals(18, StatsCalc.change(118, 100)); assertEquals(-4, StatsCalc.change(96, 100)); assertNull(StatsCalc.change(10, 0))
    }
}
