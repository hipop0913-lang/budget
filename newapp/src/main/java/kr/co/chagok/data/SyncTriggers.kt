package kr.co.chagok.data

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 가족 가계부용 SQLite 트리거 (docs/family-sync.md 4절). DB 를 열 때마다 없으면 만든다.
 *
 * - uid 채우기: uid 를 비워 넣으면 무작위 값을, 고칠 때 비우면 원래 값을 되살림 (화면 코드가 uid 를 몰라도 됨)
 * - 올릴 목록: 동기화 중(sync_state.active = 1)일 때 동기화 대상 표가 바뀌면 sync_outbox 에 (표, uid) 를 넣음.
 *   받은 문서를 적을 때는 active 를 0 으로 꺼서 되올리지 않음.
 *
 * 트리거 내용을 바꾸면 이름의 판(v1)을 올리고 옛 이름은 DROP 한다.
 */
object SyncTriggers {
    /** 지금 동기화하는 표 (2단계: 정기지출) */
    val SYNCED = listOf("schedules")

    private const val NOW = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"
    private const val ACTIVE = "(SELECT value FROM sync_state WHERE `key` = 'active') = 1"
    private const val NEW_UID = "lower(hex(randomblob(16)))"

    val callback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) { install(db) }
    }

    fun install(db: SupportSQLiteDatabase) {
        for (t in UID_TABLES) {
            db.execSQL("CREATE TRIGGER IF NOT EXISTS uid_v1_ins_$t AFTER INSERT ON `$t` WHEN NEW.uid = '' BEGIN UPDATE `$t` SET uid = $NEW_UID WHERE rowid = NEW.rowid; END")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS uid_v1_upd_$t AFTER UPDATE OF uid ON `$t` WHEN NEW.uid = '' BEGIN " +
                "UPDATE `$t` SET uid = CASE WHEN OLD.uid <> '' THEN OLD.uid ELSE $NEW_UID END WHERE rowid = NEW.rowid; END")
        }
        for (t in SYNCED) {
            db.execSQL("CREATE TRIGGER IF NOT EXISTS sync_v1_ins_$t AFTER INSERT ON `$t` WHEN NEW.uid <> '' AND $ACTIVE BEGIN " +
                "INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) VALUES ('$t', NEW.uid, 0, $NOW); END")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS sync_v1_upd_$t AFTER UPDATE ON `$t` WHEN NEW.uid <> '' AND $ACTIVE BEGIN " +
                "INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) VALUES ('$t', NEW.uid, 0, $NOW); END")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS sync_v1_del_$t AFTER DELETE ON `$t` WHEN OLD.uid <> '' AND $ACTIVE BEGIN " +
                "INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) VALUES ('$t', OLD.uid, 1, $NOW); END")
        }
    }
}
