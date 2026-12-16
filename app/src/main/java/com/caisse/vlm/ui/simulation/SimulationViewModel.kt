package com.caisse.vlm.ui.simulation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.EventTotal
import com.caisse.vlm.data.SimLine
import com.caisse.vlm.data.Simulation
import com.caisse.vlm.data.eventTotals
import com.caisse.vlm.data.linesFromActivity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** Activities, with what they really brought in and cost (to start from one and to compare), by uid. */
data class ActivityFacts(val events: List<Event> = emptyList(), val real: Map<String, EventTotal> = emptyMap()) {
    fun byUid(uid: String?): Event? = uid?.let { u -> events.firstOrNull { it.uid == u } }
}

/** Simulations: saved through the repository, so they are queued for the sheet (never in the cash book). */
class SimulationViewModel(private val repo: CashRepository) : ViewModel() {
    val hideAmounts = repo.settings.hideAmounts
    val simulations: StateFlow<List<Simulation>> = repo.simulations.all
    val syncStatus = repo.sync.status

    val activities: StateFlow<ActivityFacts> = combine(repo.events, repo.movements) { es, ms ->
        ActivityFacts(es.sortedWith(compareByDescending<Event> { it.date }.thenBy { it.name }), es.associate { it.uid to eventTotals(it, ms) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityFacts())

    /**
     * New simulation named [name]; linked to the activity [eventUid] if given, and then filled with that
     * activity's real lines when [copyReal]. Returns its id.
     */
    suspend fun create(name: String, eventUid: String?, copyReal: Boolean, unclassified: String): String {
        val event = eventUid?.let { u -> repo.events.first().firstOrNull { it.uid == u } }
        val lines = if (event != null && copyReal) {
            linesFromActivity(event.id, repo.movements.first(), repo.classifications.first(), unclassified)
        } else emptyList()
        val s = Simulation(name = name.trim(), eventUid = event?.uid, lines = lines)
        repo.saveSimulation(s)
        return s.id
    }

    fun save(s: Simulation) = viewModelScope.launch { repo.saveSimulation(s) }
    fun saveLine(s: Simulation, line: SimLine) = save(s.withLine(line))
    fun deleteLine(s: Simulation, id: String) = save(s.withoutLine(id))
    fun delete(id: String) = viewModelScope.launch { repo.deleteSimulation(id) }

    /** Copy to try another scenario without losing this one; returns its id. */
    fun duplicate(s: Simulation, name: String): String {
        val copy = s.copy(id = UUID.randomUUID().toString(), name = name, lines = s.lines.map { it.copy(id = UUID.randomUUID().toString()) })
        save(copy)
        return copy.id
    }
}
