package com.caisse.vlm

import android.app.Application
import com.caisse.vlm.data.AppDatabase
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.DemoData
import com.caisse.vlm.data.SettingsStore
import com.caisse.vlm.data.SimulationStore
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.sync.SyncScheduler
import com.caisse.vlm.ui.theme.ThemeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CaisseApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.build(this) }

    val repository: CashRepository by lazy {
        val settings = SettingsStore(this)
        CashRepository(database, settings, simulations) {
            if (settings.syncConfig.value.isConfigured) SyncScheduler.requestSync(this)
        }
    }

    /** What-if budgets of activities, kept on this phone only. */
    val simulations: SimulationStore by lazy { SimulationStore(this) }

    /** Work that must outlive a screen (first-launch setup). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        L10n.init(this)
        ThemeStore.init(this)
        appScope.launch {
            repository.seedIfNeeded()
            repository.repairDeviceNames()
            if (BuildConfig.SANDBOX) DemoData.fillIfEmpty(database)
        }
        if (repository.settings.syncConfig.value.isConfigured) {
            SyncScheduler.schedulePeriodic(this)
            SyncScheduler.requestSync(this, delaySeconds = 0)
        }
    }
}
