package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apkAdvDataStore by preferencesDataStore(name = "apk_adv_prefs")

data class UserSettings(
    val theme: ThemePreference = ThemePreference.DARK,
    val defaultV1: Boolean = true,
    val defaultV2: Boolean = true,
    val defaultV3: Boolean = true,
    val defaultV4: Boolean = false,
    val autoCleanTempFiles: Boolean = true,
    val showSystemApps: Boolean = false,
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DEFAULT_V1 = booleanPreferencesKey("default_v1")
        val DEFAULT_V2 = booleanPreferencesKey("default_v2")
        val DEFAULT_V3 = booleanPreferencesKey("default_v3")
        val DEFAULT_V4 = booleanPreferencesKey("default_v4")
        val AUTO_CLEAN = booleanPreferencesKey("auto_clean_temp")
        val SHOW_SYSTEM = booleanPreferencesKey("show_system_apps")
    }

    val settingsFlow: Flow<UserSettings> = context.apkAdvDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME] ?: ThemePreference.DARK.name
        val theme = runCatching { ThemePreference.valueOf(themeName) }.getOrDefault(ThemePreference.DARK)
        UserSettings(
            theme = theme,
            defaultV1 = prefs[Keys.DEFAULT_V1] ?: true,
            defaultV2 = prefs[Keys.DEFAULT_V2] ?: true,
            defaultV3 = prefs[Keys.DEFAULT_V3] ?: true,
            defaultV4 = prefs[Keys.DEFAULT_V4] ?: false,
            autoCleanTempFiles = prefs[Keys.AUTO_CLEAN] ?: true,
            showSystemApps = prefs[Keys.SHOW_SYSTEM] ?: false,
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.apkAdvDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setDefaultSchemes(v1: Boolean, v2: Boolean, v3: Boolean, v4: Boolean) {
        context.apkAdvDataStore.edit {
            it[Keys.DEFAULT_V1] = v1
            it[Keys.DEFAULT_V2] = v2
            it[Keys.DEFAULT_V3] = v3
            it[Keys.DEFAULT_V4] = v4
        }
    }

    suspend fun setAutoCleanTemp(enabled: Boolean) {
        context.apkAdvDataStore.edit { it[Keys.AUTO_CLEAN] = enabled }
    }

    suspend fun setShowSystemApps(enabled: Boolean) {
        context.apkAdvDataStore.edit { it[Keys.SHOW_SYSTEM] = enabled }
    }
}
