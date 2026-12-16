package com.caisse.vlm.data

import java.time.LocalDate
import java.time.YearMonth

/** Cash-book order: by date, then by creation time (same order on every phone). */
val LedgerOrder: Comparator<Movement> = compareBy<Movement>({ it.date }, { it.createdAt }, { it.uid })

/** A cash-book line with the balance right after it (column "Solde" of the sheet). */
data class LedgerLine(val movement: Movement, val balanceAfter: Long)

/** Running balance over every movement, in cash-book order. */
fun runningBalance(movements: List<Movement>): List<LedgerLine> {
    var balance = 0L
    return movements.sortedWith(LedgerOrder).map { m ->
        balance += m.signedAmount
        LedgerLine(m, balance)
    }
}

/** Cash balance at the end of [date] (all movements when null). */
fun balanceAt(movements: List<Movement>, date: LocalDate? = null): Long =
    movements.filter { date == null || !it.date.isAfter(date) }.sumOf { it.signedAmount }

data class Totals(val totalIn: Long = 0, val totalOut: Long = 0) {
    val net: Long get() = totalIn - totalOut

    operator fun plus(m: Movement) = when (m.type) {
        MovementType.IN -> copy(totalIn = totalIn + m.amount)
        MovementType.OUT -> copy(totalOut = totalOut + m.amount)
        MovementType.OPENING -> this
    }
}

fun List<Movement>.totals(): Totals = fold(Totals()) { acc, m -> acc + m }

/** Time span of the data shown: everything, one year or one month. */
sealed interface Period {
    data object All : Period

    data class Year(val year: Int) : Period

    data class Month(val month: YearMonth) : Period

    val start: LocalDate?
        get() = when (this) {
            All -> null
            is Year -> LocalDate.of(year, 1, 1)
            is Month -> month.atDay(1)
        }

    val end: LocalDate?
        get() = when (this) {
            All -> null
            is Year -> LocalDate.of(year, 12, 31)
            is Month -> month.atEndOfMonth()
        }

    fun contains(d: LocalDate): Boolean = when (this) {
        All -> true
        is Year -> d.year == year
        is Month -> YearMonth.from(d) == month
    }

    /** Same granularity, one step back / forward (All stays All). */
    fun shift(steps: Long): Period = when (this) {
        All -> All
        is Year -> Year(year + steps.toInt())
        is Month -> Month(month.plusMonths(steps))
    }

    /** Stored form: "all", "2023", "2023-12". */
    fun encode(): String = when (this) {
        All -> "all"
        is Year -> year.toString()
        is Month -> month.toString()
    }

    companion object {
        fun decode(s: String?): Period = when {
            s == null || s == "all" -> All
            s.length == 4 -> s.toIntOrNull()?.let(::Year) ?: All
            else -> runCatching { Month(YearMonth.parse(s)) }.getOrDefault(All)
        }
    }
}

/**
 * What every screen shows: a period, and optionally one classification and / or one activity.
 * Shared by Home, Journal and Report.
 */
data class ViewFilter(
    val period: Period = Period.All,
    /** Classification id; [UNCLASSIFIED] for movements without one. */
    val classificationId: Long? = null,
    val eventId: Long? = null,
) {
    /** A classification or an activity is selected (balances then no longer apply). */
    val hasSelection: Boolean get() = classificationId != null || eventId != null

    fun selects(m: Movement): Boolean {
        if (eventId != null && m.eventId != eventId) return false
        return when (classificationId) {
            null -> true
            UNCLASSIFIED -> m.classificationId == null && m.type != MovementType.OPENING
            else -> m.classificationId == classificationId
        }
    }

    fun matches(m: Movement): Boolean = period.contains(m.date) && selects(m)

    companion object {
        const val UNCLASSIFIED = -1L
    }
}

/** Journal: the shared [view] plus a search text and a direction. */
data class LedgerFilter(
    val view: ViewFilter = ViewFilter(),
    val query: String = "",
    val type: MovementType? = null,
) {
    /** Running balances only make sense when no line of the period is hidden. */
    val showsEveryLine: Boolean get() = !view.hasSelection && type == null && query.isBlank()

    fun matches(m: Movement): Boolean {
        if (!view.matches(m)) return false
        if (type != null && m.type != type) return false
        val q = query.trim()
        if (q.isNotEmpty()) {
            val digits = q.filter(Char::isDigit)
            val textMatch = m.label.contains(q, ignoreCase = true)
            val amountMatch = digits.isNotEmpty() && digits == q.replace(" ", "").replace(".", "") &&
                m.amount.toString().contains(digits)
            if (!textMatch && !amountMatch) return false
        }
        return true
    }
}

