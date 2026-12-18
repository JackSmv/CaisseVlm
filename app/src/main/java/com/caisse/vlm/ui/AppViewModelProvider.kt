package com.caisse.vlm.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.caisse.vlm.CaisseApplication
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.ui.components.FilterOptionsViewModel
import com.caisse.vlm.ui.edit.EditMovementViewModel
import com.caisse.vlm.ui.history.HistoryViewModel
import com.caisse.vlm.ui.home.HomeViewModel
import com.caisse.vlm.ui.journal.JournalViewModel
import com.caisse.vlm.ui.manage.ManageViewModel
import com.caisse.vlm.ui.report.ReportViewModel
import com.caisse.vlm.ui.settings.SettingsViewModel
import com.caisse.vlm.ui.simulation.SimulationViewModel

private fun CreationExtras.repository(): CashRepository =
    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as CaisseApplication).repository

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer { HomeViewModel(repository()) }
        initializer { JournalViewModel(repository()) }
        initializer { EditMovementViewModel(repository()) }
        initializer { ReportViewModel(repository()) }
        initializer { SettingsViewModel(repository()) }
        initializer { ManageViewModel(repository()) }
        initializer { FilterOptionsViewModel(repository()) }
        initializer { SimulationViewModel(repository()) }
        initializer { HistoryViewModel(repository()) }
    }
}
