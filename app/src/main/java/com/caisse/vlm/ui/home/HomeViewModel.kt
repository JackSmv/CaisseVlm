package com.caisse.vlm.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.ClassTotal
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.LedgerLine
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Totals
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.periodReport
import com.caisse.vlm.data.runningBalance
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class HomeState(
    val loaded: Boolean = false,
    val filter: ViewFilter = ViewFilter(),
    /** Cash balance at the end of the period (or today). */
    val balance: Long = 0,
    val balanceDate: LocalDate = LocalDate.now(),
    val totals: Totals = Totals(),
    val count: Int = 0,
    val topOut: List<ClassTotal> = emptyList(),
    val topIn: List<ClassTotal> = emptyList(),
    val recent: List<LedgerLine> = emptyList(),
    val unclassified: Int = 0,
    val classifications: Map<Long, Classification> = emptyMap(),
    val events: Map<Long, Event> = emptyMap(),
    val isEmpty: Boolean = true,
)

class HomeViewModel(private val repo: CashRepository) : ViewModel() {
    val hideAmounts = repo.settings.hideAmounts
    val filter = repo.viewFilter

    fun setFilter(f: ViewFilter) = repo.setViewFilter(f)

    val state: StateFlow<HomeState> =
        combine(repo.movements, repo.classifications, repo.events, repo.viewFilter) { ms, cs, es, f ->
            val today = LocalDate.now()
            val end = f.period.end?.let { if (it.isAfter(today)) today else it } ?: today
            val report = periodReport(f, ms, cs, es)
            val lines = runningBalance(ms).filter { f.matches(it.movement) }
            HomeState(
                loaded = true,
                filter = f,
                balance = report.closingBalance,
                balanceDate = end,
                totals = report.totals,
                count = report.count,
                topOut = report.outByClass.take(4),
                topIn = report.inByClass.take(4),
                recent = lines.takeLast(RECENT).reversed(),
                unclassified = ms.count {
                    f.period.contains(it.date) && it.classificationId == null && it.type != MovementType.OPENING
                },
                classifications = cs.associateBy { it.id },
                events = es.associateBy { it.id },
                isEmpty = ms.isEmpty(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun toggleHidden() = repo.settings.setHideAmounts(!hideAmounts.value)

    private companion object {
        const val RECENT = 6
    }
}
