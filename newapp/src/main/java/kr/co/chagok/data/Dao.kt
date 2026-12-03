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

    @Query("SELECT * FROM notes")
    suspend fun allNotes(): List<NoteEntity>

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
