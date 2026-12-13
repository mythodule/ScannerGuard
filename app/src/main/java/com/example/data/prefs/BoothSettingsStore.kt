package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ConnectionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.boothDataStore: DataStore<Preferences> by preferencesDataStore(name = "sampleguard_prefs")

data class BoothSettings(
    val cooldownMinutes: Int = 60,
    val boothName: String = "Main Booth · Phone 1",
    val logBlockedAttempts: Boolean = true,
    val soundEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val autoResetSeconds: Int = 0,
    val darkTheme: Boolean = true,
    val spreadsheetId: String = "",
    val spreadsheetTitle: String = "",
    val sheetTabName: String = "Scans",
    val appsScriptUrl: String = "",
    val connectedUserEmail: String = "",
    val connectionMode: ConnectionMode = ConnectionMode.LOCAL_ONLY
) {
    val isSheetConnected: Boolean
        get() = when (connectionMode) {
            ConnectionMode.GOOGLE_OAUTH_SHEET -> spreadsheetId.isNotBlank()
            ConnectionMode.APPS_SCRIPT_BRIDGE -> appsScriptUrl.isNotBlank()
            ConnectionMode.LOCAL_ONLY -> false
        }
}

class BoothSettingsStore(private val context: Context) {

    private object Keys {
        val COOLDOWN_MINUTES = intPreferencesKey("cooldown_minutes")
        val BOOTH_NAME = stringPreferencesKey("booth_name")
        val LOG_BLOCKED = booleanPreferencesKey("log_blocked")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val AUTO_RESET_SECONDS = intPreferencesKey("auto_reset_seconds")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val SPREADSHEET_ID = stringPreferencesKey("spreadsheet_id")
        val SPREADSHEET_TITLE = stringPreferencesKey("spreadsheet_title")
        val SHEET_TAB_NAME = stringPreferencesKey("sheet_tab_name")
        val APPS_SCRIPT_URL = stringPreferencesKey("apps_script_url")
        val CONNECTED_EMAIL = stringPreferencesKey("connected_email")
        val CONNECTION_MODE = stringPreferencesKey("connection_mode")
    }

    val settingsFlow: Flow<BoothSettings> = context.boothDataStore.data.map { prefs ->
        val modeRaw = prefs[Keys.CONNECTION_MODE] ?: ConnectionMode.LOCAL_ONLY.name
        val mode = runCatching { ConnectionMode.valueOf(modeRaw) }.getOrDefault(ConnectionMode.LOCAL_ONLY)
        BoothSettings(
            cooldownMinutes = prefs[Keys.COOLDOWN_MINUTES] ?: 60,
            boothName = prefs[Keys.BOOTH_NAME] ?: "Main Booth · Phone 1",
            logBlockedAttempts = prefs[Keys.LOG_BLOCKED] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            autoResetSeconds = prefs[Keys.AUTO_RESET_SECONDS] ?: 0,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            spreadsheetId = prefs[Keys.SPREADSHEET_ID] ?: "",
            spreadsheetTitle = prefs[Keys.SPREADSHEET_TITLE] ?: "",
            sheetTabName = prefs[Keys.SHEET_TAB_NAME] ?: "Scans",
            appsScriptUrl = prefs[Keys.APPS_SCRIPT_URL] ?: "",
            connectedUserEmail = prefs[Keys.CONNECTED_EMAIL] ?: "",
            connectionMode = mode
        )
    }

    suspend fun updateCooldownMinutes(minutes: Int) {
        context.boothDataStore.edit { it[Keys.COOLDOWN_MINUTES] = minutes.coerceIn(1, 10_080) }
    }

    suspend fun updateBoothName(name: String) {
        context.boothDataStore.edit { it[Keys.BOOTH_NAME] = name.ifBlank { "Main Booth" } }
    }

    suspend fun updateLogBlockedAttempts(enabled: Boolean) {
        context.boothDataStore.edit { it[Keys.LOG_BLOCKED] = enabled }
    }

    suspend fun updateSoundEnabled(enabled: Boolean) {
        context.boothDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun updateHapticEnabled(enabled: Boolean) {
        context.boothDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun updateAutoResetSeconds(seconds: Int) {
        context.boothDataStore.edit { it[Keys.AUTO_RESET_SECONDS] = seconds.coerceIn(0, 15) }
    }

    suspend fun updateDarkTheme(dark: Boolean) {
        context.boothDataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun setGoogleOAuthSheet(
        spreadsheetId: String,
        spreadsheetTitle: String,
        sheetTabName: String = "Scans",
        userEmail: String? = null
    ) {
        context.boothDataStore.edit {
            it[Keys.SPREADSHEET_ID] = spreadsheetId
            it[Keys.SPREADSHEET_TITLE] = spreadsheetTitle
            it[Keys.SHEET_TAB_NAME] = sheetTabName.ifBlank { "Scans" }
            if (!userEmail.isNullOrBlank()) {
                it[Keys.CONNECTED_EMAIL] = userEmail
            }
            it[Keys.CONNECTION_MODE] = ConnectionMode.GOOGLE_OAUTH_SHEET.name
        }
    }

    suspend fun setAppsScriptBridge(url: String, label: String = "Booth Bridge Sheet") {
        context.boothDataStore.edit {
            it[Keys.APPS_SCRIPT_URL] = url.trim()
            it[Keys.SPREADSHEET_TITLE] = label
            it[Keys.CONNECTION_MODE] = ConnectionMode.APPS_SCRIPT_BRIDGE.name
        }
    }

    suspend fun setConnectedUserEmail(email: String) {
        context.boothDataStore.edit { it[Keys.CONNECTED_EMAIL] = email }
    }

    suspend fun disconnectSheet() {
        context.boothDataStore.edit {
            it[Keys.CONNECTION_MODE] = ConnectionMode.LOCAL_ONLY.name
            it[Keys.SPREADSHEET_ID] = ""
            it[Keys.SPREADSHEET_TITLE] = ""
            it[Keys.APPS_SCRIPT_URL] = ""
        }
    }
}
