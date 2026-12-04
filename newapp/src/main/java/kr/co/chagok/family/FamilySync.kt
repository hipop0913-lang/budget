package kr.co.chagok.family

import androidx.room.withTransaction
import kr.co.chagok.data.AppDatabase
import java.time.LocalDate

/**
 * 이 폰(Room) ↔ 가족 가계부(Firestore) 맞추기 (docs/family-sync.md 5절).
 * 올리기: sync_outbox(트리거가 채움) → Remote.push → 올린 것만 지움
 * 받기: updatedAt > 마지막으로 받은 시각(5분 겹침) → 내가 아직 못 올린 문서는 건너뜀 → 트리거 끄고 Room 에 적음
 * 충돌: 문서 단위 마지막 저장 우선
 */
class FamilySync(private val db: AppDatabase, private val remote: Remote, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.dao()

    data class Result(val pushed: Int, val pulled: Int)

    suspend fun active(): Boolean = dao.syncValue(KEY_ACTIVE) == 1L

    /** 동기화 켜기 (트리거가 올릴 목록을 모으기 시작). queueAll 이면 지금 있는 정기지출을 모두 올릴 목록에 */
    suspend fun activate(queueAll: Boolean) {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 1)
            if (queueAll) dao.queueAllSchedules(now())
        }
    }

    /** 동기화 끄기: 올릴 목록 · 받은 시각 지움 (이 폰 자료는 그대로) */
    suspend fun deactivate() {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 0)
            dao.clearOutbox()
            dao.clearPulled()
            dao.setSyncValue(KEY_REFRESH_DAY, 0)
        }
    }

    /** 가족에 들어갈 때: 이 폰의 정기지출을 비우고(트리거 끈 채) 가족 것을 받을 준비 */
    suspend fun replaceWithFamily() {
        db.withTransaction {
            dao.setSyncValue(KEY_ACTIVE, 0)
            dao.clearScheduleRuns(); dao.clearSchedules()
            dao.clearOutbox(); dao.clearPulled()
            dao.setSyncValue(KEY_ACTIVE, 1)
        }
    }

    /** 날이 바뀌었으면 정기지출을 모두 다시 올림 (cal. 이 보는 nextDate 를 오늘 기준으로) */
    suspend fun refreshDaily(today: LocalDate = ScheduleDocs.today()) {
        if (!active()) return
        val day = today.toEpochDay()
        if (dao.syncValue(KEY_REFRESH_DAY) == day) return
        db.withTransaction {
            dao.queueAllSchedules(now())
            dao.setSyncValue(KEY_REFRESH_DAY, day)
        }
    }

    suspend fun pendingCount(): Int = dao.outboxSize()

    suspend fun sync(hid: String, uid: String, today: LocalDate = ScheduleDocs.today()): Result {
        val pushed = push(hid, uid, today)
        val pulled = pull(hid, today)
        dao.setSyncValue(KEY_LAST_SYNC, now())
        return Result(pushed, pulled)
    }

    suspend fun push(hid: String, uid: String, today: LocalDate = ScheduleDocs.today()): Int {
        var total = 0
        while (true) {
            val batch = dao.outbox(ScheduleDocs.COLLECTION, 400)
            if (batch.isEmpty()) break
            val docs = batch.map { o ->
                val s = if (o.deleted) null else dao.scheduleByUid(o.docId)
                o.docId to (s?.let { ScheduleDocs.toDoc(it, today) } ?: ScheduleDocs.deleted())
            }
            remote.push(hid, uid, ScheduleDocs.COLLECTION, docs)
            db.withTransaction { batch.forEach { dao.outboxDone(it.collection, it.docId, it.at) } }
            total += batch.size
            if (batch.size < 400) break
        }
        return total
    }

    suspend fun pull(hid: String, today: LocalDate = ScheduleDocs.today()): Int {
        val key = "pulled:" + ScheduleDocs.COLLECTION
        val last = dao.syncValue(key) ?: 0L
        val docs = remote.pull(hid, ScheduleDocs.COLLECTION, (last - OVERLAP_MS).coerceAtLeast(0))
        if (docs.isEmpty()) return 0
        var applied = 0
        db.withTransaction {
            val pending = dao.pendingIds(ScheduleDocs.COLLECTION).toSet()
            dao.setSyncValue(KEY_ACTIVE, 0) // 받은 것은 되올리지 않음
            for (d in docs) {
                if (d.id in pending) continue // 내가 고친 게 아직 안 올라감 → 내 것이 마지막
                val existing = dao.scheduleByUid(d.id)
                if (d.data["deleted"] == true) {
                    if (existing != null) { dao.deleteRunsOf(existing.id); dao.deleteSchedule(existing); applied++ }
                } else {
                    dao.saveSchedule(ScheduleDocs.fromDoc(d.id, d.data, existing, today)); applied++
                }
            }
            dao.setSyncValue(KEY_ACTIVE, 1)
            dao.setSyncValue(key, maxOf(last, docs.maxOf { it.updatedAt }))
        }
        return applied
    }

    companion object {
        const val KEY_ACTIVE = "active"
        const val KEY_REFRESH_DAY = "refreshDay"
        const val KEY_LAST_SYNC = "lastSync"
        /** 서버 시각 순서가 조금 어긋나도 놓치지 않게 5분 겹쳐 받음 (같은 문서는 덮어써도 같음) */
        const val OVERLAP_MS = 5 * 60_000L
        val COLLECTIONS = listOf(ScheduleDocs.COLLECTION)
    }
}
