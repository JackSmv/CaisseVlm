package com.caisse.vlm.data

import java.time.LocalDate

/** File formats the cash book can be exported to. */
enum class ExportFormat(val extension: String, val mimeType: String) {
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PDF("pdf", "application/pdf"),
}

/**
 * Movements to export. A null set keeps everything; otherwise a movement is exported when its
 * classification (null = unclassified) and its activity (null = none) are both in the sets.
 */
data class ExportSelection(
    val classificationIds: Set<Long?>? = null,
    val eventIds: Set<Long?>? = null,
) {
    /** Every movement is exported: balances are the real cash balances. */
    val isAll: Boolean get() = classificationIds == null && eventIds == null

    fun accepts(m: Movement): Boolean =
        m.type != MovementType.OPENING &&
            (classificationIds == null || m.classificationId in classificationIds) &&
            (eventIds == null || m.eventId in eventIds)
}

/**
 * One year of the cash book (a tab of the workbook, a section of the PDF): the balance carried over from
 * the previous years, then the year's income and expenses in cash-book order.
 */
data class YearSheet(val year: Int, val carried: Long, val lines: List<Movement>) {
    val totals: Totals get() = lines.totals()
    val closing: Long get() = carried + totals.net
}

/** Years that hold income or expenses (a year with only a carried-over balance has nothing to list). */
fun exportableYears(movements: List<Movement>): List<Int> =
    movements.filter { it.type != MovementType.OPENING }.map { it.date.year }.distinct().sorted()

/**
 * Sheets of [years].
 *
 * Whole cash book: the carried balance of a year is everything before it, plus the balances carried over
 * inside it ("Report" lines, which are never listed as income) — the real cash balance.
 * Partial [selection]: only the selected movements count, so the balance column is the running result
 * of the selection (carried over from year to year), and the "Report" lines are left out.
 */
fun yearSheets(
    movements: List<Movement>,
    years: Collection<Int>,
    selection: ExportSelection = ExportSelection(),
): List<YearSheet> {
    val sorted = movements.sortedWith(LedgerOrder)
    return years.distinct().sorted().map { year ->
        val start = LocalDate.of(year, 1, 1)
        if (selection.isAll) {
            val inYear = sorted.filter { it.date.year == year }
            val carried = sorted.filter { it.date.isBefore(start) }.sumOf { it.signedAmount } +
                inYear.filter { it.type == MovementType.OPENING }.sumOf { it.amount }
            YearSheet(year, carried, inYear.filter { it.type != MovementType.OPENING })
        } else {
            val selected = sorted.filter(selection::accepts)
            YearSheet(
                year,
                carried = selected.filter { it.date.isBefore(start) }.sumOf { it.signedAmount },
                lines = selected.filter { it.date.year == year },
            )
        }
    }
}

/** Texts of the exported files, in the app language. The defaults are only meant for tests. */
data class ExportLabels(
    /** Excel tab of a year. */
    val sheetName: (year: Int) -> String = { "Caisse $it" },
    /** Label of the carried balance, given the year it comes from (2022 for the 2023 tab). */
    val openingLabel: (previousYear: Int) -> String = { "Balance at 31/12/$it" },
    val total: String = "Total",
    /** Column titles: date, label, income, expense, balance. */
    val headers: List<String> = listOf("Date", "Description", "Income", "Expense", "Balance"),
    /** PDF: title above the table of a year. */
    val title: (year: Int) -> String = { "Cash book $it" },
    /** PDF: second line under the title (which classifications / activities), or null. */
    val note: String? = null,
    /** PDF: first row of a continued page, balance of the previous page ("Report"). */
    val broughtForward: String = "Brought forward",
    /** PDF: last row of a page that continues, balance at that point ("À reporter"). */
    val carriedForward: String = "Carried forward",
    /** PDF: page footer, left side. */
    val footer: String = "",
    /** PDF: page footer, right side. */
    val pageNumber: (page: Int, pages: Int) -> String = { p, n -> "$p / $n" },
    /** PDF: who signs at the end of each year, one column each. */
    val signatures: List<String> = listOf("Pastora", "President", "Treasurer"),
) {
    init {
        require(headers.size == 5) { "5 column titles expected" }
    }
}
