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

    private fun <T> preferencesFlow(transform: (Preferences) -> T): Flow<T> =
        context.dataStore.data
            .catch { e ->
                Log.e(TAG, "Failed to read DataStore", e)
                emit(emptyPreferences())
            }
            .map(transform)

    val isBlockingEnabled: Flow<Boolean> = preferencesFlow { prefs ->
        prefs[Keys.BLOCKING_ENABLED] ?: true
    }

    val blockingMode: Flow<BlockingAction> = preferencesFlow { prefs ->
        parseBlockingMode(prefs[Keys.BLOCKING_MODE])
    }

    val allowVerifiedCalls: Flow<Boolean> = preferencesFlow { prefs ->
        prefs[Keys.ALLOW_VERIFIED] ?: false
    }

    val allowIdentifiedCalls: Flow<Boolean> = preferencesFlow { prefs ->
        prefs[Keys.ALLOW_IDENTIFIED] ?: false
    }

    val screeningSettings: Flow<ScreeningSettings> = preferencesFlow { prefs ->
        ScreeningSettings(
            isBlockingEnabled = prefs[Keys.BLOCKING_ENABLED] ?: true,
            blockingMode = parseBlockingMode(prefs[Keys.BLOCKING_MODE]),
            allowVerifiedCalls = prefs[Keys.ALLOW_VERIFIED] ?: false,
            allowIdentifiedCalls = prefs[Keys.ALLOW_IDENTIFIED] ?: false
        )
    }

    val onboardingCompleted: Flow<Boolean> = preferencesFlow { prefs ->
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

    private fun parseBlockingMode(raw: String?): BlockingAction {
        val value = raw ?: return BlockingAction.NOTIFY
        return try {
            BlockingAction.valueOf(value)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Unknown blocking mode '$value', defaulting to NOTIFY", e)
            BlockingAction.NOTIFY
        }
    }
}
