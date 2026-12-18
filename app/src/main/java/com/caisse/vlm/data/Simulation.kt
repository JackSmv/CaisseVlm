package com.caisse.vlm.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * One planned line of a simulation: [quantity] × [unitAmount] Ariary, income ([MovementType.IN]) or
 * expense ([MovementType.OUT]). E.g. 150 tickets × 5 000 Ar, or 1 × 300 000 Ar of sound system.
 * Synced on its own (one row of the sheet's "simulation_lignes" tab): two phones editing two lines of the
 * same simulation do not overwrite each other.
 */
data class SimLine(
    /** Also the sync uid. */
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val type: MovementType,
    val unitAmount: Long,
    val quantity: Int = 1,
    /** Order inside the simulation. */
    val position: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val updatedBy: String = "",
) {
    val total: Long get() = unitAmount * quantity
}

/**
 * A what-if budget of an activity: planned income and expenses. Never written to the cash book (no
 * movement), but shared with the other phones through the sheet ("simulations" for the simulation,
 * "simulation_lignes" for each income and expense). [eventUid] links it to a real activity (uid: the same
 * on every phone), to compare the plan with what happened.
 */
data class Simulation(
    /** Also the sync uid. */
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val eventUid: String? = null,
    /** In [SimLine.position] order. */
    val lines: List<SimLine> = emptyList(),
    /** Last change of the simulation itself (name, activity); each line has its own. */
    val updatedAt: Long = System.currentTimeMillis(),
    /** Name of the phone that made the last change. */
    val updatedBy: String = "",
) {
    val totals: Totals
        get() = Totals(
            totalIn = lines.filter { it.type == MovementType.IN }.sumOf { it.total },
            totalOut = lines.filter { it.type == MovementType.OUT }.sumOf { it.total },
        )

    /** Gain over income (0.25 = 25 % of what comes in is kept); null without income. */
    val margin: Float? get() = totals.let { t -> if (t.totalIn > 0) t.net.toFloat() / t.totalIn else null }

    /** Most recent change, of the simulation or of one of its lines. */
    val lastChange: Pair<Long, String>
        get() = (lines.map { it.updatedAt to it.updatedBy } + (updatedAt to updatedBy)).maxBy { it.first }

    /** Position for a line added at the end. */
    val nextPosition: Int get() = (lines.maxOfOrNull { it.position } ?: -1) + 1

    /**
     * Break-even of an income line: the quantity of it needed for income to cover the expenses, the other
     * lines unchanged (e.g. how many tickets must be sold). Null for an expense or a free unit.
     */
    fun breakEven(line: SimLine): Int? {
        if (line.type != MovementType.IN || line.unitAmount <= 0) return null
        val t = totals
        val missing = t.totalOut - (t.totalIn - line.total)
        if (missing <= 0) return 0
        return ((missing + line.unitAmount - 1) / line.unitAmount).toInt()
    }

    /** Adds or replaces [line] (same id), lines kept in position order. */
    fun withLine(line: SimLine): Simulation {
        val i = lines.indexOfFirst { it.id == line.id }
        val list = if (i < 0) lines + line else lines.toMutableList().also { it[i] = line }
        return copy(lines = list.sortedBy { it.position })
    }

    fun withoutLine(id: String): Simulation = copy(lines = lines.filterNot { it.id == id })
}

/**
 * Lines taken from what an activity really brought in and cost: one line per side and classification
 * (named after it, [unclassified] for the rest), quantity 1. A starting point to plan the next edition.
 */
fun linesFromActivity(
    eventId: Long,
    movements: List<Movement>,
    classifications: List<Classification>,
    unclassified: String,
): List<SimLine> {
    val names = classifications.associate { it.id to it.name }
    return movements.filter { it.eventId == eventId && it.type != MovementType.OPENING }
        .groupBy { it.type to it.classificationId }
        .map { (key, ms) ->
            SimLine(label = key.second?.let(names::get) ?: unclassified, type = key.first, unitAmount = ms.sumOf { it.amount })
        }
        .sortedWith(compareBy({ it.type }, { -it.total }))
        .mapIndexed { i, l -> l.copy(position = i) }
}

/** Local storage format of the simulations (this phone's copy). */
object SimulationJson {
    private fun line(l: SimLine) = JSONObject()
        .put("id", l.id).put("label", l.label).put("type", l.type.name).put("unit", l.unitAmount).put("qty", l.quantity)
        .put("pos", l.position).put("updatedAt", l.updatedAt).put("updatedBy", l.updatedBy)

    fun encode(list: List<Simulation>): String = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                s.eventUid?.let { put("eventUid", it) }
                put("updatedAt", s.updatedAt)
                put("updatedBy", s.updatedBy)
                put("lines", JSONArray().apply { s.lines.forEach { put(line(it)) } })
            })
        }
    }.toString()

    /** Reads [encode]'s output; unreadable entries are skipped, never the whole list. */
    fun decode(text: String?): List<Simulation> {
        if (text.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            runCatching {
                val o = array.getJSONObject(i)
                val updatedAt = o.optLong("updatedAt")
                val lines = o.optJSONArray("lines") ?: JSONArray()
                Simulation(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    eventUid = o.optString("eventUid").ifEmpty { null },
                    updatedAt = updatedAt,
                    updatedBy = o.optString("updatedBy"),
                    lines = (0 until lines.length()).mapNotNull { j ->
                        runCatching {
                            val l = lines.getJSONObject(j)
                            SimLine(
                                id = l.getString("id"),
                                label = l.getString("label"),
                                type = MovementType.valueOf(l.getString("type")),
                                unitAmount = l.getLong("unit"),
                                quantity = l.optInt("qty", 1).coerceAtLeast(1),
                                position = l.optInt("pos", j),
                                // Lines saved before they had their own date take the simulation's.
                                updatedAt = l.optLong("updatedAt", updatedAt),
                                updatedBy = l.optString("updatedBy"),
                            )
                        }.getOrNull()
                    }.sortedBy { it.position },
                )
            }.getOrNull()
        }
    }
}

