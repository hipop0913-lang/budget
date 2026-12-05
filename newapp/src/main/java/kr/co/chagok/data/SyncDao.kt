package kr.co.chagok.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** 가족 가계부 동기화에서만 쓰는 조회 (전역 id · 이름으로 찾기). 표 구조는 그대로 */
@Dao
interface SyncDao {
    @Query("SELECT * FROM entries WHERE uid = :uid") suspend fun entry(uid: String): EntryEntity?
    @Query("SELECT * FROM categories WHERE uid = :uid") suspend fun category(uid: String): CategoryEntity?
    @Query("SELECT * FROM categories WHERE income = :income AND name = :name") suspend fun categoryByName(income: Boolean, name: String): CategoryEntity?
    @Query("SELECT * FROM asset_groups WHERE uid = :uid") suspend fun group(uid: String): AssetGroupEntity?
    @Query("SELECT * FROM asset_groups WHERE name = :name") suspend fun groupByName(name: String): AssetGroupEntity?
    @Query("SELECT * FROM assets WHERE uid = :uid") suspend fun asset(uid: String): AssetEntity?
    @Query("SELECT * FROM assets WHERE name = :name") suspend fun assetByName(name: String): AssetEntity?
    @Query("SELECT * FROM schedules WHERE uid = :uid") suspend fun schedule(uid: String): ScheduleEntity?
    @Query("SELECT * FROM installments WHERE uid = :uid") suspend fun installment(uid: String): InstallmentEntity?
    @Query("SELECT * FROM favorites WHERE uid = :uid") suspend fun favorite(uid: String): FavoriteEntity?
    @Query("SELECT * FROM notes WHERE uid = :uid") suspend fun note(uid: String): NoteEntity?

    @Query("SELECT uid FROM entries WHERE id = :id") suspend fun entryUid(id: Long): String?
    @Query("SELECT id FROM entries WHERE uid = :uid") suspend fun entryId(uid: String): Long?

    @Query("SELECT * FROM schedule_runs WHERE scheduleId = :scheduleId AND date = :date") suspend fun run(scheduleId: Long, date: String): ScheduleRunEntity?
    @Query("DELETE FROM schedule_runs WHERE scheduleId = :scheduleId AND date = :date") suspend fun deleteRun(scheduleId: Long, date: String)
    @Query("SELECT * FROM installment_parts WHERE installmentId = :installmentId AND number = :number") suspend fun part(installmentId: Long, number: Int): InstallmentPartEntity?
    @Query("DELETE FROM installment_parts WHERE installmentId = :installmentId AND number = :number") suspend fun deletePart(installmentId: Long, number: Int)
    @Query("SELECT * FROM budgets WHERE month = :month AND category = :category") suspend fun budget(month: String, category: String): BudgetEntity?

    @Upsert suspend fun saveGroup(g: AssetGroupEntity)
    @Upsert suspend fun savePart(p: InstallmentPartEntity)
    @Upsert suspend fun saveRun(r: ScheduleRunEntity)
    @Upsert suspend fun saveBudget(b: BudgetEntity)

    @Query("DELETE FROM entries WHERE uid = :uid") suspend fun deleteEntry(uid: String)
    @Query("DELETE FROM categories WHERE uid = :uid") suspend fun deleteCategory(uid: String)
    @Query("DELETE FROM asset_groups WHERE uid = :uid") suspend fun deleteGroup(uid: String)
    @Query("DELETE FROM assets WHERE uid = :uid") suspend fun deleteAsset(uid: String)
    @Query("DELETE FROM favorites WHERE uid = :uid") suspend fun deleteFavorite(uid: String)
    @Query("DELETE FROM notes WHERE uid = :uid") suspend fun deleteNote(uid: String)

    /** 올린 내역에 쓴 사람 · 고친 사람 적기 (가족 연결 전에 쓴 내역은 올린 사람이 쓴 사람) */
    @Query("UPDATE entries SET createdBy = CASE WHEN createdBy = '' THEN :me ELSE createdBy END, updatedBy = :me WHERE uid = :uid")
    suspend fun markEntryAuthor(uid: String, me: String)

    @Query("SELECT COUNT(*) FROM entries") suspend fun entryCount(): Int

    @Query("INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) VALUES (:collection, :docId, :deleted, :at)")
    suspend fun queue(collection: String, docId: String, deleted: Boolean, at: Long)
}
