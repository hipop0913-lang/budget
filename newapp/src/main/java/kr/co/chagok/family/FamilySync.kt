package kr.co.chagok.family

import androidx.room.withTransaction
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.EntryEntity
import java.time.LocalDate

/** 가족이 같은 기준으로 봐야 하는 설정 (config/ledger 문서) */
interface LedgerConfig {
    var monthStart: Int
    var weekStart: Int
}

/**
 * 이 폰(Room) ↔ 가족 가계부(Firestore) 맞추기 (docs/family-sync.md 5절).
 * 올리기: sync_outbox(트리거가 채움) → 표 순서대로 Remote.push → 올린 것만 지움
 * 받기: 표 순서대로 updatedAt > 마지막으로 받은 시각(5분 겹침) → 내가 아직 못 올린 문서는 건너뜀 → 트리거 끄고 Room 에 적음
 * 충돌: 문서 단위 마지막 저장 우선. 같은 이름 분류·자산은 작은 uid 하나로 합침
 * 단, 내역은 "지운 게 이김"(0.30.0): 다른 폰이 지운 내역을 이 폰이 (못 받은 채) 고쳤으면 되살리지 않고,
 * 고친 내용은 Result.dropped 로 돌려줘 화면에서 알리고 새 내역으로 되살릴 수 있게 한다 (조용히 사라지지 않게).
 */
