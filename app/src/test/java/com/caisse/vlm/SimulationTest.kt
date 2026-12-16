package com.caisse.vlm

import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.SimLine
import com.caisse.vlm.data.Simulation
import com.caisse.vlm.data.SimulationJson
import com.caisse.vlm.data.SimulationSheet
import com.caisse.vlm.sync.SyncEngine
import org.json.JSONArray
import org.json.JSONObject
import com.caisse.vlm.data.linesFromActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SimulationTest {
    private val tickets = SimLine(id = "t", label = "Tickets", type = MovementType.IN, unitAmount = 5_000, quantity = 150)
    private val donations = SimLine(id = "d", label = "Donations", type = MovementType.IN, unitAmount = 100_000)
    private val sound = SimLine(id = "s", label = "Sound", type = MovementType.OUT, unitAmount = 300_000)
    private val food = SimLine(id = "f", label = "Food", type = MovementType.OUT, unitAmount = 2_000, quantity = 200)
    private val sim = Simulation(id = "x", name = "Concert", lines = listOf(tickets, donations, sound, food))

    @Test
    fun totalsGainAndMargin() {
        assertEquals(850_000, sim.totals.totalIn)
        assertEquals(700_000, sim.totals.totalOut)
        assertEquals(150_000, sim.totals.net)
        assertEquals(150_000f / 850_000, sim.margin!!, 1e-6f)
        assertNull(Simulation(name = "Empty").margin)
    }

    @Test
    fun breakEvenOfAnIncomeSoldByTheUnit() {
        // Expenses 700 000, donations 100 000: 600 000 must come from tickets at 5 000 -> 120.
        assertEquals(120, sim.breakEven(tickets))
        // Rounded up: 1 Ar missing still needs one more ticket.
        val tight = sim.withLine(food.copy(quantity = 200, unitAmount = 2_001))
        assertEquals(121, tight.breakEven(tickets))
        // Donations alone over the expenses: already covered.
        assertEquals(0, sim.withLine(donations.copy(unitAmount = 900_000)).breakEven(tickets))
        assertNull(sim.breakEven(sound))
    }

    @Test
    fun editLines() {
        val more = sim.withLine(tickets.copy(quantity = 200))
        assertEquals(4, more.lines.size)
        assertEquals(1_100_000, more.totals.totalIn)
        assertEquals(3, sim.withoutLine("s").lines.size)
        assertEquals(5, sim.withLine(SimLine(label = "Gift", type = MovementType.OUT, unitAmount = 1)).lines.size)
    }

    @Test
    fun jsonRoundTripAndBrokenEntriesSkipped() {
        val list = listOf(sim.copy(eventUid = "evt-7", updatedBy = "Phone A"), Simulation(id = "y", name = "Blank"))
        assertEquals(list, SimulationJson.decode(SimulationJson.encode(list)))
        assertEquals(emptyList<Simulation>(), SimulationJson.decode("not json"))
        val broken = "[{\"id\":\"a\"}," + SimulationJson.encode(listOf(sim)).removePrefix("[")
        assertEquals(listOf(sim), SimulationJson.decode(broken))
    }

    @Test
    fun sheetRowsRoundTrip() {
        val linked = sim.copy(eventUid = "evt-7")
        val row = SimulationSheet.simulationRow(linked, "Concert")
        assertEquals(150_000L, row.getLong("gain"))
        assertEquals(850_000L, row.getLong("entrees"))
        assertEquals("Concert", row.getString("activite"))
        // What another phone rebuilds from the rows it receives: the simulation, then each line on its own.
        val back = SimulationSheet.simulationFromRow(JSONObject(row.toString()), linked.id, 42, "Phone B", emptyList())!!
        assertEquals(linked.eventUid, back.eventUid)
        assertEquals(linked.name, back.name)
        val lines = linked.lines.map { l ->
            val r = SimulationSheet.lineRow(linked, l)
            assertEquals(l.total, r.getLong("total"))
            val (simUid, line) = SimulationSheet.lineFromRow(JSONObject(r.toString()), l.id, l.updatedAt, l.updatedBy)!!
            assertEquals(linked.id, simUid)
            line
        }
        assertEquals(linked.lines, lines)
        assertNull(SimulationSheet.simulationFromRow(JSONObject().put("nom", ""), "x", 1, "", emptyList()))
        // Unreadable lines are ignored, not the simulation.
        assertNull(SimulationSheet.lineFromRow(JSONObject().put("simulation_uid", "s").put("type", "OPENING").put("prix_unitaire", 5), "l", 1, ""))
        assertNull(SimulationSheet.lineFromRow(JSONObject().put("type", "IN").put("prix_unitaire", 5), "l", 1, ""))
        // Amounts typed in the sheet with spaces are still read.
        assertEquals(5_000L, SimulationSheet.lineFromRow(
            JSONObject().put("simulation_uid", "s").put("type", "IN").put("prix_unitaire", "5 000").put("quantite", 2), "l", 1, "",
        )!!.second.unitAmount)
    }

    @Test
    fun outdatedScriptDetected() {
        assertEquals(true, SyncEngine.knowsTable(JSONObject().put("simulations", JSONArray()), "simulations"))
        assertEquals(false, SyncEngine.knowsTable(JSONObject().put("mouvements", JSONArray()), "simulations"))
    }

    @Test
    fun startFromTheRealFiguresOfAnActivity() {
        val rakitra = Classification(id = 1, name = "Rakitra", kind = ClassificationKind.IN)
        var seq = 0L
        fun m(type: MovementType, amount: Long, cls: Long?, event: Long?) = Movement(
            id = ++seq, date = LocalDate.of(2023, 2, 11), label = "x", type = type, amount = amount,
            classificationId = cls, eventId = event, createdAt = seq, uid = "u$seq",
        )
        val ms = listOf(
            m(MovementType.IN, 300, 1, 7), m(MovementType.IN, 200, 1, 7), m(MovementType.OUT, 80, null, 7),
            m(MovementType.IN, 999, 1, 8), // another activity
        )
        val lines = linesFromActivity(7, ms, listOf(rakitra), "Unclassified")
        assertEquals(listOf("Rakitra" to 500L, "Unclassified" to 80L), lines.map { it.label to it.total })
        assertEquals(listOf(MovementType.IN, MovementType.OUT), lines.map { it.type })
    }
}
