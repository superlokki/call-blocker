package com.example.callblocker.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class ScreeningSettings(
    val isBlockingEnabled: Boolean = true,
    val blockingMode: BlockingAction = BlockingAction.NOTIFY,
    val allowVerifiedCalls: Boolean = false,
    val allowIdentifiedCalls: Boolean = false
)

class SettingsRepository(private val context: Context) {

    companion object {
        private const val TAG = "CallBlocker"
    }

    private object Keys {
        val BLOCKING_ENABLED = booleanPreferencesKey("blocking_enabled")
        val BLOCKING_MODE = stringPreferencesKey("blocking_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ALLOW_VERIFIED = booleanPreferencesKey("allow_verified_calls")
        val ALLOW_IDENTIFIED = booleanPreferencesKey("allow_identified_calls")
    }

    val isBlockingEnabled: Flow<Boolean> = context.dataStore.data
        .catch { e ->
            Log.e(TAG, "Failed to read DataStore", e)
            emit(emptyPreferences())
        }
        .map { prefs ->
            prefs[Keys.BLOCKING_ENABLED] ?: true
        }

    val blockingMode: Flow<BlockingAction> = context.dataStore.data
        .catch { e ->
            Log.e(TAG, "Failed to read DataStore", e)
            emit(emptyPreferences())
        }
        .map { prefs ->
            val raw = prefs[Keys.BLOCKING_MODE] ?: BlockingAction.NOTIFY.name
            try {
                BlockingAction.valueOf(raw)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Unknown blocking mode '$raw', defaulting to NOTIFY", e)
                BlockingAction.NOTIFY
            }
        }

    val allowVerifiedCalls: Flow<Boolean> = context.dataStore.data
        .catch { e ->
            Log.e(TAG, "Failed to read DataStore", e)
            emit(emptyPreferences())
        }
        .map { prefs ->
            prefs[Keys.ALLOW_VERIFIED] ?: false
        }

    val allowIdentifiedCalls: Flow<Boolean> = context.dataStore.data
        .catch { e ->
            Log.e(TAG, "Failed to read DataStore", e)
            emit(emptyPreferences())
        }
        .map { prefs ->
            prefs[Keys.ALLOW_IDENTIFIED] ?: false
        }

    val screeningSettings: Flow<ScreeningSettings> = context.dataStore.data
        .catch { e ->
            Log.e(TAG, "Failed to read DataStore", e)
            emit(emptyPreferences())
        }
        .map { prefs ->
            val modeRaw = prefs[Keys.BLOCKING_MODE] ?: BlockingAction.NOTIFY.name
            val mode = try {
                BlockingAction.valueOf(modeRaw)
            } catch (_: IllegalArgumentException) {
                BlockingAction.NOTIFY
            }
            ScreeningSettings(
                isBlockingEnabled = prefs[Keys.BLOCKING_ENABLED] ?: true,
                blockingMode = mode,
                allowVerifiedCalls = prefs[Keys.ALLOW_VERIFIED] ?: false,
                allowIdentifiedCalls = prefs[Keys.ALLOW_IDENTIFIED] ?: false
            )
        }

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data
        .catch { e ->
            Log.e(TAG, "Failed to read DataStore", e)
            emit(emptyPreferences())
        }
        .map { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] ?: false
        }

    suspend fun setOnboardingCompleted() {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun setBlockingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLOCKING_ENABLED] = enabled }
    }

    suspend fun setBlockingMode(mode: BlockingAction) {
        context.dataStore.edit { it[Keys.BLOCKING_MODE] = mode.name }
    }

    suspend fun setAllowVerifiedCalls(allowed: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_VERIFIED] = allowed }
    }

    suspend fun setAllowIdentifiedCalls(allowed: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_IDENTIFIED] = allowed }
    }
}
