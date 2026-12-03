package kr.co.chagok

import kr.co.chagok.data.CardVault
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

    @Test fun cardNumber() {
        assertEquals(true, CardVault.validNumber("4111111111111111")) // 검증식 맞는 시험용 번호
        assertEquals(true, CardVault.validNumber("378282246310005")) // 15자리(아멕스 시험용)
        assertEquals(false, CardVault.validNumber("4111111111111112")) // 한 자리 틀림
        assertEquals(false, CardVault.validNumber("4111")) // 너무 짧음
        assertEquals("4111111111111111", CardVault.cleanNumber("4111-1111 1111 1111"))
        assertEquals("4111 1111 1111 1111", CardVault.format("4111111111111111"))
        assertEquals("3782 822463 10005", CardVault.format("378282246310005"))
        // 유효기간
        assertEquals(true, CardVault.validExpiry("0829"))
        assertEquals(false, CardVault.validExpiry("1329")) // 13월 없음
        assertEquals(false, CardVault.validExpiry("0029"))
        assertEquals(false, CardVault.validExpiry("082"))
        assertEquals("08/29", CardVault.formatExpiry("0829"))
        val dec26 = java.time.LocalDate.of(2026, 12, 3)
        assertEquals(false, CardVault.expired("1226", dec26)) // 이번 달 말까지 유효
        assertEquals(true, CardVault.expired("1126", dec26))
        assertEquals(false, CardVault.expired("0129", dec26))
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
