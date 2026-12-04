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
    /** 올린 것 지우기. 올리는 동안 다시 바뀐 것(at 이 더 큼)은 남김 */
    @Query("DELETE FROM sync_outbox WHERE collection = :collection AND docId = :docId AND at <= :at") suspend fun outboxDone(collection: String, docId: String, at: Long)
    @Query("DELETE FROM sync_outbox") suspend fun clearOutbox()
    @Query("INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) SELECT 'schedules', uid, 0, :at FROM schedules") suspend fun queueAllSchedules(at: Long)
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
