package com.caisse.vlm.data

import androidx.room.withTransaction
import com.caisse.vlm.sync.SyncEngine
import com.caisse.vlm.sync.SyncTables
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Every change made on this phone goes through here: it is saved locally, stamped with this phone's name,
 * and queued for the sheet; [onLocalChange] then asks for a sync.
 */
class CashRepository(
    private val db: AppDatabase,
    val settings: SettingsStore,
    /** Simulations (kept outside the database, synced like the rest). */
    val simulations: SimulationStore,
    private val onLocalChange: () -> Unit,
) {
    private val classificationDao = db.classificationDao()
    private val eventDao = db.eventDao()
    private val movementDao = db.movementDao()
    private val outbox = db.outboxDao()
    private val history = HistoryRecorder(db)

    val sync = SyncEngine(db, settings, simulations, history)

    /** Changes of every item, newest first; of one kind ([entity]) or of one item ([uid]) when given. */
    fun history(entity: HistoryEntity?, uid: String?): Flow<List<HistoryEntry>> {
        val dao = db.historyDao()
        return when {
            entity == null -> dao.observeAll()
            uid == null -> dao.observeEntity(entity)
            else -> dao.observeItem(entity, uid)
        }
    }

    val classifications: Flow<List<Classification>> = classificationDao.observeAll()
    val events: Flow<List<Event>> = eventDao.observeAll()
    val movements: Flow<List<Movement>> = movementDao.observeAll()

    private val device get() = settings.deviceName.value

    private val _viewFilter = MutableStateFlow(ViewFilter(period = Period.decode(settings.period)))

    /** Period, classification and activity shown by every screen (the period is remembered). */
    val viewFilter: StateFlow<ViewFilter> = _viewFilter.asStateFlow()

    fun setViewFilter(f: ViewFilter) {
        settings.period = f.period.encode()
        _viewFilter.value = f
    }

    private suspend fun queue(entity: String, uid: String, op: String = SyncTables.UPSERT) {
        outbox.upsert(OutboxEntry(entity, uid, op, System.currentTimeMillis()))
    }

    /** First launch: the association's usual classifications (same uids on every phone, so no duplicates). */
    suspend fun seedIfNeeded() {
        if (settings.seeded) return
        db.withTransaction {
            if (classificationDao.count() == 0) DefaultClassifications.all.forEach { classificationDao.insert(it) }
        }
        settings.seeded = true
    }

    suspend fun movement(id: Long): Movement? = movementDao.byId(id)

    /**
     * Once: the history written here before the phone id was kept gets it, and the names this phone had
     * then are replaced by its current one (also on what it changed last).
     */
    suspend fun repairDeviceNames() {
        val historyDao = db.historyDao()
        val oldNames = historyDao.legacyLocalDevices()
        if (oldNames.isEmpty()) return
        val current = settings.deviceName.value
        db.withTransaction {
            historyDao.adoptLocal(settings.deviceId)
            historyDao.renameDevice(settings.deviceId, current)
            oldNames.filter { it != current && it.isNotBlank() }.forEach { old ->
                movementDao.renameDevice(old, current)
                classificationDao.renameDevice(old, current)
                eventDao.renameDevice(old, current)
            }
        }
        oldNames.filter { it != current && it.isNotBlank() }.forEach { simulations.renameDevice(it, current) }
    }

    /**
     * Renames this phone: its name is replaced on what it changed last and in its history, here; then a sync
     * lets the sheet rewrite it on all its rows and journal lines, and pass it on to the other phones.
     */
    suspend fun renameDevice(name: String) {
        val old = settings.deviceName.value
        settings.setDeviceName(name)
        val new = settings.deviceName.value
        if (new == old) return
        db.withTransaction {
            movementDao.renameDevice(old, new)
            classificationDao.renameDevice(old, new)
            eventDao.renameDevice(old, new)
            db.historyDao().renameDevice(settings.deviceId, new)
        }
        simulations.renameDevice(old, new)
        onLocalChange()
    }

    suspend fun saveMovement(m: Movement): Long {
        val stamped = m.copy(updatedAt = System.currentTimeMillis(), updatedBy = device)
        val id = db.withTransaction {
            val before = (if (m.id != 0L) movementDao.byId(m.id) else null)?.let { history.snapshot(it) }
            val id = movementDao.upsert(stamped).let { if (it == -1L) stamped.id else it }
            queue(SyncTables.MOVEMENTS, stamped.uid)
            history.record(HistoryEntity.MOVEMENT, stamped.uid, stamped.label, before, history.snapshot(stamped), device, settings.deviceId, stamped.updatedAt)
            id
        }
        onLocalChange()
        return id
    }

    suspend fun deleteMovement(m: Movement) {
        db.withTransaction {
            val before = (movementDao.byId(m.id) ?: m).let { history.snapshot(it) }
            movementDao.deleteById(m.id)
            queue(SyncTables.MOVEMENTS, m.uid, SyncTables.DELETE)
            history.record(HistoryEntity.MOVEMENT, m.uid, m.label, before, null, device, settings.deviceId, System.currentTimeMillis())
        }
        onLocalChange()
    }

    suspend fun saveClassification(c: Classification) {
        val stamped = c.copy(updatedAt = System.currentTimeMillis(), updatedBy = device)
        db.withTransaction {
            val before = if (stamped.id == 0L) null else classificationDao.byId(stamped.id)
            if (stamped.id == 0L) classificationDao.insert(stamped) else classificationDao.update(stamped)
            queue(SyncTables.CLASSIFICATIONS, stamped.uid)
            history.record(HistoryEntity.CLASSIFICATION, stamped.uid, stamped.name, before?.let(HistoryFields::classification),
                HistoryFields.classification(stamped), device, settings.deviceId, stamped.updatedAt)
        }
        onLocalChange()
    }

    /** The movements keep existing, unclassified; they are re-sent so the sheet shows them that way too. */
    suspend fun deleteClassification(c: Classification) {
        db.withTransaction {
            val uids = movementDao.uidsWithClassification(c.id)
            movementDao.touchWithClassification(c.id, System.currentTimeMillis())
            classificationDao.delete(c)
            uids.forEach { queue(SyncTables.MOVEMENTS, it) }
            queue(SyncTables.CLASSIFICATIONS, c.uid, SyncTables.DELETE)
            history.record(HistoryEntity.CLASSIFICATION, c.uid, c.name, HistoryFields.classification(c), null, device, settings.deviceId, System.currentTimeMillis())
        }
        onLocalChange()
    }

    suspend fun saveEvent(e: Event) {
        val stamped = e.copy(updatedAt = System.currentTimeMillis(), updatedBy = device)
        db.withTransaction {
            val before = if (stamped.id == 0L) null else eventDao.byId(stamped.id)
            if (stamped.id == 0L) eventDao.insert(stamped) else eventDao.update(stamped)
            queue(SyncTables.EVENTS, stamped.uid)
            history.record(HistoryEntity.EVENT, stamped.uid, stamped.name, before?.let(HistoryFields::event),
                HistoryFields.event(stamped), device, settings.deviceId, stamped.updatedAt)
        }
        onLocalChange()
    }

    /**
     * Saves a simulation on this phone and queues for the sheet what changed: the simulation itself (name,
     * activity) and each added, modified or removed income / expense line, one by one. Never touches the
     * cash book.
     */
    suspend fun saveSimulation(s: Simulation) {
        val now = System.currentTimeMillis()
        val before = simulations.byId(s.id)
        val oldLines = before?.lines.orEmpty().associateBy { it.id }
        fun SimLine.content() = copy(updatedAt = 0, updatedBy = "")
        val changed = s.lines.filter { l -> oldLines[l.id]?.content() != l.content() }.map { it.id }.toSet()
        val removed = oldLines.keys - s.lines.map { it.id }.toSet()
        val headerChanged = before == null || before.name != s.name || before.eventUid != s.eventUid
        if (!headerChanged && changed.isEmpty() && removed.isEmpty()) return
        val stamped = s.copy(
            updatedAt = if (headerChanged) now else before!!.updatedAt,
            updatedBy = if (headerChanged) device else before!!.updatedBy,
            lines = s.lines.map { if (it.id in changed) it.copy(updatedAt = now, updatedBy = device) else it },
        )
        simulations.put(stamped)
        history.recordChanges(
            HistoryEntity.SIMULATION, s.id, s.name, HistoryRecorder.actionOf(before != null, true),
            HistoryFields.simulationChanges(before, history.eventName(before?.eventUid), stamped, history.eventName(stamped.eventUid)),
            device, settings.deviceId, now,
        )
        // The sheet's row of the simulation shows the totals: sent again (same version) when a line changes.
        queue(SyncTables.SIMULATIONS, s.id)
        // A new name is also written on the lines' rows of the sheet.
        val linesToSend = if (before != null && before.name != s.name) stamped.lines.map { it.id }.toSet() else changed
        linesToSend.forEach { queue(SyncTables.SIMULATION_LINES, it) }
        removed.forEach { queue(SyncTables.SIMULATION_LINES, it, SyncTables.DELETE) }
        onLocalChange()
    }

    /** Deletes a simulation and all its lines, here and in the sheet. */
    suspend fun deleteSimulation(id: String) {
        val s = simulations.byId(id) ?: return
        simulations.remove(id)
        history.recordChanges(
            HistoryEntity.SIMULATION, id, s.name, HistoryAction.DELETE,
            HistoryFields.simulationChanges(s, history.eventName(s.eventUid), null, null), device, settings.deviceId, System.currentTimeMillis(),
        )
        s.lines.forEach { queue(SyncTables.SIMULATION_LINES, it.id, SyncTables.DELETE) }
        queue(SyncTables.SIMULATIONS, id, SyncTables.DELETE)
        onLocalChange()
    }

    suspend fun deleteEvent(e: Event) {
        db.withTransaction {
            val uids = movementDao.uidsWithEvent(e.id)
            movementDao.touchWithEvent(e.id, System.currentTimeMillis())
            eventDao.delete(e)
            uids.forEach { queue(SyncTables.MOVEMENTS, it) }
            queue(SyncTables.EVENTS, e.uid, SyncTables.DELETE)
            history.record(HistoryEntity.EVENT, e.uid, e.name, HistoryFields.event(e), null, device, settings.deviceId, System.currentTimeMillis())
        }
        onLocalChange()
    }
}

