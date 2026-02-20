package com.example.callblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsRepository(application)
    private val dao = AppDatabase.getInstance(application).blockedCallDao()

    val isBlockingEnabled = settings.isBlockingEnabled.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    val blockingMode = settings.blockingMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), BlockingAction.NOTIFY
    )

    val blockedCalls: Flow<List<BlockedCall>> = dao.getAll()

    val blockedCount = dao.getCount().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0
    )

    fun setBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setBlockingEnabled(enabled) }
    }

    fun setBlockingMode(mode: BlockingAction) {
        viewModelScope.launch { settings.setBlockingMode(mode) }
    }

    fun clearHistory() {
        viewModelScope.launch { dao.deleteAll() }
    }
}
