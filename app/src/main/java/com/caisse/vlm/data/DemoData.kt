package com.caisse.vlm.data

import androidx.room.withTransaction
import java.time.LocalDate
import kotlin.random.Random

/**
 * Made-up cash book for the sandbox build (BuildConfig.SANDBOX): a carried-over balance, then about
 * three years of income and expenses, with classifications and activities, to try every screen and the
 * exports without the association's data. Written once, only into an empty database.
 */
object DemoData {
    suspend fun fillIfEmpty(db: AppDatabase) {
        val movements = db.movementDao()
        if (movements.all().isNotEmpty()) return
        val classes = db.classificationDao().all().associateBy { it.name }
        db.withTransaction {
            val concert = db.eventDao().insert(Event(name = "Concert Le Pavé", date = LocalDate.of(2024, 11, 16), closed = true))
            val jobily = db.eventDao().insert(Event(name = "Jobily 40-20", date = LocalDate.of(2025, 8, 23)))
            val zaikabe = db.eventDao().insert(Event(name = "Zaikabe Antsirabe", date = LocalDate.of(2026, 4, 12)))

            val random = Random(67)
            var created = 1_700_000_000_000L
            suspend fun add(date: LocalDate, type: MovementType, amount: Long, label: String, cls: String? = null, event: Long? = null) {
                movements.upsert(
                    Movement(
                        date = date, label = label, type = type, amount = amount,
                        classificationId = cls?.let { classes[it]?.id }, eventId = event,
                        createdAt = created++, updatedAt = 1L, updatedBy = "Demo",
                    ),
                )
            }

            add(LocalDate.of(2022, 12, 31), MovementType.OPENING, 4_115_400, "Solde au 31/12/2022")
            val names = listOf("Sitraka", "Onja", "Nasolo", "Heriniaina", "Riana", "Tinah", "Andrianina")
            var day = LocalDate.of(2023, 1, 7)
            val end = LocalDate.of(2026, 12, 12)
            while (!day.isAfter(end)) {
                val who = names[random.nextInt(names.size)]
                val year = day.year
                val event = when {
                    year == 2024 && day.monthValue in 9..11 -> concert
                    year == 2025 && day.monthValue in 6..8 -> jobily
                    year == 2026 && day.monthValue in 3..4 -> zaikabe
                    else -> null
                }
                add(day, MovementType.IN, (8 + random.nextInt(40)) * 1_000L, "Rakitra samedi ${day.dayOfMonth}/${day.monthValue} ($who)", "Rakitra", event)
                when (random.nextInt(6)) {
                    0 -> add(day, MovementType.OUT, (2 + random.nextInt(10)) * 5_000L, "Saran-dàlana famangiana fiangonana ($who)",
                        "Saran-dàlana famangiana fiangonana", event)
                    1 -> add(day, MovementType.IN, (1 + random.nextInt(10)) * 10_000L, "Dons ($who)", "Fanomezana", event)
                    2 -> add(day, MovementType.OUT, (1 + random.nextInt(4)) * 18_000L,
                        "Remboursement frais transport et repas des choristes pendant la répétition générale ($who)", "Répétition", event)
                    3 -> add(day, MovementType.IN, (1 + random.nextInt(5)) * 25_000L, "Vidina T-shirt x ${1 + random.nextInt(5)} ($who)/mvola", "T-shirt")
                    4 -> add(day, MovementType.OUT, (1 + random.nextInt(6)) * 20_000L, "Vokatra : fividianana ($who)", "Vokatra", event)
                    else -> add(day, MovementType.OUT, 15_000, "Taxi", null, event)
                }
                if (day.monthValue == 12 && day.dayOfMonth <= 7) {
                    add(day, MovementType.IN, 1_200_000L + random.nextInt(800) * 1_000L, "Vokatra ${day.year}", "Vokatra")
                }
                day = day.plusDays(7)
            }
        }
    }
}