class FamilySync(
    private val db: AppDatabase,
    private val remote: Remote,
    private val now: () -> Long = System::currentTimeMillis,
    private val config: LedgerConfig? = null,
) {
    private val dao = db.dao()

    data class Result(val pushed: Int, val pulled: Int, val configChanged: Boolean = false, val dropped: List<EntryEntity> = emptyList())

    suspend fun active(): Boolean = dao.syncValue(KEY_ACTIVE) == 1L

    private fun sql() = db.openHelper.writableDatabase

    private fun queueAll(tables: List<SyncTable> = SyncTable.ALL) {
        val at = now()
        tables.forEach { sql().execSQL(it.queueAllSql, arrayOf(at)) }
    }

    /** 동기화 켜기 (트리거가 올릴 목록을 모으기 시작). queueAll 이면 지금 있는 자료를 모두 올림(가족 만들 때) */
    suspend fun activate(queueAll: Boolean) {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 1)
            if (queueAll) { queueAll(); dao.setSyncValue(KEY_CONFIG_SENT, -1) }
            dao.setSyncValue(KEY_TABLES, TABLES_VERSION)
        }
    }

    /** 동기화 끄기: 올릴 목록 · 받은 시각 지움 (이 폰 자료는 그대로) */
    suspend fun deactivate() {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 0)
            dao.clearOutbox()
            dao.clearPulled()
            dao.setSyncValue(KEY_REFRESH_DAY, 0)
            dao.setSyncValue(KEY_CONFIG_SENT, -1)
            dao.setSyncValue(KEY_TABLES, 0)
        }
    }

    /** 가족에 들어갈 때: 이 폰의 가계부를 비우고(트리거 끈 채) 가족 것을 받을 준비. 설정은 가족 것을 따름 */
    suspend fun replaceWithFamily() {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 0)
            SyncTable.ALL.reversed().forEach { sql().execSQL("DELETE FROM `${it.collection}`") }
            dao.clearOutbox(); dao.clearPulled()
            dao.setSyncValue(KEY_CONFIG_SENT, configHash() ?: -1)
            dao.setSyncValue(KEY_TABLES, TABLES_VERSION)
            dao.setSyncValue(KEY_ACTIVE, 1)
        }
    }

    /** 가족을 빈 가계부로 시작: 내역 · 정기지출 · 할부 · 예산 · 즐겨찾기 · 메모를 비움 (분류 · 자산 목록은 남김). 호출 전에 백업 */
    suspend fun startFresh() {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 0)
            FRESH.forEach { sql().execSQL("DELETE FROM `$it`") }
        }
    }

    /**
     * 2단계(정기지출만)에서 쓰던 가족: 관리자 폰은 나머지 표를 올리고, 구성원 폰은 가족 것으로 바꿈(호출 전에 백업).
     * 할 일이 없으면 null
     */
    suspend fun upgradeNeeded(): Boolean = active() && (dao.syncValue(KEY_TABLES) ?: 0L) < TABLES_VERSION

    suspend fun upgradeAsOwner() {
        db.withTransaction {
            queueAll(SyncTable.ALL.filter { it.collection != ScheduleDocs.COLLECTION })
            dao.setSyncValue(KEY_CONFIG_SENT, -1)
            dao.setSyncValue(KEY_TABLES, TABLES_VERSION)
        }
    }

    /** 날이 바뀌었으면 정기지출을 모두 다시 올림 (cal. 이 보는 nextDate 를 오늘 기준으로) */
    suspend fun refreshDaily(today: LocalDate = ScheduleDocs.today()) {
        if (!active()) return
        val day = today.toEpochDay()
        if (dao.syncValue(KEY_REFRESH_DAY) == day) return
        db.withTransaction {
            queueAll(listOf(ScheduleTable))
            dao.setSyncValue(KEY_REFRESH_DAY, day)
        }
    }

    suspend fun pendingCount(): Int = dao.outboxSize()

    suspend fun sync(hid: String, uid: String, today: LocalDate = ScheduleDocs.today(), progress: (sent: Int, total: Int) -> Unit = { _, _ -> }): Result {
        // 받기 먼저: 다른 폰이 지운 내역을 이 폰의 못 올린 수정이 되살리지 않게 (0.30.0)
        val pulled = pull(hid, uid, today)
        val pushed = push(hid, uid, today, progress)
        dao.setSyncValue(KEY_LAST_SYNC, now())
        return pulled.copy(pushed = pushed)
    }

    /** progress: 올린 건수 / 시작할 때 올릴 건수 (처음 올리기처럼 많을 때 화면에 보여 줌) */
    suspend fun push(hid: String, uid: String, today: LocalDate = ScheduleDocs.today(), progress: (sent: Int, total: Int) -> Unit = { _, _ -> }): Int {
        val c = SyncCtx(db, uid, today, now())
        val all = dao.outboxSize()
        var total = 0
        if (all > 0) progress(0, all)
        for (t in SyncTable.ALL) {
            while (true) {
                val batch = dao.outbox(t.collection, BATCH)
                if (batch.isEmpty()) break
                val docs = batch.map { o -> o.docId to ((if (o.deleted) null else t.doc(c, o.docId)) ?: DELETED) }
                remote.push(hid, uid, t.collection, docs)
                val written = docs.filter { it.second !== DELETED }.map { it.first }
                db.withTransaction {
                    dao.setSyncValue(KEY_ACTIVE, 0)
                    t.afterPush(c, written)
                    batch.forEach { dao.outboxDone(it.collection, it.docId, it.at) }
                    dao.setSyncValue(KEY_ACTIVE, 1)
                }
                total += batch.size
                progress(minOf(total, all), maxOf(all, total))
                if (batch.size < BATCH) break
            }
        }
        // 달 시작일 · 주 시작 요일
        val cfg = config
        val h = configHash()
        if (cfg != null && h != null && h != dao.syncValue(KEY_CONFIG_SENT)) {
            remote.push(hid, uid, CONFIG, listOf(LEDGER to mapOf("monthStart" to cfg.monthStart.toLong(), "weekStart" to cfg.weekStart.toLong(), "deleted" to false)))
            dao.setSyncValue(KEY_CONFIG_SENT, h)
            total++
        }
        return total
    }

    suspend fun pull(hid: String, uid: String = "", today: LocalDate = ScheduleDocs.today()): Result {
        val c = SyncCtx(db, uid, today, now())
        var applied = 0
        val dropped = mutableListOf<EntryEntity>()
        for (t in SyncTable.ALL) {
            val key = "pulled:" + t.collection
            val last = dao.syncValue(key) ?: 0L
            val docs = remote.pull(hid, t.collection, (last - OVERLAP_MS).coerceAtLeast(0))
            if (docs.isEmpty()) continue
            db.withTransaction {
                val pending = dao.pendingIds(t.collection).toSet()
                val pendingDeletes = if (t === EntryTable) dao.pendingDeletes(t.collection).toSet() else emptySet()
                dao.setSyncValue(KEY_ACTIVE, 0) // 받은 것은 되올리지 않음
                for (d in docs) {
                    if (d.id in pending && t === EntryTable && d.data["deleted"] == true && d.id !in pendingDeletes) {
                        // 내역: 지운 게 이김. 이 폰에서 고친 내용은 따로 돌려줌
                        db.syncDao().entry(d.id)?.let { dropped += it }
                        t.remove(c, d.id); dao.outboxDrop(t.collection, d.id); applied++
                        continue
                    }
                    if (d.id in pending) continue // 내가 고친 게 아직 안 올라감 → 내 것이 마지막
                    val ok = if (d.data["deleted"] == true) t.remove(c, d.id) else t.apply(c, d.id, d.data)
                    if (ok) applied++
                }
                dao.setSyncValue(KEY_ACTIVE, 1)
                dao.setSyncValue(key, maxOf(last, docs.maxOf { it.updatedAt }))
            }
        }
        return Result(0, applied, pullConfig(hid), dropped)
    }

    /** 가족 설정 받기. 이 폰에서 바꾸고 아직 못 올렸으면 이 폰 것이 이김 */
    private suspend fun pullConfig(hid: String): Boolean {
        val cfg = config ?: return false
        val key = "pulled:$CONFIG"
        val last = dao.syncValue(key) ?: 0L
        val d = remote.pull(hid, CONFIG, (last - OVERLAP_MS).coerceAtLeast(0)).lastOrNull { it.id == LEDGER } ?: return false
        dao.setSyncValue(key, maxOf(last, d.updatedAt))
        if (configHash() != dao.syncValue(KEY_CONFIG_SENT)) return false
        val ms = d.data.int("monthStart").takeIf { it in 1..31 } ?: return false
        val ws = d.data.int("weekStart").coerceIn(0, 6)
        val changed = ms != cfg.monthStart || ws != cfg.weekStart
        cfg.monthStart = ms; cfg.weekStart = ws
        dao.setSyncValue(KEY_CONFIG_SENT, configHash() ?: -1)
        return changed
    }

    private fun configHash(): Long? = config?.let { it.monthStart * 10L + it.weekStart }

    companion object {
        const val KEY_ACTIVE = "active"
        const val KEY_REFRESH_DAY = "refreshDay"
        const val KEY_LAST_SYNC = "lastSync"
        /** 마지막으로 올린 설정 값 (monthStart * 10 + weekStart) */
        const val KEY_CONFIG_SENT = "configSent"
        /** 이 폰이 맞추는 표의 판: 2단계 = 정기지출만(0), 3단계 = 전부(3) */
        const val KEY_TABLES = "tables"
        const val TABLES_VERSION = 3L
        const val CONFIG = "config"
        const val LEDGER = "ledger"
        const val BATCH = 400
        /** 서버 시각 순서가 조금 어긋나도 놓치지 않게 5분 겹쳐 받음 (같은 문서는 덮어써도 같음) */
        const val OVERLAP_MS = 5 * 60_000L
        private val DELETED: Map<String, Any?> = mapOf("deleted" to true)
        /** 빈 가계부로 시작할 때 비우는 표 (가리키는 쪽 먼저) */
        val FRESH = listOf("schedule_runs", "installment_parts", "entries", "schedules", "installments", "budgets", "favorites", "notes")
        /** 가족 가계부를 지울 때 비우는 컬렉션 */
        val COLLECTIONS: List<String> get() = SyncTable.ALL.map { it.collection } + CONFIG
    }
}
