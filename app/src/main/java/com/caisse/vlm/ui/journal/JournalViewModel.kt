package com.caisse.vlm.ui.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.LedgerFilter
import com.caisse.vlm.data.LedgerLine
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Totals
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.runningBalance
import com.caisse.vlm.data.totals
import com.caisse.vlm.ui.JournalRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

/** Lines of one month, most recent first. */
data class MonthGroup(val month: YearMonth, val lines: List<LedgerLine>, val totals: Totals)

data class JournalState(
    val loaded: Boolean = false,
    val groups: List<MonthGroup> = emptyList(),
    val totals: Totals = Totals(),
    val count: Int = 0,
    val showBalance: Boolean = true,
    val classifications: Map<Long, Classification> = emptyMap(),
    val events: Map<Long, Event> = emptyMap(),
)

class JournalViewModel(private val repo: CashRepository) : ViewModel() {
    /** Filter of a journal opened from another screen; null = the shared filter of the tabs. */
    private val local = MutableStateFlow<ViewFilter?>(null)
    private val _query = MutableStateFlow("")
    private val _type = MutableStateFlow<MovementType?>(null)
    val query: StateFlow<String> = _query.asStateFlow()
    val type: StateFlow<MovementType?> = _type.asStateFlow()
    val hideAmounts = repo.settings.hideAmounts
    private var initialized = false

    val view: StateFlow<ViewFilter> = combine(local, repo.viewFilter) { l, shared -> l ?: shared }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repo.viewFilter.value)

    fun init(request: JournalRequest?) {
        if (initialized) return
        initialized = true
        if (request != null) {
            local.value = request.view
            _type.value = request.type
        }
    }

    fun setView(f: ViewFilter) {
        if (local.value != null) local.value = f else repo.setViewFilter(f)
    }

    fun setQuery(q: String) { _query.value = q }
    fun setType(t: MovementType?) { _type.value = t }

    private val ledger = combine(view, _query, _type) { v, q, t -> LedgerFilter(v, q, t) }

    val state: StateFlow<JournalState> =
        combine(repo.movements, repo.classifications, repo.events, ledger) { ms, cs, es, f ->
            val lines = runningBalance(ms).filter { f.matches(it.movement) }
            JournalState(
                loaded = true,
                groups = lines.groupBy { YearMonth.from(it.movement.date) }
                    .toSortedMap(compareByDescending { it })
                    .map { (m, l) -> MonthGroup(m, l.reversed(), l.map { it.movement }.totals()) },
                totals = lines.map { it.movement }.totals(),
                count = lines.size,
                showBalance = f.showsEveryLine,
                classifications = cs.associateBy { it.id },
                events = es.associateBy { it.id },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JournalState())
}
