package com.caisse.vlm.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** What a history entry is about. */
enum class HistoryEntity { MOVEMENT, CLASSIFICATION, EVENT, SIMULATION }

/** Creation, modification or deletion. */
enum class HistoryAction { CREATE, UPDATE, DELETE }

/**
 * One change of a movement, classification, activity or simulation, kept on this phone: made here, or
 * received from the sheet (made on another phone, [remote]). Never synced: the sheet has its own "journal" tab.
 */
@Entity(tableName = "history", indices = [Index(value = ["entity", "uid"]), Index("at")])
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entity: HistoryEntity,
    /** uid of the movement, classification, activity or simulation. */
    val uid: String,
    val action: HistoryAction,
    /** When the change was made (1 or less: imported from the old sheet, date unknown). */
    val at: Long,
    /** Name of the phone that made it. */
    val device: String,
    /** Label / name of the item at that time. */
    val title: String,
    /** The fields that changed, as JSON (see [FieldChange]): every field for a creation or a deletion. */
    val changes: String,
    val remote: Boolean = false,
    /** Id of the phone that made it (its name is updated when the phone is renamed). */
    @ColumnInfo(defaultValue = "") val deviceId: String = "",
    /** Amount of the movement after the change (before it, for a deletion); null for other items. */
    val amount: Long? = null,
) {
    val fieldChanges: List<FieldChange> get() = FieldChange.decode(changes)
}

/**
 * A field before and after a change (null: absent / empty). [field] is one of the keys of [HistoryFields];
 * values are raw (amount in Ariary, ISO date, enum name, "qty|unit|label" for a simulation line), formatted
 * on screen in the current language.
 */
data class FieldChange(val field: String, val before: String?, val after: String?) {
    companion object {
        fun encode(list: List<FieldChange>): String = JSONArray().apply {
            list.forEach { c ->
                put(JSONObject().put("f", c.field).put("b", c.before ?: JSONObject.NULL).put("a", c.after ?: JSONObject.NULL))
            }
        }.toString()

        fun decode(text: String): List<FieldChange> {
            val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                fun s(k: String) = if (o.isNull(k)) null else o.optString(k)
                FieldChange(o.optString("f"), s("b"), s("a"))
            }
        }
    }
}

/** Field keys of the history, and the snapshot of each kind of item. */
object HistoryFields {
    const val TYPE = "type"
    const val AMOUNT = "amount"
    const val LABEL = "label"
    const val DATE = "date"
    const val CLASSIFICATION = "classification"
    const val EVENT = "event"
    const val NAME = "name"
    const val KIND = "kind"
    const val CLOSED = "closed"
    /** A planned income of a simulation: value "quantity|unit amount|label". */
    const val LINE_IN = "line_in"
    /** A planned expense of a simulation. */
    const val LINE_OUT = "line_out"

    fun movement(m: Movement, classification: String?, event: String?): Map<String, String?> = linkedMapOf(
        TYPE to m.type.name,
        AMOUNT to m.amount.toString(),
        LABEL to m.label.ifBlank { null },
        DATE to m.date.toString(),
        CLASSIFICATION to classification,
        EVENT to event,
    )

    fun classification(c: Classification): Map<String, String?> = linkedMapOf(NAME to c.name, KIND to c.kind.name)

    fun event(e: Event): Map<String, String?> = linkedMapOf(NAME to e.name, DATE to e.date?.toString(), CLOSED to e.closed.toString())

    /** Name and activity of a simulation (its lines are compared one by one, see [simulationChanges]). */
    fun simulation(s: Simulation, event: String?): Map<String, String?> = linkedMapOf(NAME to s.name, EVENT to event)

    fun line(l: SimLine): String = "${l.quantity}|${l.unitAmount}|${l.label}"

    fun lineField(l: SimLine): String = if (l.type == MovementType.OUT) LINE_OUT else LINE_IN

    /** Fields that differ ([before] null: creation, every field of [after]; [after] null: deletion). */
    fun diff(before: Map<String, String?>?, after: Map<String, String?>?): List<FieldChange> {
        val keys = (before?.keys.orEmpty() + after?.keys.orEmpty()).distinct()
        return keys.mapNotNull { k ->
            val b = before?.get(k)?.ifEmpty { null }
            val a = after?.get(k)?.ifEmpty { null }
            if (b == a) null else FieldChange(k, b, a)
        }
    }

