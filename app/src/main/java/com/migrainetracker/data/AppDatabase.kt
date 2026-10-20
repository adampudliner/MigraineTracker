package com.migrainetracker.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.migrainetracker.bodymap.BodyRegions
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter
    fun fromList(value: List<String>): String = Json.encodeToString(value)

    @TypeConverter
    fun toList(value: String): List<String> =
        if (value.isBlank()) emptyList() else Json.decodeFromString(value)

    @TypeConverter
    fun fromUpdates(value: List<EpisodeUpdate>): String = Json.encodeToString(value)

    @TypeConverter
    fun toUpdates(value: String): List<EpisodeUpdate> = Json.decodeFromString(value)
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes ORDER BY startTime DESC")
    fun observeAll(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes ORDER BY startTime DESC")
    suspend fun getAll(): List<Episode>

    @Query("SELECT * FROM episodes WHERE id = :id")
    suspend fun getById(id: Long): Episode?

    @Insert
    suspend fun insert(episode: Episode): Long

    @Insert
    suspend fun insertAll(episodes: List<Episode>)

    @Update
    suspend fun update(episode: Episode)

    @Delete
    suspend fun delete(episode: Episode)

    @Query("DELETE FROM episodes")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(episodes: List<Episode>) {
        deleteAll()
        insertAll(episodes)
    }
}

@Database(entities = [Episode::class], version = 3, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN updates TEXT NOT NULL DEFAULT '[]'")
            }
        }

        /** v2 split the "top of head" region into left and right halves. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val converters = Converters()
                val updates = mutableListOf<Pair<Long, String>>()
                db.query("SELECT id, locations FROM episodes WHERE locations LIKE '%\"${BodyRegions.LEGACY_TOP_HEAD}\"%'").use { c ->
                    while (c.moveToNext()) {
                        val upgraded = BodyRegions.upgradeIds(converters.toList(c.getString(1)))
                        updates += c.getLong(0) to converters.fromList(upgraded)
                    }
                }
                for ((id, json) in updates) {
                    db.execSQL("UPDATE episodes SET locations = ? WHERE id = ?", arrayOf<Any>(json, id))
                }
            }
        }

        // Stored in the app's private data directory (/data/data/<pkg>/databases),
        // which the Android sandbox makes inaccessible to every other app.
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "episodes.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
