package com.caisse.vlm.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.DateFilter
import com.caisse.vlm.data.EventSearch
import com.caisse.vlm.data.EventTotal
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Totals
import com.caisse.vlm.data.totals
import com.caisse.vlm.data.eventTotals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ClassificationUsage(val classification: Classification, val count: Int, val totals: Totals)

class ManageViewModel(private val repo: CashRepository) : ViewModel() {
    val hideAmounts = repo.settings.hideAmounts

    val classifications: StateFlow<List<ClassificationUsage>> =
        combine(repo.classifications, repo.movements) { cs, ms ->
            val byClass = ms.filter { it.type != MovementType.OPENING }.groupBy { it.classificationId }
            cs.map { c -> byClass[c.id].orEmpty().let { ClassificationUsage(c, it.size, it.totals()) } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val events: StateFlow<List<EventTotal>> =
        combine(repo.events, repo.movements) { es, ms -> es.map { eventTotals(it, ms) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _eventSearch = MutableStateFlow(EventSearch())
    val eventSearch: StateFlow<EventSearch> = _eventSearch.asStateFlow()

    /** Activities matching the search and the dates. */
    val visibleEvents: StateFlow<List<EventTotal>> = combine(events, _eventSearch) { list, s -> list.filter { s.matches(it.event) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Years of the activities, newest first, and whether some have no date (choices of the date filter). */
    val eventYears: StateFlow<Pair<List<Int>, Boolean>> = events.map { list ->
        list.mapNotNull { it.event.date?.year }.distinct().sortedDescending() to list.any { it.event.date == null }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<Int>() to false)

    fun setEventText(text: String) = _eventSearch.update { it.copy(text = text) }
    fun setEventDates(dates: DateFilter) = _eventSearch.update { it.copy(dates = dates) }

    fun save(c: Classification) = viewModelScope.launch { repo.saveClassification(c) }
    fun delete(c: Classification) = viewModelScope.launch { repo.deleteClassification(c) }
    fun save(e: Event) = viewModelScope.launch { repo.saveEvent(e) }
    fun delete(e: Event) = viewModelScope.launch { repo.deleteEvent(e) }
}
