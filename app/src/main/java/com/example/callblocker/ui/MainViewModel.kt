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
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.days

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CallBlocker"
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
    val errorEvent: SharedFlow<String> = _errorEvent.asSharedFlow()

    val onboardingCompleted: StateFlow<Boolean> = settings.onboardingCompleted.stateIn(
        viewModelScope, sharing, false
    )

    val screeningSettings: StateFlow<ScreeningSettings> = settings.screeningSettings.stateIn(
        viewModelScope, sharing, defaults
    )

    val blockedCalls: StateFlow<List<BlockedCall>> = dao.getAll()
        .catch { e ->
            Log.e(TAG, "Failed to observe blocked calls", e)
            _errorEvent.emit(app.getString(R.string.error_database))
            emit(emptyList())
        }
        .stateIn(viewModelScope, sharing, emptyList())

    val blockedCount: StateFlow<Int> = dao.getCount()
        .catch { e ->
            Log.e(TAG, "Failed to observe blocked count", e)
            _errorEvent.emit(app.getString(R.string.error_database))
            emit(0)
        }
        .stateIn(viewModelScope, sharing, 0)

    fun setBlockingEnabled(enabled: Boolean): Unit = launchSetting {
        settings.setBlockingEnabled(enabled)
    }

    fun setBlockingMode(mode: BlockingAction): Unit = launchSetting {
        settings.setBlockingMode(mode)
    }

    fun setAllowVerifiedCalls(allowed: Boolean): Unit = launchSetting {
        settings.setAllowVerifiedCalls(allowed)
    }

    fun setAllowIdentifiedCalls(allowed: Boolean): Unit = launchSetting {
        settings.setAllowIdentifiedCalls(allowed)
    }

    fun completeOnboarding(): Unit = launchSetting {
        settings.setOnboardingCompleted()
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                val numbers = dao.getAllNumbers()
                dao.deleteAll()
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
