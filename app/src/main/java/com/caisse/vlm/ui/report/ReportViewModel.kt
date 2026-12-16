package com.caisse.vlm.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.PeriodReport
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.periodReport
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ReportState(val loaded: Boolean = false, val isEmpty: Boolean = true, val report: PeriodReport? = null)

class ReportViewModel(private val repo: CashRepository) : ViewModel() {
    val hideAmounts = repo.settings.hideAmounts
    val filter = repo.viewFilter

    fun setFilter(f: ViewFilter) = repo.setViewFilter(f)

    val state: StateFlow<ReportState> =
        combine(repo.movements, repo.classifications, repo.events, repo.viewFilter) { ms, cs, es, f ->
            ReportState(loaded = true, isEmpty = ms.isEmpty(), report = if (ms.isEmpty()) null else periodReport(f, ms, cs, es))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportState())
}
