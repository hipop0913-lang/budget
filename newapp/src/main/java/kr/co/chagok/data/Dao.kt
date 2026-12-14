package kr.co.chagok.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    // 정기 · 반복
    @Query("SELECT * FROM schedules ORDER BY position, id") fun schedules(): Flow<List<ScheduleEntity>>
    @Query("SELECT * FROM schedules ORDER BY position, id") suspend fun allSchedules(): List<ScheduleEntity>
    @Upsert suspend fun saveSchedule(s: ScheduleEntity): Long
    @Delete suspend fun deleteSchedule(s: ScheduleEntity)
    @Query("SELECT * FROM schedule_runs") fun scheduleRuns(): Flow<List<ScheduleRunEntity>>
    @Query("SELECT * FROM schedule_runs") suspend fun allScheduleRuns(): List<ScheduleRunEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addRun(r: ScheduleRunEntity): Long
    @Upsert suspend fun saveRun(r: ScheduleRunEntity)
    @Delete suspend fun deleteRun(r: ScheduleRunEntity)
    @Query("DELETE FROM schedule_runs WHERE scheduleId = :id") suspend fun deleteRunsOf(id: Long)

    // 할부
    @Query("SELECT * FROM installments ORDER BY closed, startDate DESC, id DESC") fun installments(): Flow<List<InstallmentEntity>>
    @Query("SELECT * FROM installments") suspend fun allInstallments(): List<InstallmentEntity>
    @Upsert suspend fun saveInstallment(i: InstallmentEntity): Long
    @Delete suspend fun deleteInstallment(i: InstallmentEntity)
    @Query("SELECT * FROM installment_parts") fun installmentParts(): Flow<List<InstallmentPartEntity>>
    @Query("SELECT * FROM installment_parts") suspend fun allInstallmentParts(): List<InstallmentPartEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addPart(p: InstallmentPartEntity): Long
    @Query("DELETE FROM installment_parts WHERE installmentId = :id") suspend fun deletePartsOf(id: Long)
    @Query("DELETE FROM entries WHERE id IN (:ids)") suspend fun deleteEntriesById(ids: List<Long>)

    // 즐겨찾기
    @Query("SELECT * FROM favorites ORDER BY position, id") fun favorites(): Flow<List<FavoriteEntity>>
    @Query("SELECT * FROM favorites ORDER BY position, id") suspend fun allFavorites(): List<FavoriteEntity>
    @Upsert suspend fun saveFavorite(f: FavoriteEntity): Long
    @Delete suspend fun deleteFavorite(f: FavoriteEntity)

    @Query("DELETE FROM schedules") suspend fun clearSchedules()
    @Query("DELETE FROM schedule_runs") suspend fun clearScheduleRuns()
    @Query("DELETE FROM installments") suspend fun clearInstallments()
    @Query("DELETE FROM installment_parts") suspend fun clearInstallmentParts()
    @Query("DELETE FROM favorites") suspend fun clearFavorites()

    // 알림 보관함
    @Query("SELECT * FROM inbox WHERE status = 'pending' ORDER BY postedAt DESC, id DESC")
    fun pendingInbox(): Flow<List<InboxEntity>>

    @Query("SELECT * FROM inbox WHERE status <> 'pending' ORDER BY handledAt DESC, id DESC LIMIT 200")
    fun handledInbox(): Flow<List<InboxEntity>>

    @Query("SELECT COUNT(*) FROM inbox WHERE status <> 'pending'")
    fun handledCount(): Flow<Int>

    /** 같은 알림(fingerprint)이 이미 있으면 무시하고 -1 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun offerInbox(item: InboxEntity): Long

    @Query("UPDATE inbox SET status = :status, entryId = :entryId, handledAt = :at WHERE id = :id")
    suspend fun markInbox(id: Long, status: String, entryId: Long, at: Long)

    @Query("SELECT status FROM inbox WHERE id = :id") suspend fun inboxStatus(id: Long): String?

    /** 0.39.0: 지출처를 못 읽은 채 남아 있는 알림 (새 규칙으로 다시 읽기) */
    @Query("SELECT * FROM inbox WHERE status = 'pending' AND party = ''")
    suspend fun pendingWithoutParty(): List<InboxEntity>

    @Query("UPDATE inbox SET party = :party WHERE id = :id AND status = 'pending' AND party = ''")
    suspend fun fillInboxParty(id: Long, party: String)

    /**
     * 알림 → 내역 저장을 한 번만 (0.30.0). 이미 처리된 알림(두 번 누름 · 재시도)이면 저장하지 않고 -1.
     * 저장과 알림 표시가 한 트랜잭션이라 둘 중 하나만 남지 않음.
     */
    @androidx.room.Transaction
    suspend fun saveFromInbox(itemId: Long, entry: EntryEntity, at: Long): Long {
        if (inboxStatus(itemId) != InboxStatus.PENDING) return -1
        val id = saveEntry(entry.copy(id = 0, createdAt = at))
        markInbox(itemId, InboxStatus.SAVED, id, at)
        return id
    }

    /**
     * 알림 → 정기지출과 합치기 (0.40.0). entry.id 가 있으면 그 내역을 고치고, 없으면 새로 넣음.
     * run 이 있으면 그날 기록을 이 내역으로 남겨 정기지출이 다시 적지 않게 함. 이미 처리된 알림이면 -1
     */
    @androidx.room.Transaction
    suspend fun mergeFromInbox(itemId: Long, entry: EntryEntity, run: ScheduleRunEntity?, at: Long): Long {
        if (inboxStatus(itemId) != InboxStatus.PENDING) return -1
        val id = if (entry.id != 0L) { saveEntry(entry); entry.id } else saveEntry(entry.copy(createdAt = at))
        if (run != null) saveRun(run.copy(entryId = id))
        markInbox(itemId, InboxStatus.SAVED, id, at)
        return id
    }

    /** 취소 알림을 원래 내역에 반영 (부분: updated 저장, 전액: remove 지움). 이미 처리된 알림이면 false */
    @androidx.room.Transaction
    suspend fun applyCancelFromInbox(itemId: Long, updated: EntryEntity?, remove: EntryEntity?, at: Long): Boolean {
        if (inboxStatus(itemId) != InboxStatus.PENDING) return false
        val target = updated ?: remove ?: return false
        if (updated != null) saveEntry(updated)
        if (remove != null) deleteEntry(remove)
        markInbox(itemId, InboxStatus.SAVED, target.id, at)
        return true
    }

    @Query("DELETE FROM inbox WHERE status <> 'pending'")
    suspend fun clearHandledInbox()

    @Query("SELECT * FROM inbox")
    suspend fun allInbox(): List<InboxEntity>

    // 내역
    @Query("SELECT * FROM entries ORDER BY date DESC, time DESC, id DESC")
    fun entries(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries")
    suspend fun allEntries(): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun entry(id: Long): EntryEntity?

    @Query("SELECT id FROM entries WHERE uid = :uid")
    suspend fun entryIdByUid(uid: String): Long?

    // 가족 가계부 동기화
    @Query("SELECT * FROM schedules WHERE uid = :uid") suspend fun scheduleByUid(uid: String): ScheduleEntity?
    @Query("SELECT * FROM sync_outbox WHERE collection = :collection ORDER BY at LIMIT :limit") suspend fun outbox(collection: String, limit: Int = 400): List<SyncOutboxEntity>
    @Query("SELECT COUNT(*) FROM sync_outbox") fun outboxCount(): Flow<Int>
    @Query("SELECT COUNT(*) FROM sync_outbox") suspend fun outboxSize(): Int
    @Query("SELECT docId FROM sync_outbox WHERE collection = :collection") suspend fun pendingIds(collection: String): List<String>
    @Query("SELECT docId FROM sync_outbox WHERE collection = :collection AND deleted = 1") suspend fun pendingDeletes(collection: String): List<String>
    @Query("DELETE FROM sync_outbox WHERE collection = :collection AND docId = :docId") suspend fun outboxDrop(collection: String, docId: String)
    /** 올린 것 지우기. 올리는 동안 다시 바뀐 것(at 이 더 큼)은 남김 */
    @Query("DELETE FROM sync_outbox WHERE collection = :collection AND docId = :docId AND at <= :at") suspend fun outboxDone(collection: String, docId: String, at: Long)
    @Query("DELETE FROM sync_outbox") suspend fun clearOutbox()
    @Query("SELECT value FROM sync_state WHERE `key` = :key") suspend fun syncValue(key: String): Long?
    @Query("INSERT OR REPLACE INTO sync_state(`key`, value) VALUES (:key, :value)") suspend fun setSyncValue(key: String, value: Long)
    @Query("DELETE FROM sync_state WHERE `key` LIKE 'pulled:%'") suspend fun clearPulled()

    @Upsert
    suspend fun saveEntry(entry: EntryEntity): Long

    @Delete
    suspend fun deleteEntry(entry: EntryEntity)

    @Delete
    suspend fun deleteEntries(items: List<EntryEntity>)

    /** 되돌리기: 같은 번호로 다시 넣기 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun restoreEntries(items: List<EntryEntity>)

    @Query("SELECT COUNT(*) FROM entries")
    suspend fun entryCount(): Int

    // 분류
    @Query("SELECT * FROM categories ORDER BY income, position, id")
    fun categories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun allCategories(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(items: List<CategoryEntity>)

    // 자산
    @Query("SELECT * FROM assets ORDER BY position, id")
    fun assets(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets")
    suspend fun allAssets(): List<AssetEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAssets(items: List<AssetEntity>)

    @Upsert
    suspend fun saveAsset(asset: AssetEntity): Long

    @Delete
    suspend fun deleteAsset(asset: AssetEntity)

    @Upsert
    suspend fun saveCategory(category: CategoryEntity): Long

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    @Upsert
    suspend fun saveCategories(items: List<CategoryEntity>)

    @Upsert
    suspend fun saveAssets(items: List<AssetEntity>)

    @Query("SELECT COUNT(*) FROM entries WHERE account = :name OR toAccount = :name")
    suspend fun entriesUsingAsset(name: String): Int

    @Query("DELETE FROM entries WHERE account = :name OR toAccount = :name")
    suspend fun deleteEntriesOfAsset(name: String): Int

    @Query("UPDATE entries SET account = :to WHERE account = :from")
    suspend fun moveAccount(from: String, to: String)

    @Query("UPDATE entries SET toAccount = :to WHERE toAccount = :from")
    suspend fun moveToAccount(from: String, to: String)

    @Query("UPDATE assets SET payAccount = :to WHERE payAccount = :from")
    suspend fun movePayAccount(from: String, to: String)

    // 0.30.0: 정기지출 · 할부 · 즐겨찾기도 자산 · 분류를 이름으로 가리키므로 함께 바꿈 (예전엔 내역만 바뀌어 다음 회차 참조가 끊겼음)
    @Query("UPDATE schedules SET account = CASE WHEN account = :from THEN :to ELSE account END, toAccount = CASE WHEN toAccount = :from THEN :to ELSE toAccount END WHERE account = :from OR toAccount = :from")
    suspend fun moveScheduleAccount(from: String, to: String)
    @Query("UPDATE installments SET account = :to WHERE account = :from")
    suspend fun moveInstallmentAccount(from: String, to: String)
    @Query("UPDATE favorites SET account = CASE WHEN account = :from THEN :to ELSE account END, toAccount = CASE WHEN toAccount = :from THEN :to ELSE toAccount END WHERE account = :from OR toAccount = :from")
    suspend fun moveFavoriteAccount(from: String, to: String)
    @Query("UPDATE schedules SET category = :to || substr(category, length(:from) + 1) WHERE (category = :from OR category LIKE :from || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun moveScheduleCategory(from: String, to: String, income: Boolean)
    @Query("UPDATE installments SET category = :to || substr(category, length(:from) + 1) WHERE :income = 0 AND (category = :from OR category LIKE :from || ' › %')")
    suspend fun moveInstallmentCategory(from: String, to: String, income: Boolean)
    @Query("UPDATE favorites SET category = :to || substr(category, length(:from) + 1) WHERE (category = :from OR category LIKE :from || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun moveFavoriteCategory(from: String, to: String, income: Boolean)

    /** 자산 이름 바꾸기: 자산과 그 이름을 가리키는 모든 곳을 한 트랜잭션으로 */
    @androidx.room.Transaction
    suspend fun renameAsset(asset: AssetEntity, from: String) {
        saveAsset(asset)
        if (from == asset.name) return
        moveAccount(from, asset.name); moveToAccount(from, asset.name); movePayAccount(from, asset.name)
        moveScheduleAccount(from, asset.name); moveInstallmentAccount(from, asset.name); moveFavoriteAccount(from, asset.name)
    }

    /** 자산을 지우며 내역을 다른 자산으로 옮김 (정기지출 · 할부 · 즐겨찾기도). to 가 null 이면 옮기지 않음 */
    @androidx.room.Transaction
    suspend fun deleteAssetMoving(asset: AssetEntity, to: String?) {
        if (to != null) {
            moveAccount(asset.name, to); moveToAccount(asset.name, to)
            moveScheduleAccount(asset.name, to); moveInstallmentAccount(asset.name, to); moveFavoriteAccount(asset.name, to)
        }
        movePayAccount(asset.name, "")
        deleteAsset(asset)
    }

    @Query("UPDATE schedules SET category = :to WHERE (category = :from OR category LIKE :from || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun reassignScheduleCategory(from: String, to: String, income: Boolean)
    @Query("UPDATE installments SET category = :to WHERE :income = 0 AND (category = :from OR category LIKE :from || ' › %')")
    suspend fun reassignInstallmentCategory(from: String, to: String, income: Boolean)
    @Query("UPDATE favorites SET category = :to WHERE (category = :from OR category LIKE :from || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun reassignFavoriteCategory(from: String, to: String, income: Boolean)

    /** 분류 지우기(하위 포함). to 가 있으면 내역 · 정기지출 · 할부 · 즐겨찾기를 그 분류로 옮김 */
    @androidx.room.Transaction
    suspend fun deleteCategoryMoving(cat: CategoryEntity, to: String?) {
        if (to != null) {
            reassignCategory(cat.name, to, cat.income)
            reassignScheduleCategory(cat.name, to, cat.income); reassignInstallmentCategory(cat.name, to, cat.income); reassignFavoriteCategory(cat.name, to, cat.income)
        }
        deleteBudgetsFor(cat.name)
        deleteCategoryTree(cat.name, cat.income)
    }

    /** 분류 이름 바꾸기 (하위 분류 · 내역 · 예산 · 정기지출 · 할부 · 즐겨찾기) 한 트랜잭션 */
    @androidx.room.Transaction
    suspend fun renameCategory(cat: CategoryEntity, from: String, children: List<CategoryEntity>) {
        saveCategory(cat)
        if (from == cat.name) return
        children.forEach { saveCategory(it.copy(name = cat.name + it.name.substring(from.length))) }
        moveCategory(from, cat.name, cat.income)
        moveBudgetCategory(from, cat.name)
        moveScheduleCategory(from, cat.name, cat.income); moveInstallmentCategory(from, cat.name, cat.income); moveFavoriteCategory(from, cat.name, cat.income)
    }

    @Query("SELECT COUNT(*) FROM entries WHERE (category = :name OR category LIKE :name || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun entriesUsingCategory(name: String, income: Boolean): Int

    @Query("UPDATE entries SET category = :to || substr(category, length(:from) + 1) WHERE (category = :from OR category LIKE :from || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun moveCategory(from: String, to: String, income: Boolean)

    @Query("UPDATE budgets SET category = :to || substr(category, length(:from) + 1) WHERE category = :from OR category LIKE :from || ' › %'")
    suspend fun moveBudgetCategory(from: String, to: String)

    @Query("UPDATE entries SET category = :to WHERE (category = :from OR category LIKE :from || ' › %') AND ((:income = 1 AND kind = 1) OR (:income = 0 AND kind = 0))")
    suspend fun reassignCategory(from: String, to: String, income: Boolean)

    @Query("DELETE FROM budgets WHERE category = :name OR category LIKE :name || ' › %'")
    suspend fun deleteBudgetsFor(name: String)

    @Query("DELETE FROM categories WHERE income = :income AND (name = :name OR name LIKE :name || ' › %')")
    suspend fun deleteCategoryTree(name: String, income: Boolean)

    @Query("SELECT * FROM asset_groups ORDER BY position, id")
    fun assetGroups(): Flow<List<AssetGroupEntity>>

    @Query("SELECT * FROM asset_groups")
    suspend fun allAssetGroups(): List<AssetGroupEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAssetGroups(items: List<AssetGroupEntity>)

    // 예산 · 메모
    @Query("SELECT * FROM budgets")
    fun budgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun allBudgets(): List<BudgetEntity>

    @Upsert
    suspend fun saveBudgets(items: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE month = :month AND category = :category")
    suspend fun deleteBudget(month: String, category: String)

    @Query("DELETE FROM budgets WHERE month = :month")
    suspend fun deleteBudgetsOfMonth(month: String)

    @Query("SELECT * FROM notes")
    suspend fun allNotes(): List<NoteEntity>

    @Query("SELECT * FROM notes ORDER BY id DESC")
    fun notes(): Flow<List<NoteEntity>>

    @Upsert
    suspend fun saveNote(n: NoteEntity)

    @Delete
    suspend fun deleteNote(n: NoteEntity)

    // 위젯 · 기록 알림
    @Query("SELECT * FROM entries WHERE date >= :from AND date <= :to")
    suspend fun entriesBetween(from: String, to: String): List<EntryEntity>

    @Query("SELECT COUNT(*) FROM entries WHERE date = :date")
    suspend fun countOn(date: String): Int

    @Query("SELECT COUNT(*) FROM inbox WHERE status = 'pending'")
    suspend fun pendingInboxCount(): Int

    @Insert
    suspend fun insertNotes(items: List<NoteEntity>)

    @Insert
    suspend fun insertEntries(items: List<EntryEntity>)

    // 전체 비우기 (백업 불러오기 전)
    @Query("DELETE FROM entries") suspend fun clearEntries()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM assets") suspend fun clearAssets()
    @Query("DELETE FROM asset_groups") suspend fun clearAssetGroups()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM notes") suspend fun clearNotes()
}
