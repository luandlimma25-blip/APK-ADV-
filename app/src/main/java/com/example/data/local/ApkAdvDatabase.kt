package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        OperationRecordEntity::class,
        ProcessedFileEntity::class,
        SavedKeystoreEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ApkAdvDatabase : RoomDatabase() {
    abstract fun dao(): ApkAdvDao

    companion object {
        @Volatile
        private var INSTANCE: ApkAdvDatabase? = null

        fun getInstance(context: Context): ApkAdvDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApkAdvDatabase::class.java,
                    "apk_adv_local.db",
                ).build().also { INSTANCE = it }
            }
    }
}
