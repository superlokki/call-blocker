package com.example.callblocker.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import com.example.callblocker.service.CallLogHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CallBlocker"
        private const val RETENTION_DAYS = 90L
    }

    private val app = application
    private val settings = SettingsRepository(application)
    private val dao = AppDatabase.getInstance(application).blockedCallDao()

    init {
        viewModelScope.launch {
            try {
                val cutoff = System.currentTimeMillis() - RETENTION_DAYS * 24 * 60 * 60 * 1000
                dao.deleteOlderThan(cutoff)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to cleanup old entries", e)
            }
        }
    }

    private val _errorEvent = MutableSharedFlow<String>()
    val errorEvent = _errorEvent.asSharedFlow()

    val onboardingCompleted = settings.onboardingCompleted.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), null
    )

    val isBlockingEnabled = settings.isBlockingEnabled.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    val blockingMode = settings.blockingMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), BlockingAction.NOTIFY
    )

    val allowVerifiedCalls = settings.allowVerifiedCalls.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )

    val allowIdentifiedCalls = settings.allowIdentifiedCalls.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )

    val blockedCalls: StateFlow<List<BlockedCall>> = dao.getAll().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val blockedCount = dao.getCount().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0
    )

    fun setBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                settings.setBlockingEnabled(enabled)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save blocking enabled setting", e)
                _errorEvent.emit(app.getString(R.string.error_save))
            }
        }
    }

    fun setBlockingMode(mode: BlockingAction) {
        viewModelScope.launch {
            try {
                settings.setBlockingMode(mode)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save blocking mode", e)
                _errorEvent.emit(app.getString(R.string.error_save))
            }
        }
    }

    fun setAllowVerifiedCalls(allowed: Boolean) {
        viewModelScope.launch {
            try {
                settings.setAllowVerifiedCalls(allowed)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save allow verified calls setting", e)
                _errorEvent.emit(app.getString(R.string.error_save))
            }
        }
    }

    fun setAllowIdentifiedCalls(allowed: Boolean) {
        viewModelScope.launch {
            try {
                settings.setAllowIdentifiedCalls(allowed)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save allow identified calls setting", e)
                _errorEvent.emit(app.getString(R.string.error_save))
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            try {
                settings.setOnboardingCompleted()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save onboarding state", e)
                _errorEvent.emit(app.getString(R.string.error_save))
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                val numbers = dao.getAllNumbers()
                CallLogHelper.deleteNumbers(app, numbers)
                dao.deleteAll()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear history", e)
                _errorEvent.emit(app.getString(R.string.error_clear))
            }
        }
    }
}
