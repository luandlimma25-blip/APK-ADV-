package com.example

import android.app.Application
import com.example.data.local.ApkAdvDatabase
import com.example.data.local.ApkAdvRepository
import com.example.data.local.AppPreferences

class ApkAdvApplication : Application() {
    lateinit var repository: ApkAdvRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = ApkAdvDatabase.getInstance(this)
        val prefs = AppPreferences(this)
        repository = ApkAdvRepository(this, database.dao(), prefs)
    }
}
