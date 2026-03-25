package com.example.callblocker.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
import com.example.callblocker.service.CallLogHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.days

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CallBlocker"
        // Prune blocked call records older than 90 days on startup to keep the database manageable
        private const val RETENTION_DAYS = 90L
    }

    private val app: Application get() = getApplication()
    private val settings = SettingsRepository(application)
    private val dao = AppDatabase.getInstance(application).blockedCallDao()
    private val sharing = SharingStarted.WhileSubscribed(5000)
    private val defaults = ScreeningSettings()

    init {
        viewModelScope.launch {
            try {
                val cutoff = System.currentTimeMillis() - RETENTION_DAYS.days.inWholeMilliseconds
                dao.deleteOlderThan(cutoff)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to cleanup old entries", e)
            }
        }
    }

    private val _errorEvent = MutableSharedFlow<String>()
    val errorEvent = _errorEvent.asSharedFlow()

    val onboardingCompleted = settings.onboardingCompleted.stateIn(
        viewModelScope, sharing, false
    )

    private val screeningSettings = settings.screeningSettings.stateIn(
        viewModelScope, sharing, defaults
    )

    val isBlockingEnabled = screeningSettings.map { it.isBlockingEnabled }
        .stateIn(viewModelScope, sharing, defaults.isBlockingEnabled)

    val blockingMode = screeningSettings.map { it.blockingMode }
        .stateIn(viewModelScope, sharing, defaults.blockingMode)

    val allowVerifiedCalls = screeningSettings.map { it.allowVerifiedCalls }
        .stateIn(viewModelScope, sharing, defaults.allowVerifiedCalls)

    val allowIdentifiedCalls = screeningSettings.map { it.allowIdentifiedCalls }
        .stateIn(viewModelScope, sharing, defaults.allowIdentifiedCalls)

    val blockedCalls: StateFlow<List<BlockedCall>> = dao.getAll()
        .catch { e ->
            Log.e(TAG, "Failed to observe blocked calls", e)
            _errorEvent.emit(app.getString(R.string.error_database))
            emit(emptyList())
        }
        .stateIn(viewModelScope, sharing, emptyList())

    val blockedCount = dao.getCount()
        .catch { e ->
            Log.e(TAG, "Failed to observe blocked count", e)
            _errorEvent.emit(app.getString(R.string.error_database))
            emit(0)
        }
        .stateIn(viewModelScope, sharing, 0)

    fun setBlockingEnabled(enabled: Boolean) = launchSetting {
        settings.setBlockingEnabled(enabled)
    }

    fun setBlockingMode(mode: BlockingAction) = launchSetting {
        settings.setBlockingMode(mode)
    }

    fun setAllowVerifiedCalls(allowed: Boolean) = launchSetting {
        settings.setAllowVerifiedCalls(allowed)
    }

    fun setAllowIdentifiedCalls(allowed: Boolean) = launchSetting {
        settings.setAllowIdentifiedCalls(allowed)
    }

    fun completeOnboarding() = launchSetting {
        settings.setOnboardingCompleted()
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                // Fetch numbers while they still exist in DB, then delete
                val numbers = dao.getAllNumbers()
                dao.deleteAll()
                // Best-effort cleanup of system call log (irreversible, so done after DB clear)
                try {
                    withContext(Dispatchers.IO) {
                        CallLogHelper.deleteNumbers(app, numbers)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "System call log cleanup failed (non-critical)", e)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear history", e)
                _errorEvent.emit(app.getString(R.string.error_clear))
            }
        }
    }

    fun reportError(message: String) {
        viewModelScope.launch {
            _errorEvent.emit(message)
        }
    }

    private fun launchSetting(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save setting", e)
                _errorEvent.emit(app.getString(R.string.error_save))
            }
        }
    }
}
