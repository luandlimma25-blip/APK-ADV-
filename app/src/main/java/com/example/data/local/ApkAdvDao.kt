package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ApkAdvDao {

    @Query("SELECT * FROM operation_records ORDER BY timestampMillis DESC")
    fun observeHistory(): Flow<List<OperationRecordEntity>>

    @Query("SELECT COUNT(*) FROM operation_records WHERE operationType IN ('ANALYZE_APK', 'ANALYZE_SPLIT', 'ANALYZE_INSTALLED')")
    fun observeAnalyzedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM operation_records WHERE operationType IN ('SIGN_ORIGINAL', 'SIGN_CUSTOM') AND success = 1")
    fun observeSignedCount(): Flow<Int>

    @Query("SELECT errorMessage FROM operation_records WHERE success = 0 AND errorMessage IS NOT NULL ORDER BY timestampMillis DESC LIMIT 1")
    suspend fun getLastErrorMessage(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOperation(record: OperationRecordEntity): Long

    @Query("DELETE FROM operation_records WHERE id = :id")
    suspend fun deleteOperation(id: Long)

    @Query("DELETE FROM operation_records")
    suspend fun clearHistory()

    @Query("SELECT * FROM processed_files ORDER BY createdAtMillis DESC")
    fun observeProcessedFiles(): Flow<List<ProcessedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProcessedFile(file: ProcessedFileEntity): Long

    @Query("DELETE FROM processed_files WHERE id = :id")
    suspend fun deleteProcessedFile(id: Long)

    @Query("SELECT * FROM saved_keystores ORDER BY addedAtMillis DESC")
    fun observeSavedKeystores(): Flow<List<SavedKeystoreEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeystore(entity: SavedKeystoreEntity): Long

    @Query("DELETE FROM saved_keystores WHERE id = :id")
    suspend fun deleteKeystore(id: Long)
}
