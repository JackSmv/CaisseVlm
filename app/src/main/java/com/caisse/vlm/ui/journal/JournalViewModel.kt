package com.caisse.vlm.ui.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.Grouping
import com.caisse.vlm.data.Period
import com.caisse.vlm.data.LedgerFilter
import com.caisse.vlm.data.LedgerLine
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Totals
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.ExportFormat
import com.caisse.vlm.data.ExportLabels
import com.caisse.vlm.data.ExportSelection
import com.caisse.vlm.data.Letterhead
import com.caisse.vlm.data.exportableYears
import com.caisse.vlm.data.runningBalance
import com.caisse.vlm.data.totals
import com.caisse.vlm.data.writeJournalPdf
import com.caisse.vlm.data.writeJournalXlsx
import com.caisse.vlm.data.yearSheets
import com.caisse.vlm.ui.JournalRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDate
import java.time.YearMonth

/** What the export dialog asked for. */
data class ExportRequest(
    val format: ExportFormat,
    val years: List<Int>,
    val selection: ExportSelection,
    /** Which classifications / activities, written under the PDF title (null = everything). */
    val note: String? = null,
)

/** One thing the lines of a group have in common. */
sealed interface GroupPart {
    /** Stable id, for the list. */
    val id: String

    data class Month(val month: YearMonth) : GroupPart { override val id get() = "M$month" }
    data class Day(val date: LocalDate) : GroupPart { override val id get() = "D$date" }
    /** [classification] null = not classified. */
    data class Class(val classification: Classification?) : GroupPart { override val id get() = "C${classification?.id ?: "-"}" }
    /** [event] null = no activity. */
    data class Activity(val event: Event?) : GroupPart { override val id get() = "E${event?.id ?: "-"}" }
    /** Balances carried over (they have neither classification nor activity). */
    data object Opening : GroupPart { override val id get() = "O" }
}

/**
 * A group of lines; [children] holds the next grouping level, if any (levels nest in the order the user
 * picked them).
 */
data class LineGroup(
    /** Unique within the whole list (path of the parent groups). */
    val key: String,
    val part: GroupPart,
    /** Lines of the group, most recent first. */
    val lines: List<LedgerLine>,
    val children: List<LineGroup> = emptyList(),
    /** Side the group is measured on (the larger one); null for carried-over balances. */
    val type: MovementType? = null,
    /** Amount of the parent's lines of the same [type] (whole list for an outermost group). */
    val shareBase: Long = 0,
) {
    val totals: Totals get() = lines.map { it.movement }.totals()

    /** Share of the group in [shareBase] (0 – 1). */
    val share: Float
        get() {
            val amount = when (type) {
                MovementType.IN -> totals.totalIn
                MovementType.OUT -> totals.totalOut
                else -> return 0f
            }
            return if (shareBase > 0) amount.toFloat() / shareBase else 0f
        }

    /** Classification, activity and carried-over groups fold; date groups are only separators. */
    val collapsible: Boolean get() = part !is GroupPart.Month && part !is GroupPart.Day
}

/** Every group of the tree, outermost first (depth-first). */
fun List<LineGroup>.flatten(): List<LineGroup> = flatMap { listOf(it) + it.children.flatten() }

/** Order of a part among its siblings: most recent dates first; unclassified / no activity, then carried over, last. */
private data class PartOrder(val rank: Int, val order: Long, val name: String) : Comparable<PartOrder> {
    override fun compareTo(other: PartOrder) = compareValuesBy(this, other, { it.rank }, { it.order }, { it.name })
}

private fun GroupPart.order(): PartOrder = when (this) {
    is GroupPart.Month -> PartOrder(0, -(month.year * 12L + month.monthValue), "")
    is GroupPart.Day -> PartOrder(0, -date.toEpochDay(), "")
    is GroupPart.Class -> classification?.let { PartOrder(0, it.position.toLong(), it.name) } ?: PartOrder(1, 0, "")
    is GroupPart.Activity -> event?.let { PartOrder(0, -(it.date?.toEpochDay() ?: Long.MIN_VALUE / 2), it.name) } ?: PartOrder(1, 0, "")
    GroupPart.Opening -> PartOrder(2, 0, "")
}

/** Grouping shown at first and after "Default". */
val DEFAULT_GROUPING = listOf(Grouping.DATE)

/**
 * Groups [lines] (cash-book order) level by level following [levels], outermost first. Dates: by day when
 * [view] shows one month, otherwise by month. Carried-over balances have neither classification nor
 * activity: they form one group of their own, which is not split again by those levels.
 */
