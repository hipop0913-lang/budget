package kr.co.chagok.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 1 → 2: 자산에 종류·은행 이름·카드 꾸미기 칸 추가 (기존 자료 유지) */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE assets ADD COLUMN kind TEXT NOT NULL DEFAULT 'cash'")
        db.execSQL("ALTER TABLE assets ADD COLUMN bankName TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE assets ADD COLUMN color INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE assets ADD COLUMN border INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE assets ADD COLUMN last4 TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE assets ADD COLUMN payDay INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE assets ADD COLUMN payAccount TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE assets SET kind = 'card' WHERE groupName IN (SELECT name FROM asset_groups WHERE isCard = 1) OR groupName = '카드'")
        db.execSQL("UPDATE assets SET kind = 'bank' WHERE kind = 'cash' AND groupName NOT IN ('현금') AND name <> '미지정'")
        val words = BANK_WORDS.joinToString(" OR ") { "name LIKE '%$it%'" }
        db.execSQL("UPDATE assets SET kind = 'bank' WHERE kind = 'cash' AND ($words)")
        db.execSQL("UPDATE assets SET kind = 'card' WHERE kind <> 'card' AND name LIKE '%카드%'")
    }
}

/** 2 → 3: 은행·카드 알림 보관함 표 추가 (기존 자료 그대로) */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `inbox` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fingerprint` TEXT NOT NULL, `pkg` TEXT NOT NULL, `appName` TEXT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, `kind` TEXT NOT NULL, `amount` INTEGER NOT NULL, `party` TEXT NOT NULL, `date` TEXT NOT NULL, `time` TEXT NOT NULL, `dateFromText` INTEGER NOT NULL, `status` TEXT NOT NULL, `entryId` INTEGER NOT NULL, `handledAt` INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inbox_fingerprint` ON `inbox` (`fingerprint`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_inbox_status_postedAt` ON `inbox` (`status`, `postedAt`)")
    }
}

/** 3 → 4: 정기·반복 일정, 할부, 즐겨찾기 표 추가 (기존 자료 그대로) */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `kind` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `category` TEXT NOT NULL, `account` TEXT NOT NULL, `toAccount` TEXT NOT NULL, `note` TEXT NOT NULL, `counterparty` TEXT NOT NULL, `fee` INTEGER NOT NULL, `freq` TEXT NOT NULL, `anchor` INTEGER NOT NULL, `startDate` TEXT NOT NULL, `nextDate` TEXT NOT NULL, `mode` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `position` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `schedule_runs` (`scheduleId` INTEGER NOT NULL, `date` TEXT NOT NULL, `entryId` INTEGER NOT NULL, PRIMARY KEY(`scheduleId`, `date`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `installments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `total` INTEGER NOT NULL, `months` INTEGER NOT NULL, `startDate` TEXT NOT NULL, `category` TEXT NOT NULL, `account` TEXT NOT NULL, `note` TEXT NOT NULL, `counterparty` TEXT NOT NULL, `closed` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `installment_parts` (`installmentId` INTEGER NOT NULL, `number` INTEGER NOT NULL, `entryId` INTEGER NOT NULL, `date` TEXT NOT NULL, PRIMARY KEY(`installmentId`, `number`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `favorites` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `kind` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `category` TEXT NOT NULL, `account` TEXT NOT NULL, `toAccount` TEXT NOT NULL, `note` TEXT NOT NULL, `counterparty` TEXT NOT NULL, `fee` INTEGER NOT NULL, `position` INTEGER NOT NULL)")
    }
}

/** 동기화 대상 표 (전역 id uid 를 가짐) */
val UID_TABLES = listOf("entries", "categories", "asset_groups", "assets", "notes", "schedules", "installments", "favorites")

/** 4 → 5: 가족 가계부 준비. 표마다 전역 id(uid), 내역에 쓴 사람·고친 사람, 올릴 목록·동기화 상태 표 (기존 자료 그대로) */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (t in UID_TABLES) {
            db.execSQL("ALTER TABLE `$t` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
            db.execSQL("UPDATE `$t` SET uid = lower(hex(randomblob(16)))")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_${t}_uid` ON `$t` (`uid`)")
        }
        db.execSQL("ALTER TABLE `entries` ADD COLUMN `createdBy` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `entries` ADD COLUMN `updatedBy` TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_outbox` (`collection` TEXT NOT NULL, `docId` TEXT NOT NULL, `deleted` INTEGER NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`collection`, `docId`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_state` (`key` TEXT NOT NULL, `value` INTEGER NOT NULL, PRIMARY KEY(`key`))")
    }
}

/** 5 → 6: 자산에 누구 것인지(owner). 기존 자산은 모두 가족 공통("") */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `assets` ADD COLUMN `owner` TEXT NOT NULL DEFAULT ''")
    }
}

/** 6 → 7: 정기지출에 누구 것인지(owner). 기존 정기지출은 모두 가족 공통("") */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `schedules` ADD COLUMN `owner` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)

@Database(
    entities = [EntryEntity::class, CategoryEntity::class, AssetEntity::class, AssetGroupEntity::class, BudgetEntity::class, NoteEntity::class, InboxEntity::class,
        ScheduleEntity::class, ScheduleRunEntity::class, InstallmentEntity::class, InstallmentPartEntity::class, FavoriteEntity::class,
        SyncOutboxEntity::class, SyncStateEntity::class],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao
    abstract fun syncDao(): SyncDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "chagok.db")
                .addMigrations(*MIGRATIONS)
                .addCallback(SyncTriggers.callback)
                .build().also { instance = it }
        }
    }
}
