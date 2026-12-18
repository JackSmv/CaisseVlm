package com.caisse.vlm.sync

import androidx.room.withTransaction
import com.caisse.vlm.R
import com.caisse.vlm.data.AppDatabase
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.HistoryAction
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.HistoryFields
import com.caisse.vlm.data.HistoryRecorder
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.OutboxEntry
import com.caisse.vlm.data.SettingsStore
import com.caisse.vlm.data.SimulationSheet
import com.caisse.vlm.data.SimulationStore
import com.caisse.vlm.data.Simulation
import com.caisse.vlm.i18n.L10n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Google Sheet tab names (also the outbox entity names). Data contract with Code.gs: never rename. */
object SyncTables {
    const val CLASSIFICATIONS = "classifications"
    const val EVENTS = "activites"
    const val MOVEMENTS = "mouvements"
    /** Simulations of activities: shared, but never part of the cash book. */
    const val SIMULATIONS = "simulations"
    /** Each planned income and expense of a simulation, synced one by one. */
    const val SIMULATION_LINES = "simulation_lignes"

    const val UPSERT = "upsert"
    const val DELETE = "delete"
}

data class SyncStatus(
    val running: Boolean = false,
    val lastSyncAt: Long = 0,
    val lastError: String? = null,
    /** Last attempt without a connection: changes stay queued until internet is back. */
    val offline: Boolean = false,
    /** The sheet's script predates the simulations: they are not shared until Code.gs is updated. */
    val outdatedScript: Boolean = false,
)

sealed interface SyncResult {
    /** [outdatedScript]: the sheet's script does not know the simulations yet (they stay queued). */
    data class Success(val sent: Int, val received: Int, val outdatedScript: Boolean = false) : SyncResult
    data object NotConfigured : SyncResult
    data class Failure(val message: String) : SyncResult
}

/**
 * "Offline first" sync with the Google Sheet:
 * 1. every pending local change is sent;
 * 2. the server keeps the most recent version of each row and returns what changed elsewhere;
 * 3. those rows are applied locally, unless a local change of the same row is still pending.
 */