fun groupLines(
    lines: List<LedgerLine>,
    levels: List<Grouping>,
    view: ViewFilter,
    classifications: Map<Long, Classification>,
    events: Map<Long, Event>,
    parentKey: String = "",
    insideOpening: Boolean = false,
): List<LineGroup> {
    val level = levels.firstOrNull() ?: return emptyList()
    val rest = levels.drop(1)
    if (insideOpening && level != Grouping.DATE) {
        return groupLines(lines, rest, view, classifications, events, parentKey, true)
    }
    val byDay = view.period is Period.Month
    fun partOf(m: com.caisse.vlm.data.Movement): GroupPart = when {
        level == Grouping.DATE -> if (byDay) GroupPart.Day(m.date) else GroupPart.Month(YearMonth.from(m.date))
        m.type == MovementType.OPENING -> GroupPart.Opening
        level == Grouping.CLASSIFICATION -> GroupPart.Class(m.classificationId?.let(classifications::get))
        else -> GroupPart.Activity(m.eventId?.let(events::get))
    }
    val all = lines.map { it.movement }.totals()
    return lines.groupBy { partOf(it.movement) }
        .entries.sortedBy { it.key.order() }
        .map { (part, list) ->
            val key = "$parentKey/${part.id}"
            val t = list.map { it.movement }.totals()
            val opening = part == GroupPart.Opening || insideOpening
            val type = when {
                list.all { it.movement.type == MovementType.OPENING } -> null
                t.totalIn >= t.totalOut -> MovementType.IN
                else -> MovementType.OUT
            }
            LineGroup(
                key = key,
                part = part,
                lines = list.reversed(),
                children = groupLines(list, rest, view, classifications, events, key, opening),
                type = type,
                shareBase = if (type == MovementType.OUT) all.totalOut else all.totalIn,
            )
        }
}

data class JournalState(
    val loaded: Boolean = false,
    val groups: List<LineGroup> = emptyList(),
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
    private val _grouping = MutableStateFlow(savedGrouping())
    /** Grouping levels, outermost first, in the order they were picked; never empty. */
    val grouping: StateFlow<List<Grouping>> = _grouping.asStateFlow()

    /** Grouping kept from the last visit (it is a habit, unlike the filters). */
    private fun savedGrouping(): List<Grouping> =
        repo.settings.journalGrouping?.split(',')?.mapNotNull { n -> Grouping.entries.firstOrNull { it.name == n } }
            ?.distinct()?.ifEmpty { null } ?: DEFAULT_GROUPING

    private fun setGrouping(g: List<Grouping>) {
        repo.settings.journalGrouping = g.joinToString(",") { it.name }
        _grouping.value = g
    }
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
    /** Adds a level after the others (click order) or removes it; the last remaining level stays. */
    fun toggleGrouping(g: Grouping) {
        val current = _grouping.value
        if (current == listOf(g)) return
        setGrouping(if (g in current) current - g else current + g)
    }

    fun resetGrouping() = setGrouping(DEFAULT_GROUPING)

    private val ledger = combine(view, _query, _type) { v, q, t -> LedgerFilter(v, q, t) }

    val state: StateFlow<JournalState> =
        combine(repo.movements, repo.classifications, repo.events, ledger, _grouping) { ms, cs, es, f, g ->
            val lines = runningBalance(ms).filter { f.matches(it.movement) }
            val classes = cs.associateBy { it.id }
            val eventsById = es.associateBy { it.id }
            JournalState(
                loaded = true,
                groups = groupLines(lines, g, f.view, classes, eventsById),
                totals = lines.map { it.movement }.totals(),
                count = lines.size,
                showBalance = f.showsEveryLine,
                classifications = classes,
                events = eventsById,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JournalState())

    /** Years that can be exported (they hold income or expenses), oldest first. */
    val exportYears: StateFlow<List<Int>> = repo.movements.map(::exportableYears)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Export chosen in the dialog, kept while the system "save as" screen is open. */
    var pendingExport: ExportRequest? = null

    /** Writes the selected part of the cash book of [years] as [format], one tab / section per year. */
    suspend fun export(
        out: OutputStream,
        format: ExportFormat,
        years: Collection<Int>,
        selection: ExportSelection,
        labels: ExportLabels,
        letterhead: Letterhead?,
    ) {
        val movements = repo.movements.first()
        withContext(Dispatchers.IO) {
            val sheets = yearSheets(movements, years, selection)
            when (format) {
                ExportFormat.XLSX -> writeJournalXlsx(out, sheets, labels)
                ExportFormat.PDF -> writeJournalPdf(out, sheets, labels, letterhead)
            }
        }
    }
}
