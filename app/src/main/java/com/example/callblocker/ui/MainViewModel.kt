package com.example.callblocker.ui

import android.app.Application
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.ArcepRepository
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.FilterMode
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
import com.example.callblocker.service.CallLogHelper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.days

class MainViewModel @JvmOverloads constructor(
    application : Application ,
    private val ioDispatcher : CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "CallBlocker"
        private const val RETENTION_DAYS = 90L
    }

    private val app : Application get() = getApplication()
    private val settings = SettingsRepository(application)
    private val database = AppDatabase.getInstance(application)
    private val dao = database.blockedCallDao()
    private val arcepRepository = ArcepRepository(
        dao = database.arcepRangeDao() ,
        settings = settings ,
        ioDispatcher = ioDispatcher
    )
    private val sharing = SharingStarted.WhileSubscribed(5000)
    private val defaults = ScreeningSettings()

    init {
        viewModelScope.launch {
            try {
                val cutoff = System.currentTimeMillis() - RETENTION_DAYS.days.inWholeMilliseconds
                dao.deleteOlderThan(cutoff)
            } catch (e : Exception) {
                Log.e(TAG , "Failed to clean up old entries" , e)
            }
        }
    }

    private val _errorEvent = MutableSharedFlow<String>()
    val errorEvent : SharedFlow<String> = _errorEvent.asSharedFlow()

    private val _statusEvent = MutableSharedFlow<String>()
    val statusEvent : SharedFlow<String> = _statusEvent.asSharedFlow()

    private val _isSyncingArcep = MutableStateFlow(false)
    val isSyncingArcep : StateFlow<Boolean> = _isSyncingArcep.asStateFlow()

    val onboardingCompleted : StateFlow<Boolean> = settings.onboardingCompleted.stateIn(
        viewModelScope , sharing , false
    )

    val screeningSettings : StateFlow<ScreeningSettings> = settings.screeningSettings.stateIn(
        viewModelScope , sharing , defaults
    )

    val arcepLastSyncMillis : StateFlow<Long?> = settings.arcepLastSyncMillis.stateIn(
        viewModelScope , sharing , null
    )

    val arcepSyncedCount : StateFlow<Int> = observeDatabaseState(
        source = arcepRepository.syncedRangeCount ,
        initialValue = 0 ,
        logMessage = "Failed to observe ARCEP range count"
    )

    val blockedCalls : StateFlow<List<BlockedCall>> = observeDatabaseState(
        source = dao.getAll() ,
        initialValue = emptyList() ,
        logMessage = "Failed to observe blocked calls"
    )

    val blockedCount : StateFlow<Int> = observeDatabaseState(
        source = dao.getCount() ,
        initialValue = 0 ,
        logMessage = "Failed to observe blocked count"
    )

    fun setBlockingEnabled(enabled : Boolean) : Unit = launchSetting {
        settings.setBlockingEnabled(enabled)
    }

    fun setBlockingMode(mode : BlockingAction) : Unit = launchSetting {
        settings.setBlockingMode(mode)
    }

    fun setFilterMode(mode : FilterMode) : Unit = launchSetting {
        settings.setFilterMode(mode)
    }

    fun setAllowVerifiedCalls(allowed : Boolean) : Unit = launchSetting {
        settings.setAllowVerifiedCalls(allowed)
    }

    fun syncArcepRanges() {
        if (_isSyncingArcep.value) return
        viewModelScope.launch {
            _isSyncingArcep.value = true
            try {
                val result = arcepRepository.syncFromArcep()
                _statusEvent.emit(
                    app.resources.getQuantityString(
                        R.plurals.arcep_sync_success ,
                        result.rangeCount ,
                        result.rangeCount
                    )
                )
            } catch (e : Exception) {
                Log.e(TAG , "Failed to sync ARCEP MAJNUM.csv" , e)
                _errorEvent.emit(app.getString(R.string.error_arcep_sync))
            } finally {
                _isSyncingArcep.value = false
            }
        }
    }

    fun completeOnboarding() : Unit = launchSetting {
        settings.setOnboardingCompleted()
    }

    fun clearHistory() : Unit = launchWithError(
        logMessage = "Failed to clear history" ,
        errorResId = R.string.error_clear
    ) {
        val numbers = dao.getAllNumbers()
        if (numbers.isNotEmpty() && ! CallLogHelper.hasCallLogPermissions(app)) {
            Log.w(TAG , "Call log permissions not granted, keeping app history for retry")
            _errorEvent.emit(app.getString(R.string.error_call_log_permission))
        } else {
            dao.deleteAll()
            try {
                withContext(ioDispatcher) {
                    CallLogHelper.deleteNumbers(app , numbers)
                }
            } catch (e : Exception) {
                Log.w(TAG , "System call log cleanup failed (non-critical)" , e)
            }
        }
    }

    fun reportError(message : String) {
        viewModelScope.launch {
            _errorEvent.emit(message)
        }
    }

    private fun launchSetting(block : suspend () -> Unit) {
        launchWithError(
            logMessage = "Failed to save setting" ,
            errorResId = R.string.error_save ,
            block = block
        )
    }

    private fun <T> observeDatabaseState(
        source : Flow<T> ,
        initialValue : T ,
        logMessage : String
    ) : StateFlow<T> = source
        .catch { e ->
            Log.e(TAG , logMessage , e)
            _errorEvent.emit(app.getString(R.string.error_database))
            emit(initialValue)
        }
        .stateIn(viewModelScope , sharing , initialValue)

    private fun launchWithError(
        logMessage : String ,
        @StringRes errorResId : Int ,
        block : suspend () -> Unit
    ) {
        viewModelScope.launch {
            try {
                block()
            } catch (e : Exception) {
                Log.e(TAG , logMessage , e)
                _errorEvent.emit(app.getString(errorResId))
            }
        }
    }
}
