package com.example.fitnessgo.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_state WHERE id = 1")
    fun observeState(): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE id = 1")
    suspend fun getState(): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: SyncStateEntity)

    @Query("SELECT * FROM sync_record WHERE `key` = :key")
    suspend fun getRecord(key: String): SyncRecordEntity?

    @Query("SELECT * FROM sync_record")
    suspend fun getRecords(): List<SyncRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: SyncRecordEntity)

    @Query("SELECT COUNT(*) FROM sync_record WHERE dirty = 1")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_record WHERE dirty = 1")
    suspend fun pendingCount(): Int

    @Query("DELETE FROM sync_record")
    suspend fun deleteRecords()
}