    /** Changes of a simulation: name, activity, then each added, modified or removed line. */
    fun simulationChanges(before: Simulation?, beforeEvent: String?, after: Simulation?, afterEvent: String?): List<FieldChange> {
        val header = diff(before?.let { simulation(it, beforeEvent) }, after?.let { simulation(it, afterEvent) })
        val old = before?.lines.orEmpty().associateBy { it.id }
        val new = after?.lines.orEmpty().associateBy { it.id }
        val lines = (old.keys + new.keys).distinct().mapNotNull { id ->
            val b = old[id]
            val a = new[id]
            val bv = b?.let(::line)
            val av = a?.let(::line)
            when {
                b != null && a != null && bv == av && b.type == a.type -> null
                b != null && a != null && b.type != a.type -> FieldChange(lineField(a), null, av) // moved side: shown as new
                else -> FieldChange(lineField(a ?: b!!), bv, av)
            }
        }
        return header + lines
    }
}

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(e: HistoryEntry): Long

    @Query("SELECT * FROM history ORDER BY at DESC, id DESC")
    fun observeAll(): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history WHERE entity = :entity ORDER BY at DESC, id DESC")
    fun observeEntity(entity: HistoryEntity): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history WHERE entity = :entity AND uid = :uid ORDER BY at DESC, id DESC")
    fun observeItem(entity: HistoryEntity, uid: String): Flow<List<HistoryEntry>>

    /** Names this phone had in the entries written before the phone id was kept (version 3). */
    @Query("SELECT DISTINCT device FROM history WHERE deviceId = '' AND remote = 0")
    suspend fun legacyLocalDevices(): List<String>

    @Query("UPDATE history SET deviceId = :deviceId WHERE deviceId = '' AND remote = 0")
    suspend fun adoptLocal(deviceId: String)

    /** A phone was renamed. */
    @Query("UPDATE history SET device = :name WHERE deviceId = :deviceId AND device != :name")
    suspend fun renameDevice(deviceId: String, name: String)
}

/**
 * Writes the history. Snapshots must be taken before the change is saved (names of the classification
 * and activity as they were), then [record] compares them with the new version.
 */
class HistoryRecorder(db: AppDatabase) {
    private val dao = db.historyDao()
    private val classificationDao = db.classificationDao()
    private val eventDao = db.eventDao()

    suspend fun snapshot(m: Movement): Map<String, String?> = HistoryFields.movement(
        m,
        m.classificationId?.let { classificationDao.byId(it)?.name },
        m.eventId?.let { eventDao.byId(it)?.name },
    )

    suspend fun eventName(uid: String?): String? = uid?.let { eventDao.byUid(it)?.name }

    /**
     * Records the change from [before] to [after] (null before: creation; null after: deletion).
     * A modification that changed nothing visible is not recorded.
     */
    suspend fun record(
        entity: HistoryEntity, uid: String, title: String,
        before: Map<String, String?>?, after: Map<String, String?>?,
        device: String, deviceId: String, at: Long, remote: Boolean = false,
    ) = recordChanges(
        entity, uid, title, actionOf(before != null, after != null), HistoryFields.diff(before, after), device, deviceId, at, remote,
        amount = (after ?: before)?.get(HistoryFields.AMOUNT)?.toLongOrNull(),
    )

    suspend fun recordChanges(
        entity: HistoryEntity, uid: String, title: String, action: HistoryAction,
        changes: List<FieldChange>, device: String, deviceId: String, at: Long, remote: Boolean = false, amount: Long? = null,
    ) {
        if (action == HistoryAction.UPDATE && changes.isEmpty()) return
        dao.insert(HistoryEntry(
            entity = entity, uid = uid, action = action, at = at, device = device, deviceId = deviceId,
            title = title, changes = FieldChange.encode(changes), remote = remote, amount = amount,
        ))
    }

    companion object {
        fun actionOf(existed: Boolean, exists: Boolean): HistoryAction = when {
            !existed -> HistoryAction.CREATE
            !exists -> HistoryAction.DELETE
            else -> HistoryAction.UPDATE
        }
    }
}
