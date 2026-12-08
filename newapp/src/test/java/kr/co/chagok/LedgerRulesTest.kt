package kr.co.chagok

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.FavoriteEntity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.SyncTriggers
import kr.co.chagok.ui.LedgerViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 명세 5절 T02 · T03 · T04 · T06 · T07: 이름 참조 · 회계 기준 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerRulesTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .addCallback(SyncTriggers.callback).allowMainThreadQueries().build()
    private val dao = db.dao()
    @After fun close() = db.close()

    private fun bank(name: String, open: Long = 0) = AssetEntity(name = name, groupName = "은행", kind = AssetKind.BANK, openingBalance = open)
    private fun card(name: String, pay: String) = AssetEntity(name = name, groupName = "카드", kind = AssetKind.CARD, payDay = 15, payAccount = pay)

    @Test fun renameAssetUpdatesEveryReferenceInOneGo() = runBlocking {
        // T02: 자산 이름을 바꾸면 내역 · 이체 · 카드 결제 계좌 · 정기지출 · 할부 · 즐겨찾기가 모두 따라감
        dao.insertAssets(listOf(bank("생활비통장"), bank("비상금"), card("국민카드", "생활비통장")))
        dao.insertEntries(listOf(
            EntryEntity(kind = Kind.EXPENSE, amount = 9_500, category = "식비", date = "2026-12-03", account = "생활비통장"),
            EntryEntity(kind = Kind.TRANSFER, amount = 100_000, category = "", date = "2026-12-05", account = "비상금", toAccount = "생활비통장"),
        ))
        dao.saveSchedule(ScheduleEntity(name = "관리비", amount = 210_000, category = "주거", account = "생활비통장", startDate = "2026-12-04", nextDate = "2026-12-04"))
        dao.saveSchedule(ScheduleEntity(name = "저축", kind = Kind.TRANSFER, amount = 300_000, account = "생활비통장", toAccount = "비상금", startDate = "2026-12-25", nextDate = "2026-12-25"))
        dao.saveInstallment(InstallmentEntity(name = "노트북", total = 1_200_000, months = 3, startDate = "2026-12-10", category = "생활비", account = "생활비통장"))
        dao.saveFavorite(FavoriteEntity(name = "커피", amount = 4_800, category = "식비", account = "생활비통장"))
        val a = dao.allAssets().first { it.name == "생활비통장" }
        dao.renameAsset(a.copy(name = "농협 생활비"), "생활비통장")
        assertTrue(dao.allEntries().none { it.account == "생활비통장" || it.toAccount == "생활비통장" })
        assertEquals(2, dao.allEntries().count { it.account == "농협 생활비" || it.toAccount == "농협 생활비" })
        assertEquals("농협 생활비", dao.allAssets().first { it.name == "국민카드" }.payAccount)
        assertEquals(listOf("농협 생활비", "농협 생활비"), dao.allSchedules().map { it.account })
        assertEquals("비상금", dao.allSchedules().first { it.name == "저축" }.toAccount)
        assertEquals("농협 생활비", dao.allInstallments().single().account)
        assertEquals("농협 생활비", dao.allFavorites().single().account)
        // 같은 이름은 DB 가 막음 (모호하게 합치지 않음)
        val keep = dao.allAssets().single { it.name == "비상금" }
        runCatching { dao.insertAssets(listOf(bank("비상금", 999))) } // 무시되거나 실패, 어느 쪽이든 두 개가 되지 않음
        assertEquals(keep, dao.allAssets().single { it.name == "비상금" })
        // 지우며 옮기기도 정기지출 · 할부 · 즐겨찾기까지
        dao.deleteAssetMoving(dao.allAssets().first { it.name == "농협 생활비" }, "비상금")
        assertTrue(dao.allSchedules().all { it.account == "비상금" })
        assertEquals("비상금", dao.allInstallments().single().account)
        assertEquals("", dao.allAssets().first { it.name == "국민카드" }.payAccount)
    }

    @Test fun renameCategoryKeepsIncomeAndExpenseApart() = runBlocking {
        // T02: 같은 이름이 수입 · 지출에 따로 있어도 바꾼 쪽만 바뀜. 하위 분류 · 예산 · 정기지출 · 할부 · 즐겨찾기 따라감
        dao.insertCategories(listOf(CategoryEntity(income = false, name = "기타"), CategoryEntity(income = false, name = "기타 › 선물"), CategoryEntity(income = true, name = "기타")))
        dao.insertEntries(listOf(
            EntryEntity(kind = Kind.EXPENSE, amount = 30_000, category = "기타 › 선물", date = "2026-12-03"),
            EntryEntity(kind = Kind.INCOME, amount = 50_000, category = "기타", date = "2026-12-03"),
        ))
        dao.saveBudgets(listOf(BudgetEntity("2026-12", "기타", 100_000)))
        dao.saveSchedule(ScheduleEntity(name = "용돈", kind = Kind.INCOME, amount = 50_000, category = "기타", startDate = "2026-12-01", nextDate = "2026-12-01"))
        dao.saveSchedule(ScheduleEntity(name = "후원", amount = 20_000, category = "기타 › 선물", startDate = "2026-12-01", nextDate = "2026-12-01"))
        dao.saveInstallment(InstallmentEntity(name = "선물", total = 90_000, months = 3, startDate = "2026-12-10", category = "기타 › 선물"))
        dao.saveFavorite(FavoriteEntity(name = "선물", category = "기타 › 선물"))
        val root = dao.allCategories().first { it.name == "기타" && !it.income }
        val children = dao.allCategories().filter { !it.income && it.name.startsWith("기타 › ") }
        dao.renameCategory(root.copy(name = "경조사"), "기타", children)
        assertEquals(setOf("경조사", "경조사 › 선물"), dao.allCategories().filter { !it.income }.map { it.name }.toSet())
        assertEquals("기타", dao.allCategories().single { it.income }.name)
        assertEquals("경조사 › 선물", dao.allEntries().single { it.kind == Kind.EXPENSE }.category)
        assertEquals("기타", dao.allEntries().single { it.kind == Kind.INCOME }.category)
        assertEquals("경조사", dao.allBudgets().single().category)
        assertEquals(mapOf("용돈" to "기타", "후원" to "경조사 › 선물"), dao.allSchedules().associate { it.name to it.category })
        assertEquals("경조사 › 선물", dao.allInstallments().single().category)
        assertEquals("경조사 › 선물", dao.allFavorites().single().category)
    }

    @Test fun cardBillAndOwnTransferAreNotSpending() {
        val assets = listOf(bank("월급통장", 1_000_000), bank("생활비통장"), card("국민카드", "생활비통장"))
        val e = listOf(
            // T03: 카드로 100,000원 사고, 다음 달 통장에서 카드 대금 100,000원 (이체)
            EntryEntity(kind = Kind.EXPENSE, amount = 100_000, category = "생활비", date = "2026-12-03", account = "국민카드"),
            EntryEntity(kind = Kind.TRANSFER, amount = 100_000, category = "", date = "2027-01-15", account = "생활비통장", toAccount = "국민카드"),
            // T04: 본인 통장끼리 500,000원 (수수료 500원은 비용)
            EntryEntity(kind = Kind.TRANSFER, amount = 500_000, fee = 500, category = "", date = "2026-12-04", account = "월급통장", toAccount = "생활비통장"),
        )
        assertEquals(100_500, e.sumOf { it.expenseAmount }) // 소비 100,000 + 수수료 500, 카드 대금 · 이체 금액은 빠짐
        assertEquals(0, e.sumOf { it.incomeAmount })
        val b = LedgerViewModel.balancesOf(e, assets).associate { it.asset.name to it.balance }
        assertEquals(1_000_000 - 500_000 - 500L, b["월급통장"])
        assertEquals(500_000 - 100_000L, b["생활비통장"])
        assertEquals(0L, b["국민카드"]) // 산 만큼 갚아 카드 미결제액 0
    }

    @Test fun installmentAndMonthEndRules() {
        // T06: 100,000원 3회 할부 → 합계 100,000 (나머지는 1회차: 33,334 + 33,333 + 33,333)
        assertEquals(listOf(33_334L, 33_333L, 33_333L), (1..3).map { Recur.partAmount(100_000, 3, it) })
        assertEquals(100_000L, (1..3).sumOf { Recur.partAmount(100_000, 3, it) })
        // T07: 31일 정기지출 → 2월은 말일(윤년 29일), 다음 달은 다시 31일, 연말 넘김
        val d = { s: String -> LocalDate.parse(s) }
        assertEquals(d("2028-02-29"), Recur.next(d("2028-01-31"), Freq.MONTHLY, 31))
        assertEquals(d("2028-03-31"), Recur.next(d("2028-02-29"), Freq.MONTHLY, 31))
        assertEquals(d("2027-01-31"), Recur.next(d("2026-12-31"), Freq.MONTHLY, 31))
        // 같은 기간을 두 번 계산해도 같은 날 한 번씩 (회차 중복 없음)
        val a = Recur.between(d("2026-01-31"), Freq.MONTHLY, 31, d("2027-12-01"), d("2028-03-31"))
        assertEquals(listOf("2027-12-31", "2028-01-31", "2028-02-29", "2028-03-31"), a.map { it.toString() })
        assertEquals(a, a.distinct())
    }
}