/**
 * Classifications found in the association's 2023 sheet. Fixed uids (also used by the sheet's import menu)
 * and an "oldest possible" update time, so any later edit on any phone wins.
 */
object DefaultClassifications {
    private fun c(uid: String, name: String, kind: ClassificationKind, position: Int) =
        Classification(name = name, kind = kind, position = position, uid = uid, updatedAt = 1L, updatedBy = "")

    val all = listOf(
        c("cls-rakitra", "Rakitra", ClassificationKind.IN, 0),
        c("cls-fanomezana", "Fanomezana", ClassificationKind.IN, 1),
        c("cls-vokatra", "Vokatra", ClassificationKind.BOTH, 2),
        c("cls-tshirt", "T-shirt", ClassificationKind.BOTH, 3),
        c("cls-tenue", "Tenue", ClassificationKind.BOTH, 4),
        c("cls-raharaha-sosialy", "Raharaha sosialy", ClassificationKind.OUT, 5),
        c("cls-famangiana", "Saran-dàlana famangiana fiangonana", ClassificationKind.OUT, 6),
        c("cls-zaika", "Saran-dàlana ZAIKA", ClassificationKind.OUT, 7),
        c("cls-fanabeazana", "Fanabeazana sy fampianarana", ClassificationKind.OUT, 8),
        c("cls-fanadiovana", "Fanadiovana", ClassificationKind.OUT, 9),
        c("cls-repetition", "Répétition", ClassificationKind.OUT, 10),
    )
}
