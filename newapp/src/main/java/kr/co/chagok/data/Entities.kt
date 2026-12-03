package kr.co.chagok.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 내역 종류 */
object Kind {
    const val EXPENSE = 0
    const val INCOME = 1
    const val TRANSFER = 2
}

/**
 * 내역 한 건. 분류는 기존 앱처럼 "식비 › 점심식대" 형태의 전체 경로 문자열.
 * 이체는 account(출금) → toAccount(입금), fee는 지출로 잡는다.
 */
@Entity(tableName = "entries", indices = [Index("date")])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: Int,
    val amount: Long,
    val category: String,
    val note: String = "",
    val date: String,
    val account: String = "미지정",
    val toAccount: String = "",
    val counterparty: String = "",
    val fee: Long = 0,
    val memo: String = "",
    val remark: String = "",
    val photoUri: String = "",
    val time: String = "",
    val tags: String = "",
    val autoDebit: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** 지출로 집계되는 금액 (이체는 수수료만) */
    val expenseAmount: Long get() = when (kind) {
        Kind.TRANSFER -> fee
        Kind.INCOME -> 0
        else -> amount
    }
    val incomeAmount: Long get() = if (kind == Kind.INCOME) amount else 0
    val rootCategory: String get() = category.substringBefore(" › ")
    val subCategory: String get() = if (category.contains(" › ")) category.substringAfter(" › ") else ""
}

@Entity(tableName = "categories", indices = [Index(value = ["income", "name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val income: Boolean,
    /** 전체 경로. 하위 분류는 "식비 › 점심식대" */
    val name: String,
    val icon: String = "",
    val archived: Boolean = false,
    val position: Int = 0,
) {
    val isRoot: Boolean get() = !name.contains(" › ")
    val parent: String get() = name.substringBefore(" › ")
    val leaf: String get() = name.substringAfterLast(" › ")
}

@Entity(tableName = "asset_groups", indices = [Index(value = ["name"], unique = true)])
data class AssetGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isCard: Boolean = false,
    val position: Int = 0,
    val archived: Boolean = false,
)

object AssetKind {
    const val CASH = "cash"
    const val BANK = "bank"
    const val CARD = "card"
}

/** 이름에 이 말이 있으면 통장으로 짐작 */
val BANK_WORDS = listOf("은행", "통장", "계좌", "저축", "적금", "예금", "뱅크", "증권", "CMA")

@Entity(tableName = "assets", indices = [Index(value = ["name"], unique = true)])
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val groupName: String,
    val openingBalance: Long = 0,
    val memo: String = "",
    val position: Int = 0,
    val hidden: Boolean = false,
    val archived: Boolean = false,
    /** cash | bank | card */
    val kind: String = AssetKind.CASH,
    /** 은행·카드사 이름 (예: 농협) */
    val bankName: String = "",
    /** 카드 앞면 / 은행 표시 색 (0~7 팔레트) */
    val color: Int = 0,
    /** 카드 테두리 0 없음 · 1 얇게 · 2 굵게 · 3 금색 */
    val border: Int = 0,
    val last4: String = "",
    /** 카드 결제일 (0 = 없음) */
    val payDay: Int = 0,
    /** 카드 대금 출금 자산 이름 */
    val payAccount: String = "",
) {
    /** "(농협) 생활비통장" */
    val display: String get() = if (bankName.isNotBlank()) "($bankName) $name" else name
}

/** 예산. category ""은 전체 예산 */
@Entity(tableName = "budgets", primaryKeys = ["month", "category"])
data class BudgetEntity(
    val month: String,
    val category: String,
    val amount: Long,
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val month: String,
    val body: String,
)

/**
 * 은행·카드 알림 보관함 (확인 대기 → 저장/무시).
 * 백업 파일에는 넣지 않는다 (기존 앱과 같음).
 */
@Entity(tableName = "inbox", indices = [Index(value = ["fingerprint"], unique = true), Index(value = ["status", "postedAt"])])
data class InboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 같은 알림이 두 번 들어오지 않게 (앱 · 제목 · 내용 · 받은 시각) */
    val fingerprint: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val body: String,
    val postedAt: Long,
    /** expense · income · transfer · cancel · card_bill · unknown */
    val kind: String,
    val amount: Long = 0,
    val party: String = "",
    val date: String,
    val time: String = "",
    /** 날짜를 알림 글에서 찾았는지 (못 찾으면 받은 날) */
    val dateFromText: Boolean = false,
    /** pending · saved · ignored */
    val status: String = InboxStatus.PENDING,
    val entryId: Long = 0,
    val handledAt: Long = 0,
)

object InboxStatus {
    const val PENDING = "pending"
    const val SAVED = "saved"
    const val IGNORED = "ignored"
}
