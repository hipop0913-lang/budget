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
    /** 전역 id(uid)가 곧 문서 id 인 표 */
    val UID_SYNCED = listOf("entries", "categories", "asset_groups", "assets", "schedules", "installments", "favorites", "notes")

    /**
     * 여러 칸을 묶어 문서 id 를 만드는 표: 표 → (SQL 식 만들기, 그 식이 비면 건너뜀).
     * budgets: {달}_{분류 UTF-8 16진수} · schedule_runs: {정기 uid}_{날짜} · installment_parts: {할부 uid}_{회차}
     */
    fun keyOf(table: String, row: String): String = when (table) {
        "budgets" -> "$row.month || '_' || hex($row.category)"
        "schedule_runs" -> "(SELECT uid FROM schedules WHERE id = $row.scheduleId) || '_' || $row.date"
        "installment_parts" -> "(SELECT uid FROM installments WHERE id = $row.installmentId) || '_' || $row.number"
        else -> "$row.uid"
    }
    val KEYED = listOf("budgets", "schedule_runs", "installment_parts")

    private const val NOW = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"
    private const val ACTIVE = "(SELECT value FROM sync_state WHERE `key` = 'active') = 1"
    private const val NEW_UID = "lower(hex(randomblob(16)))"

    val callback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) { install(db) }
    }

    private fun queue(table: String, key: String, deleted: Int) =
        "INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) SELECT '$table', k, $deleted, $NOW FROM (SELECT $key AS k) WHERE k IS NOT NULL AND k <> '';"

    fun install(db: SupportSQLiteDatabase) {
        for (t in UID_TABLES) {
            db.execSQL("CREATE TRIGGER IF NOT EXISTS uid_v1_ins_$t AFTER INSERT ON `$t` WHEN NEW.uid = '' BEGIN UPDATE `$t` SET uid = $NEW_UID WHERE rowid = NEW.rowid; END")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS uid_v1_upd_$t AFTER UPDATE OF uid ON `$t` WHEN NEW.uid = '' BEGIN " +
                "UPDATE `$t` SET uid = CASE WHEN OLD.uid <> '' THEN OLD.uid ELSE $NEW_UID END WHERE rowid = NEW.rowid; END")
        }
        // 2단계 트리거(정기지출만) → v2 로 바꿈
        for (k in listOf("ins", "upd", "del")) db.execSQL("DROP TRIGGER IF EXISTS sync_v1_${k}_schedules")
        for (t in UID_SYNCED + KEYED) {
            val newKey = keyOf(t, "NEW"); val oldKey = keyOf(t, "OLD")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS sync_v2_ins_$t AFTER INSERT ON `$t` WHEN $ACTIVE BEGIN ${queue(t, newKey, 0)} END")
            // 문서 id 가 바뀌면(분류 이름을 바꿔 예산 칸이 바뀐 경우 등) 옛 문서는 지움.
            // 새 id 가 비면(화면 코드가 uid 를 비워 저장 → 곧 되살아남) 지우지 않음
            db.execSQL("CREATE TRIGGER IF NOT EXISTS sync_v2_upd_$t AFTER UPDATE ON `$t` WHEN $ACTIVE BEGIN " +
                "INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) SELECT '$t', o, 1, $NOW FROM (SELECT $oldKey AS o, $newKey AS n) " +
                "WHERE o IS NOT NULL AND o <> '' AND n IS NOT NULL AND n <> '' AND o IS NOT n; ${queue(t, newKey, 0)} END")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS sync_v2_del_$t AFTER DELETE ON `$t` WHEN $ACTIVE BEGIN ${queue(t, oldKey, 1)} END")
        }
    }
}
