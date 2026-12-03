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

@Database(
    entities = [EntryEntity::class, CategoryEntity::class, AssetEntity::class, AssetGroupEntity::class, BudgetEntity::class, NoteEntity::class, InboxEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "chagok.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
