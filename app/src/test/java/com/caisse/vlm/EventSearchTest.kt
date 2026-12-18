package com.caisse.vlm

import com.caisse.vlm.data.Event
import com.caisse.vlm.data.DateFilter
import com.caisse.vlm.data.EventSearch
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class EventSearchTest {
    private val events = listOf(
        Event(name = "Concert Le Pavé", date = LocalDate.of(2024, 11, 16)),
        Event(name = "Jobily 40-20", date = LocalDate.of(2025, 8, 23)),
        Event(name = "Zaikabe Antsirabe", date = LocalDate.of(2026, 4, 12)),
        Event(name = "Vente T-shirt", date = null),
    )

    private fun names(s: EventSearch) = events.filter(s::matches).map { it.name }

    @Test
    fun searchIgnoresCaseAndAccents() {
        assertEquals(listOf("Concert Le Pavé"), names(EventSearch("pave")))
        assertEquals(listOf("Zaikabe Antsirabe"), names(EventSearch(" ZAÏKABÉ ")))
        assertEquals(events.size, names(EventSearch("")).size)
    }

    @Test
    fun dateFilters() {
        assertEquals(listOf("Jobily 40-20"), names(EventSearch(dates = DateFilter.Year(2025))))
        assertEquals(listOf("Vente T-shirt"), names(EventSearch(dates = DateFilter.None)))
        // Both ends included.
        assertEquals(
            listOf("Jobily 40-20", "Zaikabe Antsirabe"),
            names(EventSearch(dates = DateFilter.Range(LocalDate.of(2025, 8, 23), LocalDate.of(2026, 4, 12)))),
        )
        assertEquals(listOf("Zaikabe Antsirabe"), names(EventSearch("a", DateFilter.Year(2026))))
    }
}
