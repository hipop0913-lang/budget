package kr.co.chagok

import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.ui.common.rowNote
import kr.co.chagok.ui.common.rowTitle
import org.junit.Assert.assertEquals
import org.junit.Test

/** 0.50.7 내역 줄: 지출처가 제목, 내용은 금액 위에 작게 */
class RowTitleTest {
    private fun e(note: String, cp: String) = EntryEntity(kind = Kind.EXPENSE, amount = 1000, category = "식비", note = note, counterparty = cp, date = "2026-12-01", account = "현금")

    @Test fun counterpartyFirst() {
        assertEquals("동네마트", rowTitle(e("장보기", "동네마트"), "식비"))
        assertEquals("장보기", rowNote(e("장보기", "동네마트")))
    }

    @Test fun noteOnly() {
        assertEquals("점심", rowTitle(e("점심", ""), "식비"))
        assertEquals("", rowNote(e("점심", "")))
    }

    @Test fun sameWordsShownOnce() {
        assertEquals("", rowNote(e("동네마트 ", "동네마트")))
        assertEquals("", rowNote(e("", "동네마트")))
    }

    @Test fun fallback() = assertEquals("식비", rowTitle(e("", ""), "식비"))

    /** 0.51.1 달력 탭 위 세 칸: 가장 긴 숫자에 맞춰 같은 크기 */
    @Test fun heroSameSize() {
        assertEquals(kr.co.chagok.ui.home.heroSize(10), kr.co.chagok.ui.home.heroSize(11))
        assertEquals(19f, kr.co.chagok.ui.home.heroSize("1,479,286".length).value)
        assertEquals(17f, kr.co.chagok.ui.home.heroSize("+1,151,904".length).value)
    }
}
