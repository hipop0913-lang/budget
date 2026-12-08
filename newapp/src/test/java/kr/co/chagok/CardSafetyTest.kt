package kr.co.chagok

import android.content.Context
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.CardInfo
import kr.co.chagok.data.CardVault
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** T17: 카드 민감정보 정리 · 카드 뒷면 관리 정보 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CardSafetyTest {
    private val ctx: Context = RuntimeEnvironment.getApplication()
    private fun card(id: Long, name: String, last4: String = "") =
        AssetEntity(id = id, name = name, groupName = "카드", kind = AssetKind.CARD, last4 = last4, payDay = 15, payAccount = "생활비통장")

    @Test fun cleanupKeepsOnlyNumbersThatStillNeedLast4() {
        // 예전 버전이 남긴 값 (암호문 대신 가짜 글자, 값 자체는 보지 않음)
        ctx.getSharedPreferences("cvc_vault", Context.MODE_PRIVATE).edit()
            .putString("num_1", "x").putString("cvc_1", "x").putString("exp_1", "x") // 뒤 4자리 있는 카드
            .putString("num_2", "x").putString("cvc_2", "x")                        // 뒤 4자리 없는 카드
            .putString("num_9", "x")                                               // 지워진 자산
            .commit()
        val vault = CardVault(ctx)
        val removed = vault.cleanup(listOf(card(1, "국민카드", "1234"), card(2, "신한카드")))
        assertEquals(5, removed)
        assertFalse(vault.hasNumber(1))
        assertTrue(vault.hasNumber(2)) // 뒤 4자리를 꺼낼 때까지 둠
        assertEquals(1, vault.count())
        // 사용자가 지우기를 고르면 남은 것도 사라짐
        vault.remove(2)
        assertEquals(0, vault.count())
    }

    @Test fun cardBackShowsMonthUseWithoutTransfersOrFees() {
        val today = LocalDate.of(2026, 12, 8)
        val c = card(1, "국민카드", "1234")
        val bank = AssetEntity(id = 2, name = "생활비통장", groupName = "통장", kind = AssetKind.BANK, bankName = "농협")
        val e = listOf(
            EntryEntity(kind = Kind.EXPENSE, amount = 100_000, category = "식비", date = "2026-12-02", account = "국민카드"),
            EntryEntity(kind = Kind.EXPENSE, amount = 12_500, fee = 500, category = "식비", date = "2026-12-08", account = "국민카드"),
            EntryEntity(kind = Kind.EXPENSE, amount = 9_000, category = "식비", date = "2026-12-11", account = "국민카드"), // 아직 안 온 날
            EntryEntity(kind = Kind.EXPENSE, amount = 50_000, category = "식비", date = "2026-11-30", account = "국민카드"), // 지난달
            EntryEntity(kind = Kind.TRANSFER, amount = 100_000, category = "", date = "2026-12-05", account = "생활비통장", toAccount = "국민카드"), // 카드 대금
            EntryEntity(kind = Kind.EXPENSE, amount = 7_000, category = "식비", date = "2026-12-03", account = "현금"),
        )
        val info = CardInfo.of(c, e, listOf(c, bank), today)
        assertEquals(112_500, info.monthUse) // 포인트(500)는 이미 빠진 실제 낸 돈 기준
        assertEquals(2, info.monthCount)
        assertEquals("(농협) 생활비통장", info.payAccount)
    }
}