/** Amount of one classification ([classification] null = not classified yet) and its share of the side's total. */
data class ClassTotal(val classification: Classification?, val amount: Long, val count: Int, val share: Float)

data class EventTotal(val event: Event, val totals: Totals, val count: Int)

/** One bar of the report timeline: a month (year view) or a year (all-time view). */
data class Bucket(val month: YearMonth?, val year: Int?, val totals: Totals, val closingBalance: Long?)

/** Report of a [ViewFilter]: what the "Recap" tab of the sheet computed by hand. */
data class PeriodReport(
    val filter: ViewFilter,
    /** Cash balance before the period (plus balances carried over inside it). Not affected by the selection. */
    val openingBalance: Long,
    val closingBalance: Long,
    /** Income and expenses of the period, limited to the selected classification / activity. */
    val totals: Totals,
    val count: Int,
    val inByClass: List<ClassTotal>,
    val outByClass: List<ClassTotal>,
    val byEvent: List<EventTotal>,
    val timeline: List<Bucket>,
)

private fun byClass(list: List<Movement>, classes: Map<Long, Classification>): List<ClassTotal> {
    val total = list.sumOf { it.amount }.coerceAtLeast(1)
    return list.groupBy { it.classificationId?.let(classes::get) }
        .map { (c, ms) -> ms.sumOf { it.amount }.let { ClassTotal(c, it, ms.size, it.toFloat() / total) } }
        .sortedByDescending { it.amount }
}

fun periodReport(
    filter: ViewFilter,
    movements: List<Movement>,
    classifications: List<Classification>,
    events: List<Event>,
): PeriodReport {
    val period = filter.period
    val classes = classifications.associateBy { it.id }
    val inPeriod = movements.filter { period.contains(it.date) }
    val start = period.start
    val opening = movements.filter { start != null && it.date.isBefore(start) }.sumOf { it.signedAmount } +
        inPeriod.filter { it.type == MovementType.OPENING }.sumOf { it.amount }
    val closing = opening + inPeriod.totals().net
    val selected = inPeriod.filter(filter::selects).filter { it.type != MovementType.OPENING }

    val timeline = when (period) {
        is Period.Month -> emptyList()
        is Period.Year -> selected.groupBy { YearMonth.from(it.date) }.toSortedMap()
            .map { (m, ms) -> Bucket(m, null, ms.totals(), null) }
        Period.All -> {
            var balance = 0L
            val byYear = movements.groupBy { it.date.year }.toSortedMap()
            byYear.map { (y, ms) ->
                balance += ms.sumOf { it.signedAmount }
                Bucket(null, y, ms.filter(filter::selects).totals(), balance.takeIf { !filter.hasSelection })
            }.reversed()
        }
    }
    val eventsById = events.associateBy { it.id }
    return PeriodReport(
        filter = filter,
        openingBalance = opening,
        closingBalance = closing,
        totals = selected.totals(),
        count = selected.size,
        inByClass = byClass(selected.filter { it.type == MovementType.IN }, classes),
        outByClass = byClass(selected.filter { it.type == MovementType.OUT }, classes),
        byEvent = selected.filter { it.eventId != null }.groupBy { it.eventId!! }
            .mapNotNull { (id, ms) -> eventsById[id]?.let { EventTotal(it, ms.totals(), ms.size) } }
            .sortedByDescending { it.totals.totalIn + it.totals.totalOut },
        timeline = timeline,
    )
}

/** Totals of one activity over all years. */
fun eventTotals(event: Event, movements: List<Movement>): EventTotal {
    val ms = movements.filter { it.eventId == event.id && it.type != MovementType.OPENING }
    return EventTotal(event, ms.totals(), ms.size)
}

/** Years and months that hold movements (for the period picker). */
fun activeMonths(movements: List<Movement>): Set<YearMonth> = movements.mapTo(HashSet()) { YearMonth.from(it.date) }

/** How the journal gathers its lines: by date (month, or day inside one month), classification or activity. */
enum class Grouping { DATE, CLASSIFICATION, EVENT }
