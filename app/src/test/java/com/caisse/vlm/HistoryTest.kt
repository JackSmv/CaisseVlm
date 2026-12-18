package com.caisse.vlm

import com.caisse.vlm.data.DateFilter
import com.caisse.vlm.data.ChangeFilter
import com.caisse.vlm.data.FieldChange
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.HistoryEntry
import com.caisse.vlm.data.HistoryGrouping
import com.caisse.vlm.data.HistoryPart
import com.caisse.vlm.data.HistorySearch
import com.caisse.vlm.data.groupHistory
import java.time.ZoneOffset
import com.caisse.vlm.data.HistoryAction
import com.caisse.vlm.data.HistoryFields
import com.caisse.vlm.data.HistoryRecorder
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.SimLine
import com.caisse.vlm.data.Simulation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HistoryTest {
    private val m = Movement(date = LocalDate.of(2026, 3, 2), label = "Rakitra", type = MovementType.IN, amount = 25_000)

    @Test
    fun creationListsEveryFilledField() {
        val changes = HistoryFields.diff(null, HistoryFields.movement(m, "Rakitra", null))
        assertEquals(listOf("type", "amount", "label", "date", "classification"), changes.map { it.field })
        assertTrue(changes.all { it.before == null && it.after != null })
    }

    @Test
    fun modificationListsOnlyWhatChanged() {
        val before = HistoryFields.movement(m, "Rakitra", null)
        val after = HistoryFields.movement(m.copy(amount = 30_000), null, "Concert")
        assertEquals(
            listOf(
                FieldChange("amount", "25000", "30000"),
                FieldChange("classification", "Rakitra", null),
                FieldChange("event", null, "Concert"),
            ),
            HistoryFields.diff(before, after),
        )
        assertTrue(HistoryFields.diff(before, before).isEmpty())
    }

    @Test
    fun deletionKeepsTheLastVersion() {
        val changes = HistoryFields.diff(HistoryFields.movement(m, null, null), null)
        assertTrue(changes.all { it.after == null })
        assertEquals("25000", changes.first { it.field == "amount" }.before)
    }

    @Test
    fun simulationLinesAddedChangedRemoved() {
        val hall = SimLine(id = "h", label = "Hall", type = MovementType.OUT, unitAmount = 50_000)
        val tickets = SimLine(id = "t", label = "Tickets", type = MovementType.IN, unitAmount = 5_000, quantity = 100)
        val food = SimLine(id = "f", label = "Food", type = MovementType.OUT, unitAmount = 2_000, quantity = 10)
        val before = Simulation(id = "s", name = "Concert", lines = listOf(hall, tickets))
        val after = before.copy(name = "Concert 2027", lines = listOf(hall, tickets.copy(quantity = 150), food))
        assertEquals(
            listOf(
                FieldChange("name", "Concert", "Concert 2027"),
                FieldChange("line_in", "100|5000|Tickets", "150|5000|Tickets"),
                FieldChange("line_out", null, "10|2000|Food"),
            ),
            HistoryFields.simulationChanges(before, null, after, null),
        )
        assertEquals(
            listOf(FieldChange("line_out", "1|50000|Hall", null)),
            HistoryFields.simulationChanges(before, null, before.withoutLine("h"), null),
        )
    }

    @Test
    fun changesSurviveJson() {
        val list = listOf(FieldChange("label", "a|b", null), FieldChange("amount", null, "1"))
        assertEquals(list, FieldChange.decode(FieldChange.encode(list)))
    }

    @Test
    fun action() {
        assertEquals(HistoryAction.CREATE, HistoryRecorder.actionOf(existed = false, exists = true))
        assertEquals(HistoryAction.UPDATE, HistoryRecorder.actionOf(existed = true, exists = true))
        assertEquals(HistoryAction.DELETE, HistoryRecorder.actionOf(existed = true, exists = false))
    }

    @Test
    fun dateFilter() {
        val utc = java.time.ZoneOffset.UTC
        fun at(d: String) = java.time.LocalDate.parse(d).atTime(15, 0).toInstant(utc).toEpochMilli()
        val list = listOf(entry(1, at("2026-12-17"), "A", 1, "X"), entry(2, at("2026-12-18"), "B", 1, "X"),
            entry(3, at("2025-03-02"), "C", 1, "X"), entry(4, 0, "D", 1, "X"))
        fun titles(d: DateFilter) = list.filter { HistorySearch(dates = d).matches(it, utc) }.map { it.title }
        assertEquals(listOf("A", "B", "C", "D"), titles(DateFilter.All))
        assertEquals(listOf("B"), titles(DateFilter.Day(java.time.LocalDate.parse("2026-12-18"))))
        assertEquals(listOf("C"), titles(DateFilter.Year(2025)))
        assertEquals(listOf("A", "B"), titles(DateFilter.Range(java.time.LocalDate.parse("2026-01-01"), java.time.LocalDate.parse("2026-12-18"))))
        assertTrue(HistorySearch(dates = DateFilter.Year(2025)).isActive)
    }

    private fun entry(id: Long, at: Long, title: String, amount: Long?, device: String, vararg changes: FieldChange,
                      action: HistoryAction = HistoryAction.UPDATE) =
        HistoryEntry(id = id, entity = HistoryEntity.MOVEMENT, uid = "u$id", action = action, at = at, device = device,
            title = title, changes = FieldChange.encode(changes.toList()), amount = amount)

    private val day1 = LocalDate.of(2026, 12, 17).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 3_600_000
    private val day2 = day1 + 86_400_000
    private val entries = listOf(
        entry(4, day2 + 2, "Rakitra", 38_000, "Trésorier", FieldChange("amount", "40000", "38000")),
        entry(3, day2 + 1, "Dons", 10_000, "Phone B", FieldChange("label", "Don", "Dons")),
        entry(2, day1 + 1, "Rakitra", 40_000, "Trésorier", FieldChange("amount", "38000", "40000")),
        entry(1, 1, "Taxi", 15_000, "Phone B", FieldChange("amount", null, "15000"), action = HistoryAction.CREATE),
    )

    @Test
    fun searchTitleDeviceValueAndAmountWithSpaces() {
        assertEquals(listOf(4L, 2L), entries.filter(HistorySearch("rakitra")::matches).map { it.id })
        assertEquals(listOf(3L, 1L), entries.filter(HistorySearch("phone b")::matches).map { it.id })
        assertEquals(listOf(3L), entries.filter(HistorySearch("don")::matches).map { it.id })
        assertEquals(listOf(4L, 2L), entries.filter(HistorySearch("38 000")::matches).map { it.id })
    }

    @Test
    fun filtersByChangedFieldAndPhone() {
        // A creation is not an amount "change".
        assertEquals(listOf(4L, 2L), entries.filter(HistorySearch(changes = setOf(ChangeFilter.AMOUNT))::matches).map { it.id })
        assertEquals(listOf(3L), entries.filter(HistorySearch(changes = setOf(ChangeFilter.LABEL))::matches).map { it.id })
        assertEquals(listOf(4L, 3L, 2L, 1L), entries.filter(HistorySearch(changes = ChangeFilter.entries.toSet())::matches).map { it.id })
        assertEquals(listOf(3L), entries.filter(HistorySearch(changes = setOf(ChangeFilter.LABEL), device = "Phone B")::matches).map { it.id })
        assertEquals(listOf(1L), entries.filter(HistorySearch(changes = setOf(ChangeFilter.CREATED))::matches).map { it.id })
        assertTrue(entries.none(HistorySearch(changes = setOf(ChangeFilter.DELETED))::matches))
        // Several ticked: any of them.
        assertEquals(listOf(3L, 1L), entries.filter(HistorySearch(changes = setOf(ChangeFilter.CREATED, ChangeFilter.LABEL))::matches).map { it.id })
    }

    @Test
    fun groupsNestInTheOrderChosen() {
        val byDate = groupHistory(entries, listOf(HistoryGrouping.DATE), ZoneOffset.UTC)
        assertEquals(listOf(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 17), null), byDate.map { (it.part as HistoryPart.Day).date })

        val byLabelThenDate = groupHistory(entries, listOf(HistoryGrouping.LABEL, HistoryGrouping.DATE), ZoneOffset.UTC)
        assertEquals(listOf("Dons", "Rakitra", "Taxi"), byLabelThenDate.map { (it.part as HistoryPart.Label).label })
        val rakitra = byLabelThenDate[1]
        assertEquals(2, rakitra.children.size)
        assertEquals(listOf(4L), rakitra.children[0].entries.map { it.id })

        val byAmount = groupHistory(entries + entry(5, day2, "Rakitra", null, "x", FieldChange("name", "a", "b")),
            listOf(HistoryGrouping.AMOUNT), ZoneOffset.UTC)
        assertEquals(listOf(40_000L, 38_000L, 15_000L, 10_000L, null), byAmount.map { (it.part as HistoryPart.Amount).amount })
    }
}
