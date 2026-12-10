package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.collect.Matching
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.InboxStatus
import kr.co.chagok.data.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** T05 · T08 · T09 · T15(알림 저장 연타): 알림 중복 · 취소 연결 · 한 번만 저장 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MatchingTest {
    private fun ex(amount: Long, date: String, note: String = "", time: String = "", account: String = "국민카드", id: Long = 0) =
        EntryEntity(id = id, kind = Kind.EXPENSE, amount = amount, category = "식비", note = note, counterparty = note, date = date, time = time, account = account)

    private fun inbox(id: Long, pkg: String, body: String, amount: Long, at: Long, kind: String = "expense", party: String = "", date: String = "2026-12-08") =
        InboxEntity(id = id, fingerprint = "f$id$body", pkg = pkg, appName = pkg, title = "", body = body, postedAt = at, kind = kind, amount = amount, party = party, date = date)

    @Test fun sameAmountDifferentShopIsOnlyWeak() {
        // T09: 같은 금액 · 같은 날이지만 다른 가게 → 확정하지 않고 "금액 · 날짜만 같아요"
        val d = Matching.duplicate(ex(12_500, "2026-12-08", "이마트", "11:24"), listOf(ex(12_500, "2026-12-08", "김밥천국", "19:02", "현금", 1)))
        assertNotNull(d); assertFalse(d!!.strong); assertEquals("금액 · 날짜만 같아요", d.why)
        // 같은 가게 · 같은 시각이면 강한 근거
        val s = Matching.duplicate(ex(12_500, "2026-12-08", "이마트", "11:24"), listOf(ex(12_500, "2026-12-08", "이마트 성수점", "11:26", id = 2)))!!
        assertTrue(s.strong); assertTrue(s.why.contains("거래처") && s.why.contains("시각"))
        // 금액이 다르면 후보 아님
        assertNull(Matching.duplicate(ex(12_500, "2026-12-08"), listOf(ex(12_000, "2026-12-08", id = 3))))
    }

    @Test fun sameTransactionFromCardBankAndPayApps() {
        // T08: 카드사 · 간편결제 앱이 같은 거래를 알림 → 뒤에 온 것을 같은 거래로 묶음
        val t = 1_765_000_000_000L
        val card = inbox(1, "card", "현대카드 승인 58,400원 이마트 승인번호 12345678", 58_400, t)
        val pay = inbox(2, "pay", "이마트 58,400원 결제 승인번호: 12345678", 58_400, t + 20 * 60_000) // 20분 뒤라도 승인번호가 같으면 같은 거래
        val other = inbox(3, "card", "현대카드 승인 58,400원 이마트 승인번호 99990000", 58_400, t + 60_000) // 같은 앱 · 다른 승인번호 → 다른 거래
        val bank = inbox(4, "bank", "출금 58,400원 이마트", 58_400, t + 90_000) // 승인번호 없음 · 다른 앱 · 3분 안
        val m = Matching.sameInInbox(listOf(card, pay, other, bank))
        assertEquals(1L, m[2]?.id)
        assertNull(m[3])
        assertEquals(1L, m[4]?.id)
        assertEquals("12345678", Matching.approvalNo(card.body))
    }

    @Test fun partialRefundReducesOriginalAndBlocksRepeatAndExcess() {
        // T05: 100,000원 거래 후 30,000원 환불 → 70,000원
        val orig = ex(100_000, "2026-12-01", "쿠팡", id = 7)
        val r = Matching.applyCancel(orig, 30_000, "2026-12-08") as Matching.Cancel.Reduce
        assertEquals(70_000, r.updated.amount)
        assertTrue(r.updated.remark.contains("[취소 30,000원 12/08]"))
        // 다른 앱에서 온 같은 취소 → 이미 반영됨
        assertEquals(Matching.Cancel.Already, Matching.applyCancel(r.updated, 30_000, "2026-12-08"))
        // 남은 금액보다 큰 취소는 막음
        assertEquals(Matching.Cancel.TooMuch(70_000), Matching.applyCancel(r.updated, 80_000, "2026-12-09"))
        // 남은 금액 전부 취소 → 지움
        assertTrue(Matching.applyCancel(r.updated, 70_000, "2026-12-10") is Matching.Cancel.Remove)
        // 원거래 후보: 취소 금액 이상 · 90일 안 · 거래처 맞는 것 먼저
        val c = inbox(9, "card", "쿠팡 취소 30,000원", 30_000, 0, kind = "cancel", party = "쿠팡")
        val list = Matching.cancelCandidates(c, listOf(ex(50_000, "2026-12-05", "마트", id = 1), orig, ex(20_000, "2026-12-06", "쿠팡", id = 2), ex(90_000, "2026-08-01", "쿠팡", id = 3)))
        assertEquals(listOf(7L, 1L), list.map { it.id })
    }

    @Test fun maskHidesLongNumbersButKeepsMoneyAndDates() {
        val m = Matching.mask("[Web발신] 국민 1234-56**-7890 12월08일 11:24 58,400원 계좌 110123456789 2026-12-08")
        assertFalse(m.contains("110123456789")); assertFalse(m.contains("56**"))
        assertTrue(m.contains("58,400원")); assertTrue(m.contains("11:24")); assertTrue(m.contains("2026-12-08"))
    }

    @Test fun savingFromInboxTwiceMakesOneEntry() = runBlocking {
        // T15: 저장 연타 · 재시도 → 한 건
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.dao()
            val id = dao.offerInbox(inbox(0, "card", "승인 12,500원", 12_500, 1L))
            val e = ex(12_500, "2026-12-08", "점심")
            assertTrue(dao.saveFromInbox(id, e, 1L) > 0)
            assertEquals(-1L, dao.saveFromInbox(id, e, 2L))
            assertEquals(1, dao.allEntries().size)
            assertEquals(InboxStatus.SAVED, dao.inboxStatus(id))
            // 취소 반영도 한 번만
            val orig = dao.allEntries().single()
            val cid = dao.offerInbox(inbox(0, "card", "취소 2,500원", 2_500, 3L, kind = "cancel"))
            val upd = (Matching.applyCancel(orig, 2_500, "2026-12-08") as Matching.Cancel.Reduce).updated
            assertTrue(dao.applyCancelFromInbox(cid, upd, null, 4L))
            assertFalse(dao.applyCancelFromInbox(cid, upd.copy(amount = 7_500), null, 5L))
            assertEquals(10_000L, dao.allEntries().single().amount)
        } finally { db.close() }
    }
    /** 0.39.0: 예전 버전이 지출처를 못 읽은 알림 → 앱을 열면 새 규칙으로 채움 (금액이 다르거나 이미 처리된 건 그대로) */
    @Test fun refillPartyForOldPendingItems() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.dao()
            val at = 1_765_356_840_000L
            val body = "[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 잔액 128,664원"
            dao.offerInbox(inbox(0, "sms", body, 4000, at).copy(title = "결제"))
            dao.offerInbox(inbox(0, "sms", "[탐나는전] 씨유(CU) 제주외도중앙점 2,700원 결제 되었습니다. 12/10 18:15 잔액 105,214원", 2700, at + 1).copy(title = "결제", status = InboxStatus.IGNORED))
            dao.offerInbox(inbox(0, "sms", "[탐나는전] 다른가게 9,000원 결제 되었습니다.", 1000, at + 2))
            dao.offerInbox(inbox(0, "sms", "[탐나는전] 아무가게 3,000원 결제 되었습니다.", 3000, at + 3, party = "직접 고친 이름"))
            assertEquals(1, kr.co.chagok.collect.Collector.refillParties(dao))
            val all = dao.allInbox().associateBy { it.amount }
            assertEquals("카페오르덴", all.getValue(4000).party)
            assertEquals("", all.getValue(2700).party)
            assertEquals("", all.getValue(1000).party)
            assertEquals("직접 고친 이름", all.getValue(3000).party)
            assertEquals(0, kr.co.chagok.collect.Collector.refillParties(dao))
        } finally { db.close() }
    }
}
