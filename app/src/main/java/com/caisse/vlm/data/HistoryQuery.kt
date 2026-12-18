package com.caisse.vlm.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Levels the history can be grouped by (nested in the order chosen). */
enum class HistoryGrouping { DATE, AMOUNT, LABEL }

/** Keep only the creations, the deletions, or the modifications of one field (several: any of them). */
enum class ChangeFilter { CREATED, DELETED, AMOUNT, LABEL }

/** Search and filters of the history screen. */
data class HistorySearch(
    val text: String = "",
    val changes: Set<ChangeFilter> = emptySet(),
    /** Name of a phone, or null for all. */
    val device: String? = null,
    /** Day of the change. */
    val dates: DateFilter = DateFilter.All,
) {
    val isActive: Boolean get() = text.isNotBlank() || changes.isNotEmpty() || device != null || dates != DateFilter.All

    fun matches(e: HistoryEntry, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (device != null && e.device != device) return false
        if (dates != DateFilter.All && !dates.accepts(e.day(zone))) return false
        val fields = e.fieldChanges
        if (changes.isNotEmpty() && changes.none { it.accepts(e.action, fields) }) return false
        val q = text.trim().lowercase()
        if (q.isEmpty()) return true
        val texts = listOf(e.title, e.device) + fields.flatMap { listOfNotNull(it.before, it.after) }
        if (texts.any { it.lowercase().contains(q) }) return true
        // "38 000" or "38000": compared with the raw amounts.
        val digits = q.filterNot { it.isWhitespace() || it == '\u00A0' || it == '\u202F' || it == '.' }
        if (digits.isNotEmpty() && digits.all(Char::isDigit)) {
            return e.amount?.toString()?.contains(digits) == true || texts.any { it.contains(digits) }
        }
        return false
    }

    private fun HistoryEntry.day(zone: ZoneId): LocalDate? = if (at <= 1L) null else Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    private fun ChangeFilter.accepts(action: HistoryAction, fields: List<FieldChange>) = when (this) {
        ChangeFilter.CREATED -> action == HistoryAction.CREATE
        ChangeFilter.DELETED -> action == HistoryAction.DELETE
        ChangeFilter.AMOUNT -> action == HistoryAction.UPDATE && fields.any { it.field == HistoryFields.AMOUNT }
        // The "label" of a classification, an activity or a simulation is its name.
        ChangeFilter.LABEL -> action == HistoryAction.UPDATE &&
            fields.any { it.field == HistoryFields.LABEL || it.field == HistoryFields.NAME }
    }
}

/** What the entries of a group have in common. */
sealed interface HistoryPart {
    val id: String

    /** Null: imported, date unknown. */
    data class Day(val date: LocalDate?) : HistoryPart { override val id get() = "D$date" }

    /** Null: not a movement. */
    data class Amount(val amount: Long?) : HistoryPart { override val id get() = "A$amount" }

    /** Empty: no label. */
    data class Label(val label: String) : HistoryPart { override val id get() = "L${label.lowercase()}" }
}

/** A group of entries (newest first); [children]: the next level, if any. */
data class HistoryGroup(val key: String, val part: HistoryPart, val entries: List<HistoryEntry>, val children: List<HistoryGroup>) {
    /** Date groups are only separators; amount and label groups fold. */
    val collapsible: Boolean get() = part !is HistoryPart.Day
}

/** Groups [entries] (newest first) level by level following [levels], outermost first. */
fun groupHistory(
    entries: List<HistoryEntry>,
    levels: List<HistoryGrouping>,
    zone: ZoneId = ZoneId.systemDefault(),
    parentKey: String = "",
): List<HistoryGroup> {
    val level = levels.firstOrNull() ?: return emptyList()
    fun partOf(e: HistoryEntry): HistoryPart = when (level) {
        HistoryGrouping.DATE -> HistoryPart.Day(if (e.at <= 1L) null else Instant.ofEpochMilli(e.at).atZone(zone).toLocalDate())
        HistoryGrouping.AMOUNT -> HistoryPart.Amount(e.amount)
        HistoryGrouping.LABEL -> HistoryPart.Label(e.title.trim())
    }
    val groups = entries.groupBy { partOf(it).id }.values.map { list ->
        val part = partOf(list.first())
        val key = "$parentKey/${part.id}"
        HistoryGroup(key, part, list, groupHistory(list, levels.drop(1), zone, key))
    }
    return when (level) {
        // Newest day first, unknown dates last.
        HistoryGrouping.DATE -> groups.sortedWith(compareBy(nullsLast(reverseOrder())) { (it.part as HistoryPart.Day).date })
        // Largest amount first, items without amount last.
        HistoryGrouping.AMOUNT -> groups.sortedWith(compareBy(nullsLast(reverseOrder())) { (it.part as HistoryPart.Amount).amount })
        // Alphabetical, no label last.
        HistoryGrouping.LABEL -> groups.sortedWith(compareBy({ (it.part as HistoryPart.Label).label.isEmpty() }, {
            (it.part as HistoryPart.Label).label.lowercase()
        }))
    }
}
