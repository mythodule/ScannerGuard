package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanRecordDao {
    @Query("SELECT * FROM scan_records ORDER BY timestampMs DESC")
    fun observeAllScans(): Flow<List<ScanRecordEntity>>

    @Query("SELECT * FROM scan_records ORDER BY timestampMs DESC")
    suspend fun getAllScansOnce(): List<ScanRecordEntity>

    @Query("SELECT * FROM scan_records WHERE membershipId = :membershipId ORDER BY timestampMs DESC")
    suspend fun getScansForMember(membershipId: String): List<ScanRecordEntity>

    @Query("SELECT * FROM scan_records WHERE syncedToSheet = 0 ORDER BY timestampMs ASC")
    suspend fun getUnsyncedScans(): List<ScanRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: ScanRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<ScanRecordEntity>)

    @Query("UPDATE scan_records SET syncedToSheet = 1 WHERE scanId = :scanId")
    suspend fun markSynced(scanId: String)

    @Query("DELETE FROM scan_records")
    suspend fun clearAll()
}