class SyncEngine(
    private val db: AppDatabase,
    private val settings: SettingsStore,
    private val simulations: SimulationStore,
    private val history: HistoryRecorder = HistoryRecorder(db),
    private val api: SyncApi = HttpSyncApi(),
) {
    private val mutex = Mutex()
    private val outbox = db.outboxDao()
    private val classificationDao = db.classificationDao()
    private val eventDao = db.eventDao()
    private val movementDao = db.movementDao()
    private val historyDao = db.historyDao()

    private val _status = MutableStateFlow(SyncStatus(lastSyncAt = settings.lastSyncAt))
    val status: StateFlow<SyncStatus> = _status.asStateFlow()
    val pendingCount: Flow<Int> = outbox.observeCount()

    /** Changes to send, or a new name of this phone the sheet does not know yet. */
    suspend fun hasPending(): Boolean = outbox.all().isNotEmpty() || settings.sentDeviceName != settings.deviceName.value

    suspend fun sync(): SyncResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val config = settings.syncConfig.value
            if (!config.isConfigured) return@withContext SyncResult.NotConfigured
            _status.update { it.copy(running = true) }
            try {
                if (!settings.initialUploadDone) queueEverything()
                if (!simulations.linesUploaded) queueSimulations()
                val pending = outbox.all()
                val changes = JSONArray()
                pending.forEach { e -> buildChange(e)?.let(changes::put) }

                val deviceName = settings.deviceName.value
                val request = JSONObject()
                    .put("key", config.secret)
                    .put("deviceId", settings.deviceId)
                    .put("deviceName", deviceName)
                    .put("since", settings.lastRev)
                    .put("changes", changes)
                val response = api.exchange(config.scriptUrl, request)
                if (!response.optBoolean("ok")) throw SyncException(serverError(response.optString("error")))

                // A script deployed before the simulations ignores them: keep them queued until it is updated.
                val rows = response.optJSONObject("rows") ?: JSONObject()
                val outdated = !knowsTable(rows, SyncTables.SIMULATIONS) || !knowsTable(rows, SyncTables.SIMULATION_LINES)
                // Sent: remove only the entries that were not modified again in the meantime.
                pending.filterNot { outdated && it.entity in SIMULATION_TABLES }
                    .forEach { outbox.remove(it.entity, it.uid, it.queuedAt) }
                if (!outdated) simulations.linesUploaded = true
                val received = applyRemote(rows)
                // Phones renamed since: their new name in the history.
                response.optJSONObject("devices")?.let { devices ->
                    devices.keys().forEach { id -> devices.optString(id).takeIf { it.isNotBlank() }?.let { historyDao.renameDevice(id, it) } }
                }

                settings.lastRev = response.getLong("rev")
                settings.initialUploadDone = true
                settings.sentDeviceName = deviceName
                settings.lastSyncAt = System.currentTimeMillis()
                _status.value = SyncStatus(lastSyncAt = settings.lastSyncAt, outdatedScript = outdated)
                SyncResult.Success(pending.size, received, outdated)
            } catch (e: Exception) {
                val message = (e as? SyncException)?.message ?: (e.message ?: e.javaClass.simpleName)
                val offline = (e as? SyncException)?.offline == true
                _status.update { it.copy(running = false, lastError = message, offline = offline) }
                SyncResult.Failure(message)
            }
        }
    }

    /** First upload to a sheet: all local data is queued. */
    private suspend fun queueEverything() {
        val now = System.currentTimeMillis()
        val entries = buildList {
            classificationDao.all().forEach { add(OutboxEntry(SyncTables.CLASSIFICATIONS, it.uid, SyncTables.UPSERT, now)) }
            eventDao.all().forEach { add(OutboxEntry(SyncTables.EVENTS, it.uid, SyncTables.UPSERT, now)) }
            movementDao.all().forEach { add(OutboxEntry(SyncTables.MOVEMENTS, it.uid, SyncTables.UPSERT, now)) }
        }.filterNot { outbox.isPending(it.entity, it.uid) }
        outbox.upsertAll(entries)
        queueSimulations()
    }

    // ---------- Upload ----------

    /** Every simulation and each of its lines (first upload, or simulations made before lines were synced one by one). */
    private suspend fun queueSimulations() {
        val now = System.currentTimeMillis()
        outbox.upsertAll(buildList {
            simulations.all.value.forEach { s ->
                add(OutboxEntry(SyncTables.SIMULATIONS, s.id, SyncTables.UPSERT, now))
                s.lines.forEach { add(OutboxEntry(SyncTables.SIMULATION_LINES, it.id, SyncTables.UPSERT, now)) }
            }
        }.filterNot { outbox.isPending(it.entity, it.uid) })
    }

    private suspend fun buildChange(e: OutboxEntry): JSONObject? {
        val change = JSONObject().put("table", e.entity).put("uid", e.uid)
        if (e.op == SyncTables.DELETE) return change.put("op", SyncTables.DELETE).put("updatedAt", e.queuedAt)
        val (updatedAt, data) = when (e.entity) {
            SyncTables.CLASSIFICATIONS -> classificationDao.byUid(e.uid)?.let { c ->
                c.updatedAt to JSONObject().put("nom", c.name).put("type", c.kind.name).put("ordre", c.position)
            }
            SyncTables.EVENTS -> eventDao.byUid(e.uid)?.let { a ->
                a.updatedAt to JSONObject().put("nom", a.name).put("date", a.date?.toString() ?: "").put("cloturee", a.closed)
            }
            SyncTables.MOVEMENTS -> movementDao.byUid(e.uid)?.let { m ->
                val c = m.classificationId?.let { classificationDao.byId(it) }
                val a = m.eventId?.let { eventDao.byId(it) }
                m.updatedAt to JSONObject()
                    .put("date", m.date.toString())
                    .put("libelle", m.label)
                    .put("type", m.type.name)
                    .put("entree", if (m.type == MovementType.OUT) "" else m.amount)
                    .put("sortie", if (m.type == MovementType.OUT) m.amount else "")
                    .put("classification", c?.name ?: "").put("classification_uid", c?.uid ?: "")
                    .put("activite", a?.name ?: "").put("activite_uid", a?.uid ?: "")
                    .put("cree_ms", m.createdAt)
            }
            SyncTables.SIMULATIONS -> simulations.byId(e.uid)?.let { s ->
                s.updatedAt to SimulationSheet.simulationRow(s, s.eventUid?.let { eventDao.byUid(it)?.name })
            }
            SyncTables.SIMULATION_LINES -> simulations.line(e.uid)?.let { (s, l) -> l.updatedAt to SimulationSheet.lineRow(s, l) }
            else -> null
        } ?: return null // the row no longer exists: its deletion is queued too
        return change.put("op", SyncTables.UPSERT).put("updatedAt", updatedAt).put("data", data)
    }

    // ---------- Download ----------

    /** Applies received rows in dependency order. Returns the number of rows applied. */
    private suspend fun applyRemote(rows: JSONObject): Int = db.withTransaction {
        var count = 0
        rows.forEachRow(SyncTables.CLASSIFICATIONS) { if (applyClassification(it)) count++ }
        rows.forEachRow(SyncTables.EVENTS) { if (applyEvent(it)) count++ }
        rows.forEachRow(SyncTables.MOVEMENTS) { if (applyMovement(it)) count++ }
        // Simulations before their lines: a line needs its simulation.
        rows.forEachRow(SyncTables.SIMULATIONS) { if (applySimulation(it)) count++ }
        rows.forEachRow(SyncTables.SIMULATION_LINES) { if (applySimulationLine(it)) count++ }
        count
    }

    private suspend fun applySimulation(r: Remote): Boolean {
        val local = simulations.byId(r.uid)
        if (!shouldApply(SyncTables.SIMULATIONS, r, local?.updatedAt)) return false
        if (r.deleted) return local?.let {
            simulations.remove(it.id)
            recordSimulation(r, it, null)
            true
        } ?: false
        // Only the simulation itself: its lines keep their own versions.
        val s = SimulationSheet.simulationFromRow(r.json, r.uid, r.updatedAt, r.device, local?.lines.orEmpty()) ?: return false
        simulations.put(s)
        recordSimulation(r, local, s)
        return true
    }

    private suspend fun applySimulationLine(r: Remote): Boolean {
        val local = simulations.line(r.uid)?.second
        if (!shouldApply(SyncTables.SIMULATION_LINES, r, local?.updatedAt)) return false
        if (r.deleted) return local?.let {
            val owner = simulations.line(it.id)?.first
            simulations.removeLine(it.id)
            owner?.let { s -> recordSimulation(r, s, s.withoutLine(it.id), lineOnly = true) }
            true
        } ?: false
        val (simulationUid, line) = SimulationSheet.lineFromRow(r.json, r.uid, r.updatedAt, r.device) ?: return false
        // A line of a simulation deleted on this phone stays deleted.
        val owner = simulations.byId(simulationUid) ?: return false
        simulations.putLine(simulationUid, line)
        recordSimulation(r, owner, owner.withLine(line), lineOnly = true)
        return true
    }

    /** History of a simulation changed on another phone (a line change is a modification of its simulation). */
    private suspend fun recordSimulation(r: Remote, before: Simulation?, after: Simulation?, lineOnly: Boolean = false) {
        val s = after ?: before ?: return
        history.recordChanges(
            HistoryEntity.SIMULATION, s.id, s.name,
            if (lineOnly) HistoryAction.UPDATE else HistoryRecorder.actionOf(before != null, after != null),
            HistoryFields.simulationChanges(before, history.eventName(before?.eventUid), after, history.eventName(after?.eventUid)),
            r.device, r.deviceId, r.updatedAt, remote = true,
        )
    }

    private class Remote(val json: JSONObject) {
        val uid: String = json.optString("uid")
        val deleted: Boolean = json.optBoolean("supprime")
        val updatedAt: Long = json.optLong("maj_ms")
        val device: String = json.optString("appareil")
        val deviceId: String = json.optString("appareil_id")

        fun str(key: String) = json.optString(key).takeIf { it.isNotEmpty() && it != "null" }

        /** Sheet boolean (true/false, "TRUE"/"FALSE", "VRAI"/"FAUX", 1/0). */
        fun bool(key: String): Boolean = when (val v = json.opt(key)) {
            is Boolean -> v
            is String -> v.trim().lowercase() in setOf("true", "vrai", "1", "oui")
            is Number -> v.toInt() != 0
            else -> false
        }
    }

    /** Overwrite the local version? Not if a local change is pending, nor if the local one is more recent. */
    private suspend fun shouldApply(table: String, r: Remote, localUpdatedAt: Long?): Boolean {
        if (r.uid.isEmpty() || outbox.isPending(table, r.uid)) return false
        return localUpdatedAt == null || r.updatedAt >= localUpdatedAt
    }

    private suspend fun applyClassification(r: Remote): Boolean {
        val local = classificationDao.byUid(r.uid)
        if (!shouldApply(SyncTables.CLASSIFICATIONS, r, local?.updatedAt)) return false
        if (r.deleted) return local?.let {
            classificationDao.delete(it)
            history.record(HistoryEntity.CLASSIFICATION, it.uid, it.name, HistoryFields.classification(it), null, r.device, r.deviceId, r.updatedAt, true)
            true
        } ?: false
        val c = Classification(
            id = local?.id ?: 0,
            name = r.str("nom") ?: return false,
            kind = runCatching { ClassificationKind.valueOf(r.str("type") ?: "") }.getOrDefault(ClassificationKind.BOTH),
            position = r.json.optInt("ordre"),
            uid = r.uid, updatedAt = r.updatedAt, updatedBy = r.device,
        )
        if (local == null) classificationDao.insert(c) else classificationDao.update(c)
        history.record(HistoryEntity.CLASSIFICATION, c.uid, c.name, local?.let(HistoryFields::classification),
            HistoryFields.classification(c), r.device, r.deviceId, r.updatedAt, true)
        return true
    }

    private suspend fun applyEvent(r: Remote): Boolean {
        val local = eventDao.byUid(r.uid)
        if (!shouldApply(SyncTables.EVENTS, r, local?.updatedAt)) return false
        if (r.deleted) return local?.let {
            eventDao.delete(it)
            history.record(HistoryEntity.EVENT, it.uid, it.name, HistoryFields.event(it), null, r.device, r.deviceId, r.updatedAt, true)
            true
        } ?: false
        val e = Event(
            id = local?.id ?: 0,
            name = r.str("nom") ?: return false,
            date = r.str("date")?.let { parseDate(it) },
            closed = r.bool("cloturee"),
            uid = r.uid, updatedAt = r.updatedAt, updatedBy = r.device,
        )
        if (local == null) eventDao.insert(e) else eventDao.update(e)
        history.record(HistoryEntity.EVENT, e.uid, e.name, local?.let(HistoryFields::event), HistoryFields.event(e), r.device, r.deviceId, r.updatedAt, true)
        return true
    }

    private suspend fun applyMovement(r: Remote): Boolean {
        val local = movementDao.byUid(r.uid)
        if (!shouldApply(SyncTables.MOVEMENTS, r, local?.updatedAt)) return false
        val before = local?.let { history.snapshot(it) }
        if (r.deleted) return local?.let {
            movementDao.deleteById(it.id)
            history.record(HistoryEntity.MOVEMENT, it.uid, it.label, before, null, r.device, r.deviceId, r.updatedAt, true)
            true
        } ?: false
        val date = r.str("date")?.let { parseDate(it) } ?: return false
        val type = runCatching { MovementType.valueOf(r.str("type") ?: "") }.getOrNull() ?: return false
        val amount = toAriary(r.json.opt(if (type == MovementType.OUT) "sortie" else "entree")) ?: return false
        val m = Movement(
            id = local?.id ?: 0,
            date = date,
            label = r.str("libelle") ?: "",
            type = type,
            amount = amount,
            classificationId = r.str("classification_uid")?.let { classificationDao.byUid(it)?.id },
            eventId = r.str("activite_uid")?.let { eventDao.byUid(it)?.id },
            createdAt = r.json.optLong("cree_ms").takeIf { it > 0 } ?: local?.createdAt ?: r.updatedAt,
            uid = r.uid, updatedAt = r.updatedAt, updatedBy = r.device,
        )
        movementDao.upsert(m)
        history.record(HistoryEntity.MOVEMENT, m.uid, m.label, before, history.snapshot(m), r.device, r.deviceId, r.updatedAt, true)
        return true
    }

    private suspend fun JSONObject.forEachRow(table: String, block: suspend (Remote) -> Unit) {
        val arr = optJSONArray(table) ?: return
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { block(Remote(it)) }
    }

    companion object {
        private val SIMULATION_TABLES = setOf(SyncTables.SIMULATIONS, SyncTables.SIMULATION_LINES)

        /** The script returns every tab it knows, even empty: a missing one means an older script. */
        fun knowsTable(rows: JSONObject, table: String): Boolean = rows.has(table)

        fun serverError(error: String): String = when (error) {
            "", "Unknown server error" -> L10n.string(R.string.sync_unknown_server_error)
            "Invalid secret key" -> L10n.string(R.string.sync_bad_key)
            "Unreadable request" -> L10n.string(R.string.sync_bad_request)
            else -> error
        }

        fun parseDate(s: String): LocalDate? = runCatching { LocalDate.parse(s.take(10)) }.getOrNull()

        /** Whole Ariary from a sheet cell (number or text, decimals rounded). */
        fun toAriary(value: Any?): Long? = when (value) {
            null, JSONObject.NULL -> null
            else -> runCatching {
                BigDecimal(value.toString().filterNot { it.isWhitespace() || it == '\u00A0' || it == '\u202F' }.replace(',', '.'))
                    .setScale(0, RoundingMode.HALF_UP).toLong()
            }.getOrNull()?.takeIf { it >= 0 }
        }
    }
}
