package com.caisse.vlm.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun dateToString(d: LocalDate?): String? = d?.toString()

    @TypeConverter
    fun stringToDate(s: String?): LocalDate? = s?.let(LocalDate::parse)
}

/**
 * Local database: the phone's copy of the cash book, usable offline.
 * Schema changes must come with a real migration (the data is the association's accounts).
 */
@Database(
    entities = [Classification::class, Event::class, Movement::class, OutboxEntry::class, HistoryEntry::class],
    version = 3,
    // 2: change history (new table only). 3: id of the phone and amount in the history.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun classificationDao(): ClassificationDao
    abstract fun eventDao(): EventDao
    abstract fun movementDao(): MovementDao
    abstract fun outboxDao(): OutboxDao
    abstract fun historyDao(): HistoryDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "caisse.db").build()
    }
}
