package com.caisse.vlm.ui.history

import com.caisse.vlm.data.DateFilter
import java.time.Instant
import java.time.ZoneId
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.ChangeFilter
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.HistoryEntry
import com.caisse.vlm.data.HistoryGroup
import com.caisse.vlm.data.HistoryGrouping
import com.caisse.vlm.data.HistorySearch
import com.caisse.vlm.data.groupHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Which changes to show: all, of one kind ([entity]), or of one item ([uid]). */
data class HistoryFilter(val entity: HistoryEntity? = null, val uid: String? = null)

data class HistoryState(
    val loaded: Boolean = false,
    /** Entries of the kind / item before search and filters. */
    val total: Int = 0,
    /** Phones that appear in the entries (for the phone filter). */
    val devices: List<String> = emptyList(),
    /** Years that have entries, newest first (for the date filter). */
    val years: List<Int> = emptyList(),
    val groups: List<HistoryGroup> = emptyList(),
)

/** Grouping shown at first and after "Default". */
val DEFAULT_HISTORY_GROUPING = listOf(HistoryGrouping.DATE)

class HistoryViewModel(private val repo: CashRepository) : ViewModel() {
    val hideAmounts = repo.settings.hideAmounts

    private val _filter = MutableStateFlow<HistoryFilter?>(null)
    val filter: StateFlow<HistoryFilter?> = _filter.asStateFlow()

    private val _search = MutableStateFlow(HistorySearch())
    val search: StateFlow<HistorySearch> = _search.asStateFlow()

    private val _grouping = MutableStateFlow(DEFAULT_HISTORY_GROUPING)
    val grouping: StateFlow<List<HistoryGrouping>> = _grouping.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val entries = _filter.filterNotNull().flatMapLatest { repo.history(it.entity, it.uid) }

    val state: StateFlow<HistoryState> = combine(entries, _search, _grouping) { all, s, g -> build(all, s, g) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())

    private fun build(all: List<HistoryEntry>, s: HistorySearch, g: List<HistoryGrouping>) = HistoryState(
        loaded = true,
        total = all.size,
        devices = all.map { it.device }.filter { it.isNotBlank() }.distinct().sorted(),
        years = all.filter { it.at > 1L }.map { Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).year }.distinct().sortedDescending(),
        groups = groupHistory(all.filter { s.matches(it) }, g),
    )

    /** Filter given by the screen that opened the history (kept when coming back to it). */
    fun start(initial: HistoryFilter) {
        if (_filter.value == null) _filter.value = initial
    }

    fun showKind(entity: HistoryEntity?) {
        _filter.value = HistoryFilter(entity)
    }

    fun setText(text: String) = _search.update { it.copy(text = text) }

    fun toggleChange(c: ChangeFilter) = _search.update { it.copy(changes = if (c in it.changes) it.changes - c else it.changes + c) }

    fun setDevice(device: String?) = _search.update { it.copy(device = device) }

    fun setDates(dates: DateFilter) = _search.update { it.copy(dates = dates) }

    /** Adds a level at the end, or removes it; the last remaining one stays. */
    fun toggleGrouping(g: HistoryGrouping) = _grouping.update { current ->
        when {
            current == listOf(g) -> current
            g in current -> current - g
            else -> current + g
        }
    }

    fun resetGrouping() {
        _grouping.value = DEFAULT_HISTORY_GROUPING
    }
}
