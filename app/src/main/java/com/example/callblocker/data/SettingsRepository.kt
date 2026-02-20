package com.example.callblocker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BLOCKING_ENABLED = booleanPreferencesKey("blocking_enabled")
        val BLOCKING_MODE = stringPreferencesKey("blocking_mode")
    }

    val isBlockingEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.BLOCKING_ENABLED] ?: true
    }

    val blockingMode: Flow<BlockingAction> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.BLOCKING_MODE] ?: BlockingAction.NOTIFY.name
        try { BlockingAction.valueOf(raw) } catch (_: Exception) { BlockingAction.NOTIFY }
    }

    suspend fun setBlockingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLOCKING_ENABLED] = enabled }
    }

    suspend fun setBlockingMode(mode: BlockingAction) {
        context.dataStore.edit { it[Keys.BLOCKING_MODE] = mode.name }
    }
}