/**
 * Rows of the sheet's "simulations" and "simulation_lignes" tabs. Data contract with Code.gs: never
 * rename. Totals and names of the parent are for the people who read the sheet; the app reads back the
 * other columns.
 */
object SimulationSheet {
    const val SIMULATIONS_NAME = "nom"
    const val ACTIVITY = "activite"
    const val ACTIVITY_UID = "activite_uid"
    const val INCOME = "entrees"
    const val EXPENSES = "depenses"
    const val GAIN = "gain"

    const val LINE_SIMULATION_UID = "simulation_uid"
    const val LINE_SIMULATION = "simulation"
    const val LINE_TYPE = "type"
    const val LINE_LABEL = "libelle"
    const val LINE_UNIT = "prix_unitaire"
    const val LINE_QTY = "quantite"
    const val LINE_TOTAL = "total"
    const val LINE_POSITION = "ordre"

    fun simulationRow(s: Simulation, activityName: String?): JSONObject {
        val t = s.totals
        return JSONObject()
            .put(SIMULATIONS_NAME, s.name)
            .put(ACTIVITY, activityName ?: "")
            .put(ACTIVITY_UID, s.eventUid ?: "")
            .put(INCOME, t.totalIn)
            .put(EXPENSES, t.totalOut)
            .put(GAIN, t.net)
    }

    fun lineRow(s: Simulation, l: SimLine): JSONObject = JSONObject()
        .put(LINE_SIMULATION_UID, s.id)
        .put(LINE_SIMULATION, s.name)
        .put(LINE_TYPE, l.type.name)
        .put(LINE_LABEL, l.label)
        .put(LINE_UNIT, l.unitAmount)
        .put(LINE_QTY, l.quantity)
        .put(LINE_TOTAL, l.total)
        .put(LINE_POSITION, l.position)

