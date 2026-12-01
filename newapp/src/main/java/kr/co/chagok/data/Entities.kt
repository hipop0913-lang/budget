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
)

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
