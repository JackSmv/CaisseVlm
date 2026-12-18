package com.caisse.vlm.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.SyncConfig
import com.caisse.vlm.sync.SyncResult
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repo: CashRepository) : ViewModel() {
    val syncConfig: StateFlow<SyncConfig> = repo.settings.syncConfig
    val syncStatus = repo.sync.status
    val pendingCount: StateFlow<Int> = repo.sync.pendingCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val deviceName: StateFlow<String> = repo.settings.deviceName

    fun setDeviceName(name: String) = viewModelScope.launch { repo.renameDevice(name) }

    /** Connects to a sheet (or disconnects with an empty config), then syncs right away. */
    fun connect(config: SyncConfig, onResult: (SyncResult) -> Unit) {
        repo.settings.setSyncConfig(config)
        if (!config.isConfigured) return
        viewModelScope.launch { onResult(repo.sync.sync()) }
    }

    fun syncNow(onResult: (SyncResult) -> Unit) {
        viewModelScope.launch { onResult(repo.sync.sync()) }
    }
}
