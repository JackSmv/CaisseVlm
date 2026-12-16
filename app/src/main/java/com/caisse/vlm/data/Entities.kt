package com.caisse.vlm.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

/** Direction of a cash movement. */
enum class MovementType {
    /** Money received ("Entrée"). */
    IN,

    /** Money paid out ("Sortie"). */
    OUT,

    /**
     * Balance carried forward ("Solde au 31/12/2022"): sets the starting point of the cash box.
     * Counted in the running balance, never in the income totals.
     */
    OPENING,
}

/** Which movements a classification applies to. */
enum class ClassificationKind {
    IN, OUT, BOTH;

    fun accepts(type: MovementType) = when (this) {
        BOTH -> type != MovementType.OPENING
        IN -> type == MovementType.IN
        OUT -> type == MovementType.OUT
    }
}

/** Classification of a movement ("Rakitra", "Vokatra", "Raharaha sosialy"…), shared through the sheet. */
@Entity(tableName = "classifications", indices = [Index(value = ["uid"], unique = true)])
data class Classification(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: ClassificationKind,
    val position: Int = 0,
    val uid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val updatedBy: String = "",
)

/**
 * An activity of the association (concert, "Vokatra", "Zaikabe", trip…). Movements can be attached to it
 * to see what the activity brought in and cost.
 */
@Entity(tableName = "events", indices = [Index(value = ["uid"], unique = true)])
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val date: LocalDate? = null,
    /** Finished activities are hidden from the entry form but stay in reports. */
    val closed: Boolean = false,
    val uid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val updatedBy: String = "",
)

/** One line of the cash book. Amounts are whole Ariary. */
@Entity(
    tableName = "movements",
    foreignKeys = [
        ForeignKey(Classification::class, ["id"], ["classificationId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(Event::class, ["id"], ["eventId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("classificationId"), Index("eventId"), Index("date"), Index(value = ["uid"], unique = true)],
)
data class Movement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    val label: String,
    val type: MovementType,
    val amount: Long,
    val classificationId: Long? = null,
    val eventId: Long? = null,
    /** Creation time: orders the movements of a same day identically on every phone. */
    val createdAt: Long = System.currentTimeMillis(),
    val uid: String = UUID.randomUUID().toString(),
    val updatedAt: Long = System.currentTimeMillis(),
    val updatedBy: String = "",
) {
    /** Effect on the cash balance. */
    val signedAmount: Long get() = if (type == MovementType.OUT) -amount else amount
}

/** A local change still to be sent to the sheet. */
@Entity(tableName = "outbox", primaryKeys = ["entity", "uid"])
data class OutboxEntry(
    val entity: String,
    val uid: String,
    val op: String,
    val queuedAt: Long,
)