    private fun JSONObject.text(key: String) = optString(key).takeIf { it.isNotBlank() && it != "null" }

    /** Simulation of a received row (its lines come separately: [lines] keeps the ones already known). */
    fun simulationFromRow(row: JSONObject, uid: String, updatedAt: Long, device: String, lines: List<SimLine>): Simulation? {
        val name = row.text(SIMULATIONS_NAME) ?: return null
        return Simulation(id = uid, name = name, eventUid = row.text(ACTIVITY_UID), lines = lines, updatedAt = updatedAt, updatedBy = device)
    }

    /** Simulation uid and line of a received row; null when the row cannot be read. */
    fun lineFromRow(row: JSONObject, uid: String, updatedAt: Long, device: String): Pair<String, SimLine>? {
        val simulationUid = row.text(LINE_SIMULATION_UID) ?: return null
        val type = runCatching { MovementType.valueOf(row.text(LINE_TYPE) ?: "") }.getOrNull()
            ?.takeIf { it != MovementType.OPENING } ?: return null
        val unit = com.caisse.vlm.sync.SyncEngine.toAriary(row.opt(LINE_UNIT)) ?: return null
        val qty = row.optInt(LINE_QTY, 1).coerceAtLeast(1)
        return simulationUid to SimLine(
            id = uid, label = row.text(LINE_LABEL) ?: "", type = type, unitAmount = unit, quantity = qty,
            position = row.optInt(LINE_POSITION), updatedAt = updatedAt, updatedBy = device,
        )
    }
}

/**
 * Simulations kept on this phone (outside the cash book database). Changes made here go through
 * [CashRepository], which queues them for the sheet; rows received from the sheet are written directly.
 */
class SimulationStore(context: Context) {
    private val prefs = context.getSharedPreferences("simulations", Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(SimulationJson.decode(prefs.getString(KEY, null)))

    /** Most recently changed first. */
    val all: StateFlow<List<Simulation>> = _all.asStateFlow()

    /** The previous versions sent lines inside the simulation: they must be sent once, one by one. */
    var linesUploaded: Boolean
        get() = prefs.getBoolean(KEY_LINES_UPLOADED, false)
        set(v) = prefs.edit { putBoolean(KEY_LINES_UPLOADED, v) }

    fun byId(id: String): Simulation? = _all.value.firstOrNull { it.id == id }

    /** A line and its simulation. */
    fun line(id: String): Pair<Simulation, SimLine>? =
        _all.value.firstNotNullOfOrNull { s -> s.lines.firstOrNull { it.id == id }?.let { s to it } }

    @Synchronized
    fun put(s: Simulation) = write(listOf(s) + _all.value.filterNot { it.id == s.id })

    @Synchronized
    fun remove(id: String) = write(_all.value.filterNot { it.id == id })

    /** Adds or replaces a line of [simulationId] (a line moved to another simulation leaves the old one). */
    @Synchronized
    fun putLine(simulationId: String, line: SimLine) {
        val s = byId(simulationId) ?: return
        write(_all.value.map {
            when (it.id) {
                s.id -> it.withLine(line)
                else -> it.withoutLine(line.id)
            }
        })
    }

    @Synchronized
    fun removeLine(lineId: String) = write(_all.value.map { it.withoutLine(lineId) })

    /** This phone was renamed: its name on the simulations and lines it changed last. */
    @Synchronized
    fun renameDevice(old: String, new: String) = write(_all.value.map { s ->
        s.copy(
            updatedBy = if (s.updatedBy == old) new else s.updatedBy,
            lines = s.lines.map { if (it.updatedBy == old) it.copy(updatedBy = new) else it },
        )
    })

    private fun write(list: List<Simulation>) {
        val sorted = list.sortedByDescending { it.lastChange.first }
        prefs.edit { putString(KEY, SimulationJson.encode(sorted)) }
        _all.value = sorted
    }

    private companion object {
        const val KEY = "list"
        const val KEY_LINES_UPLOADED = "lines_uploaded"
    }
}
