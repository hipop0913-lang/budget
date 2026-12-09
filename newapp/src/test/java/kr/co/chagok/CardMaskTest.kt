package kr.co.chagok

import kr.co.chagok.data.CardMask
import kr.co.chagok.data.CvcStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 카드 앞면 번호 가리기 (16자리 맞춤) · CVC 자리수 검사 */
class CardMaskTest {
    @Test fun front() {
        assertEquals("**** **** **** 1234", CardMask.front("1234"))
        assertEquals("**** **** **** ****", CardMask.front(""))
        assertEquals("**** **** **** ****", CardMask.front("12a4"))
        assertEquals(19, CardMask.front("9876").length)
    }

    @Test fun cvcDigits() {
        assertTrue(CvcStore.valid("123"))
        assertTrue(CvcStore.valid("1234"))
        assertFalse(CvcStore.valid("12"))
        assertFalse(CvcStore.valid("12345"))
        assertFalse(CvcStore.valid("12a"))
    }
}
