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
