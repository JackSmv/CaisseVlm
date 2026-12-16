package com.caisse.vlm

import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.Grouping
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Period
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.data.runningBalance
import com.caisse.vlm.ui.components.niceScaleMax
import com.caisse.vlm.ui.journal.LineGroup
import com.caisse.vlm.ui.journal.flatten
import com.caisse.vlm.ui.journal.GroupPart
import com.caisse.vlm.ui.journal.groupLines
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class GroupingTest {
    private val rakitra = Classification(id = 1, name = "Rakitra", kind = ClassificationKind.IN, position = 0)
    private val vokatra = Classification(id = 2, name = "Vokatra", kind = ClassificationKind.BOTH, position = 1)
    private val concert = Event(id = 7, name = "Concert", date = LocalDate.parse("2023-02-11"))

    private var seq = 0L
    private fun m(date: String, type: MovementType, amount: Long, cls: Long? = null, event: Long? = null) = Movement(
        id = ++seq, date = LocalDate.parse(date), label = "x", type = type, amount = amount,
        classificationId = cls, eventId = event, createdAt = seq, uid = "u$seq",
    )

    private val lines = runningBalance(listOf(
        m("2022-12-31", MovementType.OPENING, 1_000),
        m("2023-01-28", MovementType.OUT, 100),
        m("2023-01-29", MovementType.IN, 200, cls = 1),
        m("2023-02-11", MovementType.IN, 350, cls = 2, event = 7),
        m("2023-02-11", MovementType.OUT, 280, cls = 2, event = 7),
    ))
    private val classes = listOf(rakitra, vokatra).associateBy { it.id }
    private val events = mapOf(concert.id to concert)

    private fun parts(groups: List<LineGroup>) = groups.map { it.part }

    @Test
    fun byDate_monthsThenDaysInsideAMonth() {
        val months = groupLines(lines, listOf(Grouping.DATE), ViewFilter(), classes, events)
        assertEquals(listOf(YearMonth.of(2023, 2), YearMonth.of(2023, 1), YearMonth.of(2022, 12)),
            months.map { (it.part as GroupPart.Month).month })
        val feb = lines.filter { it.movement.date.monthValue == 2 }
        val days = groupLines(feb, listOf(Grouping.DATE), ViewFilter(Period.Month(YearMonth.of(2023, 2))), classes, events)
        assertEquals(listOf(GroupPart.Day(LocalDate.parse("2023-02-11"))), parts(days))
        assertEquals(70, days.single().totals.net)
    }

    @Test
    fun byClassification_orderedUnclassifiedThenOpening() {
        val groups = groupLines(lines, listOf(Grouping.CLASSIFICATION), ViewFilter(), classes, events)
        assertEquals(listOf(GroupPart.Class(rakitra), GroupPart.Class(vokatra), GroupPart.Class(null), GroupPart.Opening), parts(groups))
        assertEquals(70, groups[1].totals.net)
        // Shares: Rakitra 200 of 550 income; the unclassified expense 100 of 380 expenses.
        assertEquals(200f / 550, groups[0].share, 1e-6f)
        assertEquals(100f / 380, groups[2].share, 1e-6f)
    }

    @Test
    fun byActivity() {
        val groups = groupLines(lines, listOf(Grouping.EVENT), ViewFilter(), classes, events)
        assertEquals(listOf(GroupPart.Activity(concert), GroupPart.Activity(null), GroupPart.Opening), parts(groups))
        assertEquals(2, groups[0].lines.size)
    }

    @Test
    fun levelsNestInClickOrder() {
        // Classification first, then date: each classification holds its months.
        val byClass = groupLines(lines, listOf(Grouping.CLASSIFICATION, Grouping.DATE), ViewFilter(), classes, events)
        assertEquals(GroupPart.Class(rakitra), byClass[0].part)
        assertEquals(listOf(GroupPart.Month(YearMonth.of(2023, 1))), parts(byClass[0].children))
        // Date first, then classification: each month holds its classifications.
        val byDate = groupLines(lines, listOf(Grouping.DATE, Grouping.CLASSIFICATION), ViewFilter(), classes, events)
        assertEquals(GroupPart.Month(YearMonth.of(2023, 2)), byDate[0].part)
        assertEquals(listOf(GroupPart.Class(vokatra)), parts(byDate[0].children))
        assertEquals(listOf(GroupPart.Class(rakitra), GroupPart.Class(null)), parts(byDate[1].children))
        // Share inside a parent: Rakitra is all of January's income.
        assertEquals(1f, byDate[1].children[0].share, 1e-6f)
        // Keys are unique along the path.
        val keys = (byClass.flatten() + byDate.flatten()).map { it.key }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun carriedOverIsNotSplitByClassificationThenActivity() {
        val groups = groupLines(lines, listOf(Grouping.CLASSIFICATION, Grouping.EVENT), ViewFilter(), classes, events)
        val opening = groups.single { it.part == GroupPart.Opening }
        assertEquals(emptyList<LineGroup>(), opening.children)
        assertEquals(null, opening.type)
        // Vokatra › Concert.
        assertEquals(listOf(GroupPart.Activity(concert)), parts(groups[1].children))
    }

    @Test
    fun scaleIsRoundAndCoversTheMax() {
        assertEquals(1_200_000, niceScaleMax(1_200_000))
        assertEquals(1_600_000, niceScaleMax(1_350_000))
        assertEquals(400, niceScaleMax(350))
        assertEquals(4, niceScaleMax(0))
    }
}
