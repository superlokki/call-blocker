package com.example.callblocker.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal val Context.dataStore : DataStore<Preferences> by preferencesDataStore(name = "settings")

data class ScreeningSettings(
    val isBlockingEnabled : Boolean = true ,
    val blockingMode : BlockingAction = BlockingAction.NOTIFY ,
    val allowVerifiedCalls : Boolean = false ,
    val filterMode : FilterMode = FilterMode.ALL_UNKNOWN
)

class SettingsRepository(private val context : Context) {

    companion object {
        private const val TAG = "CallBlocker"
    }

    private object Keys {
        val BLOCKING_ENABLED = booleanPreferencesKey("blocking_enabled")
        val BLOCKING_MODE = stringPreferencesKey("blocking_mode")
        val FILTER_MODE = stringPreferencesKey("filter_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ALLOW_VERIFIED = booleanPreferencesKey("allow_verified_calls")
        val ARCEP_LAST_SYNC_MILLIS = longPreferencesKey("arcep_last_sync_millis")
    }

    /**
     * Creates a Flow that reads from DataStore and maps to [T].
     * On DataStore errors, emits [errorDefault] instead of crashing — this is the
     * fail-safe path where [errorDefault] should be the safest value for the setting.
     */
    private fun <T> preferencesFlow(errorDefault : T , transform : (Preferences) -> T) : Flow<T> =
        context.dataStore.data
            .map(transform)
            .catch { e ->
                Log.e(TAG , "Failed to read DataStore" , e)
                emit(errorDefault)
            }

    // Single-pass mapping: one DataStore read → one ScreeningSettings emission.
    // Fail-open error default: blocking disabled so calls are never blocked on DataStore failure.
    val screeningSettings : Flow<ScreeningSettings> =
        preferencesFlow(ScreeningSettings(isBlockingEnabled = false)) { prefs ->
            ScreeningSettings(
                isBlockingEnabled = prefs[Keys.BLOCKING_ENABLED] ?: true ,
                blockingMode = BlockingAction.parseOrDefault(prefs[Keys.BLOCKING_MODE]) ,
                allowVerifiedCalls = prefs[Keys.ALLOW_VERIFIED] ?: false ,
                filterMode = FilterMode.parseOrDefault(prefs[Keys.FILTER_MODE])
            )
        }

    val onboardingCompleted : Flow<Boolean> = preferencesFlow(false) { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val arcepLastSyncMillis : Flow<Long?> = preferencesFlow(null) { prefs ->
        prefs[Keys.ARCEP_LAST_SYNC_MILLIS]
    }

    suspend fun setOnboardingCompleted() : Unit = updatePreference {
        this[Keys.ONBOARDING_COMPLETED] = true
    }

    suspend fun setBlockingEnabled(enabled : Boolean) : Unit = updatePreference {
        this[Keys.BLOCKING_ENABLED] = enabled
    }

    suspend fun setBlockingMode(mode : BlockingAction) : Unit = updatePreference {
        this[Keys.BLOCKING_MODE] = mode.name
    }

    suspend fun setFilterMode(mode : FilterMode) : Unit = updatePreference {
        this[Keys.FILTER_MODE] = mode.name
    }

    suspend fun setAllowVerifiedCalls(allowed : Boolean) : Unit = updatePreference {
        this[Keys.ALLOW_VERIFIED] = allowed
    }

    suspend fun setArcepLastSyncMillis(timestampMillis : Long) : Unit = updatePreference {
        this[Keys.ARCEP_LAST_SYNC_MILLIS] = timestampMillis
    }

    private suspend fun updatePreference(update : MutablePreferences.() -> Unit) {
        context.dataStore.edit(update)
    }
}
