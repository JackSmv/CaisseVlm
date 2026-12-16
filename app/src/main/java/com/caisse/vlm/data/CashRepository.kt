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
    private val onLocalChange: () -> Unit,
) {
    private val classificationDao = db.classificationDao()
    private val eventDao = db.eventDao()
    private val movementDao = db.movementDao()
    private val outbox = db.outboxDao()

    val sync = SyncEngine(db, settings)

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

    suspend fun saveMovement(m: Movement): Long {
        val stamped = m.copy(updatedAt = System.currentTimeMillis(), updatedBy = device)
        val id = db.withTransaction {
            val id = movementDao.upsert(stamped).let { if (it == -1L) stamped.id else it }
            queue(SyncTables.MOVEMENTS, stamped.uid)
            id
        }
        onLocalChange()
        return id
    }

    suspend fun deleteMovement(m: Movement) {
        db.withTransaction {
            movementDao.deleteById(m.id)
            queue(SyncTables.MOVEMENTS, m.uid, SyncTables.DELETE)
        }
        onLocalChange()
    }

    suspend fun saveClassification(c: Classification) {
        val stamped = c.copy(updatedAt = System.currentTimeMillis(), updatedBy = device)
        db.withTransaction {
            if (stamped.id == 0L) classificationDao.insert(stamped) else classificationDao.update(stamped)
            queue(SyncTables.CLASSIFICATIONS, stamped.uid)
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
        }
        onLocalChange()
    }

    suspend fun saveEvent(e: Event) {
        val stamped = e.copy(updatedAt = System.currentTimeMillis(), updatedBy = device)
        db.withTransaction {
            if (stamped.id == 0L) eventDao.insert(stamped) else eventDao.update(stamped)
            queue(SyncTables.EVENTS, stamped.uid)
        }
        onLocalChange()
    }

    suspend fun deleteEvent(e: Event) {
        db.withTransaction {
            val uids = movementDao.uidsWithEvent(e.id)
            movementDao.touchWithEvent(e.id, System.currentTimeMillis())
            eventDao.delete(e)
            uids.forEach { queue(SyncTables.MOVEMENTS, it) }
            queue(SyncTables.EVENTS, e.uid, SyncTables.DELETE)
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
