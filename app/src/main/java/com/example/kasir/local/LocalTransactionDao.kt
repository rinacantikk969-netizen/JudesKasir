package com.example.kasir.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalTransactionDao {
    @Query("SELECT * FROM local_transactions ORDER BY createdAtMs DESC, id DESC")
    fun observeAll(): Flow<List<LocalTransactionEntity>>

    @Query("SELECT * FROM local_transactions WHERE dateIso = :dateIso ORDER BY createdAtMs DESC, id DESC")
    fun observeByDate(dateIso: String): Flow<List<LocalTransactionEntity>>

    @Query("SELECT orderCode FROM local_transactions WHERE dateIso = :dateIso")
    suspend fun getOrderCodesByDate(dateIso: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LocalTransactionEntity): Long

    @Query("UPDATE local_transactions SET syncStatus = :status, syncedAtMs = :syncedAtMs WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, status: String, syncedAtMs: Long?)

    @Query("UPDATE local_transactions SET syncStatus = :syncedStatus, syncedAtMs = :syncedAtMs WHERE syncStatus = :pendingStatus")
    suspend fun markAllPendingSynced(
        pendingStatus: String = TransactionSyncStatus.PENDING_SYNC.name,
        syncedStatus: String = TransactionSyncStatus.SYNCED.name,
        syncedAtMs: Long
    ): Int

    @Query("DELETE FROM local_transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM local_transactions WHERE syncStatus = :syncedStatus")
    suspend fun deleteAllSynced(syncedStatus: String = TransactionSyncStatus.SYNCED.name): Int

    // Local quick-pick menu items authored by cashier
    @Query("SELECT * FROM local_menu_items ORDER BY updatedAtMs DESC, name ASC")
    fun observeMenuItems(): Flow<List<LocalMenuItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMenuItem(item: LocalMenuItemEntity): Long

    @Query("DELETE FROM local_menu_items WHERE id = :id")
    suspend fun deleteMenuItemById(id: Long)
}
