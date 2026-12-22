package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.entry.Calc
import kr.co.chagok.ui.entry.suggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcTest {
    private fun type(vararg keys: String) = keys.fold("") { s, k -> Calc.press(s, k) }

    @Test fun precedence() {
        assertEquals(19000L, Calc.eval("12000+3500*2"))
        assertEquals(5000L, Calc.eval("12000-7000"))
        assertEquals(3333L, Calc.eval("10000/3"))
        assertEquals(3334L, Calc.eval("10003/3")) // 3334.33 → 반올림
        assertEquals(1500L, Calc.eval("1000+500+")) // 끝의 연산자는 무시
    }

    @Test fun invalid() {
        assertNull(Calc.eval("5/0"))
        assertNull(Calc.eval("1000-2000")) // 0 이하
        assertNull(Calc.eval(""))
        assertNull(Calc.eval("999999999999*10")) // 너무 큼
    }

    /** 소수점 (0.56.0): 예산 × 0.8 같은 계산, 둘째 자리까지, 결과는 원 단위 반올림 */
    @Test fun decimals() {
        assertEquals("2500000*0.8", type("2", "5", "00", "00", "0", "*", ".", "8"))
        assertEquals(2_000_000L, Calc.eval("2500000*0.8"))
        assertEquals("0.8", type(".", "8"))
        assertEquals("12.5", type("1", "2", ".", ".", "5")) // 점은 한 번만
        assertEquals("1.25", type("1", ".", "2", "5", "9")) // 소수 둘째 자리까지
        assertEquals("1.00", type("1", ".", "00", "0"))
        assertEquals(true, Calc.hasOp("12.5"))
        assertEquals(13L, Calc.eval("12.5"))
        assertEquals(15_333L, Calc.eval("46000/3"))
        assertEquals(1_250L, Calc.eval("1000*1.25"))
        assertEquals("2,500,000 × 0.8", Calc.pretty("2500000*0.8"))
        assertEquals("1,234.", Calc.pretty("1234."))
        assertEquals(null, Calc.eval("1.2.3"))
    }

    @Test fun typing() {
        assertEquals("12000+3500", type("1", "2", "00", "0", "+", "3", "5", "00"))
        assertEquals("12*", type("1", "2", "+", "*")) // 연산자 바꾸기
        assertEquals("", type("+"))
        assertEquals("7", type("0", "0", "7")) // 앞자리 0 없앰
        assertEquals("15500", type("12000", "+", "3500", "="))
        assertEquals("", type("1", "+", "2", "C"))
        assertEquals("12+", type("12", "+", "3", "⌫"))
        assertEquals("12,000 + 3,500 × 2", Calc.pretty("12000+3500*2"))
    }

    @Test fun moneyCommasAndBorders() {
        val t = kr.co.chagok.ui.common.MoneyCommas
        fun show(raw: String) = t.filter(androidx.compose.ui.text.AnnotatedString(raw)).text.text
        assertEquals("1,234,567", show("1234567"))
        assertEquals("-412,300", show("-412300"))
        assertEquals("999", show("999"))
        assertEquals("", show(""))
        val m = t.filter(androidx.compose.ui.text.AnnotatedString("1234567")).offsetMapping
        assertEquals(9, m.originalToTransformed(7))
        assertEquals(7, m.transformedToOriginal(9))
        assertEquals(3, m.transformedToOriginal(4)) // "1,23|" → 숫자 3개 뒤
        // 테두리: 새 값과 0.3.0 이전 값
        val a = kr.co.chagok.ui.assets.encodeBorder(2, 1)
        assertEquals(2, kr.co.chagok.ui.assets.borderStyle(a)); assertEquals(1, kr.co.chagok.ui.assets.borderColorIndex(a))
        assertEquals(0, kr.co.chagok.ui.assets.encodeBorder(0, 5))
        assertEquals(2, kr.co.chagok.ui.assets.borderStyle(3)); assertEquals(1, kr.co.chagok.ui.assets.borderColorIndex(3)) // 예전 금색
        assertEquals(1, kr.co.chagok.ui.assets.borderStyle(1)); assertEquals(0, kr.co.chagok.ui.assets.borderColorIndex(1))
    }

    @Test fun suggestOrder() {
        fun e(id: Long, party: String, amount: Long, kind: Int = Kind.EXPENSE) =
            EntryEntity(id = id, kind = kind, amount = amount, category = "식비", note = "", date = "2026-11-0$id", account = "현금", counterparty = party)
        // 최근 순으로 들어온다고 가정 (dao.entries 정렬)
        val list = listOf(e(9, "회사 1층 카페", 4800), e(8, "회사 앞 식당", 9500), e(7, "회사 앞 식당", 9000), e(6, "회사 매점", 2300), e(5, "회사 앞 식당", 8000), e(4, "회사 월급", 1, Kind.INCOME))
        val s = suggestions(list, Kind.EXPENSE, "회사") { it.counterparty }
        assertEquals(listOf("회사 앞 식당", "회사 1층 카페", "회사 매점"), s.map { it.value })
        assertEquals(3, s[0].count)
        assertEquals(9500L, s[0].last.amount) // 가장 최근 기록
        assertEquals(emptyList<Any>(), suggestions(list, Kind.EXPENSE, "회사 앞 식당") { it.counterparty }) // 똑같이 쳤으면 안 띄움
    }
}
