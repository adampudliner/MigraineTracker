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

@Database(entities = [Episode::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao

    companion object {
        // Stored in the app's private data directory (/data/data/<pkg>/databases),
        // which the Android sandbox makes inaccessible to every other app.
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "episodes.db").build()
    }
}
