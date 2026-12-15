package kr.co.chagok.data

import androidx.room.ColumnInfo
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
 * 지출의 fee 는 포인트 · 할인으로 쓴 금액: amount 가 실제로 낸 돈(지출 합계에 들어감), fee 는 기록만.
 */
@Entity(tableName = "entries", indices = [Index("date"), Index(value = ["uid"], unique = true)])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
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
    /** 가족 가계부: 쓴 사람 · 마지막으로 고친 사람 uid (가족 연결 전 내역은 "") */
    @ColumnInfo(defaultValue = "") val createdBy: String = "",
    @ColumnInfo(defaultValue = "") val updatedBy: String = "",
) {
    /** 지출로 집계되는 금액 (이체는 수수료만) */
    val expenseAmount: Long get() = when (kind) {
        Kind.TRANSFER -> fee
        Kind.INCOME -> 0
        else -> amount
    }
    val incomeAmount: Long get() = if (kind == Kind.INCOME) amount else 0
    /** 지출에 쓴 포인트 · 할인 (합계 · 잔액에는 안 들어감) */
    val points: Long get() = if (kind == Kind.EXPENSE) fee else 0
    val rootCategory: String get() = category.substringBefore(" › ")
    val subCategory: String get() = if (category.contains(" › ")) category.substringAfter(" › ") else ""
}

@Entity(tableName = "categories", indices = [Index(value = ["income", "name"], unique = true), Index(value = ["uid"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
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

@Entity(tableName = "asset_groups", indices = [Index(value = ["name"], unique = true), Index(value = ["uid"], unique = true)])
data class AssetGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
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

@Entity(tableName = "assets", indices = [Index(value = ["name"], unique = true), Index(value = ["uid"], unique = true)])
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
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
    /** 가족 가계부에서 누구 것인지: "" 가족 공통, 그 밖엔 그 사람 uid (그 사람만 고르고 고침) */
    @ColumnInfo(defaultValue = "") val owner: String = "",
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

@Entity(tableName = "notes", indices = [Index(value = ["uid"], unique = true)])
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val month: String,
    val body: String,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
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

/** 정기지출 · 반복 내역 (그날이 오면 자동 입력 또는 확인하고 입력) */
@Entity(tableName = "schedules", indices = [Index(value = ["uid"], unique = true)])
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
    val name: String,
    val kind: Int = Kind.EXPENSE,
    val amount: Long,
    val category: String = "",
    val account: String = "미지정",
    val toAccount: String = "",
    val note: String = "",
    val counterparty: String = "",
    val fee: Long = 0,
    /** daily · weekly · monthly · yearly */
    val freq: String = Freq.MONTHLY,
    /** 매월: 1~31(없는 달은 말일) · 매주: 1(월)~7(일) · 매년: MMDD */
    val anchor: Int = 1,
    val startDate: String,
    /** 다음에 돌아올 날 */
    val nextDate: String,
    /** auto: 자동으로 입력 · confirm: 확인하고 입력(금액이 바뀌는 요금) */
    val mode: String = ScheduleMode.AUTO,
    val enabled: Boolean = true,
    val position: Int = 0,
    /** 누구 것인지 (0.47.0, 가족 가계부): "" 가족 공통, uid 면 그 구성원 것 (보험료처럼 각자 내는 것) */
    @ColumnInfo(defaultValue = "") val owner: String = "",
)

object Freq { const val DAILY = "daily"; const val WEEKLY = "weekly"; const val MONTHLY = "monthly"; const val YEARLY = "yearly" }
object ScheduleMode { const val AUTO = "auto"; const val CONFIRM = "confirm" }

/** 일정이 돌아온 날의 기록. entryId 0 = 확인 대기, -1 = 건너뜀 */
@Entity(tableName = "schedule_runs", primaryKeys = ["scheduleId", "date"])
data class ScheduleRunEntity(
    val scheduleId: Long,
    val date: String,
    val entryId: Long = 0,
)

/** 할부: 총액을 개월 수로 나눠 달마다 그 달 몫을 입력 (첫 달에 나머지 원 단위) */
@Entity(tableName = "installments", indices = [Index(value = ["uid"], unique = true)])
data class InstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
    val name: String,
    val total: Long,
    val months: Int,
    /** 첫 회 날짜 (매달 같은 날, 없는 달은 말일) */
    val startDate: String,
    val category: String = "",
    val account: String = "미지정",
    val note: String = "",
    val counterparty: String = "",
    /** 다 갚았거나 멈춤 */
    val closed: Boolean = false,
)

/** 할부 회차 ↔ 입력된 내역 (entryId 0 = 예전 앱에서 이미 입력해 연결만 못 한 회차) */
@Entity(tableName = "installment_parts", primaryKeys = ["installmentId", "number"])
data class InstallmentPartEntity(
    val installmentId: Long,
    val number: Int,
    val entryId: Long,
    val date: String,
)

/** 즐겨찾기: 자주 쓰는 내역을 한 번에 채움 */
@Entity(tableName = "favorites", indices = [Index(value = ["uid"], unique = true)])
data class FavoriteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 가족 가계부에서 쓰는 전역 id. 비워 두면 DB 가 채움(트리거), 고칠 때 비워도 원래 값이 유지됨 */
    @ColumnInfo(defaultValue = "") val uid: String = "",
    val name: String,
    val kind: Int = Kind.EXPENSE,
    val amount: Long = 0,
    val category: String = "",
    val account: String = "",
    val toAccount: String = "",
    val note: String = "",
    val counterparty: String = "",
    val fee: Long = 0,
    val position: Int = 0,
)

/**
 * 가족 가계부로 올릴 것 (SQLite 트리거가 채움, docs/family-sync.md 4절).
 * docId 는 Firestore 문서 id (= 행의 uid). deleted 1 이면 지운 행 → deleted: true 로 올림
 */
@Entity(tableName = "sync_outbox", primaryKeys = ["collection", "docId"])
data class SyncOutboxEntity(
    val collection: String,
    val docId: String,
    val deleted: Boolean = false,
    val at: Long = 0,
)

/** 동기화 상태 값 ("active" 1 = 트리거 켬, "pulled:<표>" = 마지막으로 받은 서버 시각 ms 등) */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    val value: Long,
)
