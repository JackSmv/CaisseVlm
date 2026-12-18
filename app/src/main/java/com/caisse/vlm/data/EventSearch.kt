package com.caisse.vlm.data

import java.text.Normalizer
import java.time.LocalDate

/** Which dates to show (activities, history). */
sealed interface DateFilter {
    data object All : DateFilter
    data class Year(val year: Int) : DateFilter
    /** One day. */
    data class Day(val date: LocalDate) : DateFilter
    /** Items without a date. */
    data object None : DateFilter
    /** From [from] to [to], both included. */
    data class Range(val from: LocalDate, val to: LocalDate) : DateFilter

    fun accepts(date: LocalDate?): Boolean = when (this) {
        All -> true
        is Year -> date?.year == year
        is Day -> date == this.date
        None -> date == null
        is Range -> date != null && !date.isBefore(from) && !date.isAfter(to)
    }
}

/** Search and date filter of the activities screen. */
data class EventSearch(val text: String = "", val dates: DateFilter = DateFilter.All) {
    fun matches(e: Event): Boolean = dates.accepts(e.date) && (text.isBlank() || fold(e.name).contains(fold(text.trim())))

    companion object {
        /** Lower case, without accents: "Zaikabe" is found with "zaïkabé". */
        fun fold(s: String): String =
            Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    }
}
