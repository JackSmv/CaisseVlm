package com.caisse.vlm.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassificationDao {
    @Query("SELECT * FROM classifications ORDER BY position, name COLLATE NOCASE")
    fun observeAll(): Flow<List<Classification>>

    @Query("SELECT * FROM classifications")
    suspend fun all(): List<Classification>

    @Query("SELECT * FROM classifications WHERE uid = :uid")
    suspend fun byUid(uid: String): Classification?

    @Query("SELECT * FROM classifications WHERE id = :id")
    suspend fun byId(id: Long): Classification?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(c: Classification): Long

    @Update
    suspend fun update(c: Classification)

    @Delete
    suspend fun delete(c: Classification)

    @Query("SELECT COUNT(*) FROM classifications")
    suspend fun count(): Int

    @Query("UPDATE classifications SET updatedBy = :new WHERE updatedBy = :old")
    suspend fun renameDevice(old: String, new: String)
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY closed, date DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<Event>>

    @Query("SELECT * FROM events")
    suspend fun all(): List<Event>

    @Query("SELECT * FROM events WHERE uid = :uid")
    suspend fun byUid(uid: String): Event?

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun byId(id: Long): Event?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(e: Event): Long

    @Update
    suspend fun update(e: Event)

    @Delete
    suspend fun delete(e: Event)

    @Query("UPDATE events SET updatedBy = :new WHERE updatedBy = :old")
    suspend fun renameDevice(old: String, new: String)
}

@Dao
interface MovementDao {
    @Query("SELECT * FROM movements ORDER BY date, createdAt, id")
    fun observeAll(): Flow<List<Movement>>

    @Query("SELECT * FROM movements")
    suspend fun all(): List<Movement>

    @Query("SELECT * FROM movements WHERE id = :id")
    suspend fun byId(id: Long): Movement?

    @Query("SELECT * FROM movements WHERE uid = :uid")
    suspend fun byUid(uid: String): Movement?

    @Upsert
    suspend fun upsert(m: Movement): Long

    @Query("DELETE FROM movements WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT uid FROM movements WHERE classificationId = :classificationId")
    suspend fun uidsWithClassification(classificationId: Long): List<String>

    @Query("SELECT uid FROM movements WHERE eventId = :eventId")
    suspend fun uidsWithEvent(eventId: Long): List<String>

    @Query("UPDATE movements SET updatedAt = :at WHERE classificationId = :classificationId")
    suspend fun touchWithClassification(classificationId: Long, at: Long)

    @Query("UPDATE movements SET updatedAt = :at WHERE eventId = :eventId")
    suspend fun touchWithEvent(eventId: Long, at: Long)

    @Query("UPDATE movements SET updatedBy = :new WHERE updatedBy = :old")
    suspend fun renameDevice(old: String, new: String)
}

@Dao
interface OutboxDao {
    @Upsert
    suspend fun upsert(e: OutboxEntry)

    @Upsert
    suspend fun upsertAll(e: List<OutboxEntry>)

    @Query("SELECT * FROM outbox ORDER BY queuedAt")
    suspend fun all(): List<OutboxEntry>

    @Query("SELECT COUNT(*) FROM outbox")
    fun observeCount(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM outbox WHERE entity = :entity AND uid = :uid)")
    suspend fun isPending(entity: String, uid: String): Boolean

    /** Removes an entry only if it was not re-queued while it was being sent. */
    @Query("DELETE FROM outbox WHERE entity = :entity AND uid = :uid AND queuedAt = :queuedAt")
    suspend fun remove(entity: String, uid: String, queuedAt: Long)
}
