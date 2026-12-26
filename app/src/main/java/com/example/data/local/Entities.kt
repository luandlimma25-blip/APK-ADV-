package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "operation_records")
data class OperationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val fileName: String,
    val packageName: String,
    val operationType: String,
    val certSha256: String?,
    val certSubject: String?,
    val schemesSummary: String,
    val success: Boolean,
    val errorMessage: String?,
    val technicalSummary: String,
)

@Entity(tableName = "processed_files")
data class ProcessedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val localPath: String,
    val idsigLocalPath: String?,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val fileSizeBytes: Long,
    val certSha256: String,
    val schemesSummary: String,
    val isSplit: Boolean,
    val signingMode: String,
    val verified: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Stores metadata about imported/generated keystores.
 * SECURITY: Passwords are NEVER persisted in Room or SharedPreferences/DataStore.
 */
@Entity(tableName = "saved_keystores")
data class SavedKeystoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val localPath: String,
    val keystoreType: String,
    val aliasSummary: String,
    val certSha256: String?,
    val subjectDn: String?,
    val addedAtMillis: Long = System.currentTimeMillis(),
)
