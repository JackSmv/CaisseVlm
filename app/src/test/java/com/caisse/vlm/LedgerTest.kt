package com.caisse.vlm

import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.LedgerFilter
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.balanceAt
import com.caisse.vlm.data.runningBalance
import com.caisse.vlm.data.Period
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.periodReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerTest {
    private val rakitra = Classification(id = 1, name = "Rakitra", kind = ClassificationKind.IN)
    private val vokatra = Classification(id = 2, name = "Vokatra", kind = ClassificationKind.BOTH)
    private val concert = Event(id = 7, name = "Concert")

    private var seq = 0L
    private fun m(date: String, type: MovementType, amount: Long, cls: Long? = null, event: Long? = null, label: String = "x") =
        Movement(
            id = ++seq, date = LocalDate.parse(date), label = label, type = type, amount = amount,
            classificationId = cls, eventId = event, createdAt = seq, uid = "u$seq",
        )

    private val book = listOf(
        m("2022-12-31", MovementType.OPENING, 4_115_400, label = "Solde au 31/12/2022"),
        m("2023-01-28", MovementType.OUT, 100_000, label = "Agenda cadeau"),
        m("2023-01-29", MovementType.IN, 18_900, cls = 1, label = "Rakitra Samedi"),
        m("2023-02-11", MovementType.IN, 350_000, cls = 2, event = 7, label = "Participation"),
        m("2023-02-11", MovementType.OUT, 280_000, cls = 2, event = 7, label = "Reste sakafo"),
        m("2024-01-05", MovementType.IN, 10_000, cls = 1, label = "Rakitra"),
    )

    @Test
    fun runningBalanceFollowsDateThenCreation() {
        val lines = runningBalance(book.shuffled())
        assertEquals(listOf(4_115_400L, 4_015_400, 4_034_300, 4_384_300, 4_104_300, 4_114_300), lines.map { it.balanceAfter })
        assertEquals(4_104_300, balanceAt(book, LocalDate.parse("2023-12-31")))
    }

    private val classes = listOf(rakitra, vokatra)

    @Test
    fun yearPeriodCarriesBalanceAndExcludesOpeningFromIncome() {
        val r = periodReport(ViewFilter(Period.Year(2023)), book, classes, listOf(concert))
        assertEquals(4_115_400, r.openingBalance)
        assertEquals(368_900, r.totals.totalIn)
        assertEquals(380_000, r.totals.totalOut)
        assertEquals(4_104_300, r.closingBalance)
        assertEquals(listOf("Vokatra", "Rakitra"), r.inByClass.map { it.classification?.name })
        assertTrue(r.outByClass.any { it.classification == null && it.amount == 100_000L })
        assertEquals(70_000, r.byEvent.single().totals.net)
        assertEquals(listOf(YearMonth.of(2023, 1), YearMonth.of(2023, 2)), r.timeline.map { it.month })

        val y2022 = periodReport(ViewFilter(Period.Year(2022)), book, classes, listOf(concert))
        assertEquals(4_115_400, y2022.openingBalance)
        assertEquals(0, y2022.totals.totalIn)
        assertEquals(4_115_400, y2022.closingBalance)
    }

    @Test
    fun monthPeriodAndSelection() {
        val feb = periodReport(ViewFilter(Period.Month(YearMonth.of(2023, 2))), book, classes, listOf(concert))
        assertEquals(4_034_300, feb.openingBalance)
        assertEquals(4_104_300, feb.closingBalance)
        assertTrue(feb.timeline.isEmpty())

        // Selecting a classification limits the totals, not the cash balances.
        val rak = periodReport(ViewFilter(Period.All, classificationId = 1), book, classes, listOf(concert))
        assertEquals(28_900, rak.totals.totalIn)
        assertEquals(2, rak.count)
        assertEquals(4_114_300, rak.closingBalance)
        assertEquals(listOf(2024, 2023, 2022), rak.timeline.map { it.year })
        assertNull(rak.timeline.first().closingBalance)

        val all = periodReport(ViewFilter(), book, classes, listOf(concert))
        assertEquals(listOf(4_114_300L, 4_104_300, 4_115_400), all.timeline.map { it.closingBalance })
    }

    @Test
    fun periodNavigationAndStorage() {
        assertEquals(Period.Month(YearMonth.of(2024, 1)), Period.Month(YearMonth.of(2023, 12)).shift(1))
        assertEquals(Period.Year(2022), Period.Year(2023).shift(-1))
        assertEquals(Period.All, Period.All.shift(1))
        listOf(Period.All, Period.Year(2023), Period.Month(YearMonth.of(2023, 7))).forEach {
            assertEquals(it, Period.decode(it.encode()))
        }
        assertEquals(Period.All, Period.decode("garbage"))
    }

    @Test
    fun filters() {
        val unclassified = LedgerFilter(ViewFilter(classificationId = ViewFilter.UNCLASSIFIED))
        // The carried-over balance is never "unclassified".
        assertEquals(listOf("Agenda cadeau"), book.filter(unclassified::matches).map { it.label })
        assertEquals(2, book.count(LedgerFilter(ViewFilter(eventId = 7))::matches))
        assertEquals(2, book.count(LedgerFilter(query = "rakitra")::matches))
        assertEquals(1, book.count(LedgerFilter(query = "350 000")::matches))
        assertEquals(1, book.count(LedgerFilter(ViewFilter(Period.Year(2024)), type = MovementType.IN)::matches))
        assertEquals(2, book.count(LedgerFilter(ViewFilter(Period.Month(YearMonth.of(2023, 2))))::matches))
        assertTrue(LedgerFilter(ViewFilter(Period.Year(2023))).showsEveryLine)
        assertFalse(LedgerFilter(ViewFilter(classificationId = 1)).showsEveryLine)
    }
}
