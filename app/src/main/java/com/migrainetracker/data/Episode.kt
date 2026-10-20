package com.migrainetracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class EpisodeType(val label: String) {
    HEADACHE("Headache"),
    MIGRAINE("Migraine"),
}

/** How much the treatment(s) helped. */
@Serializable
enum class Relief(val label: String, val score: Int) {
    NONE("No relief", 0),
    SLIGHT("Slight relief", 1),
    MODERATE("Moderate relief", 2),
    COMPLETE("Complete relief", 3),
}

@Serializable
data class EpisodeUpdate(
    val time: Long,
    val severity: Int,
    val locations: List<String> = emptyList(),
    val notes: String = "",
)

@Serializable
@Entity(tableName = "episodes", indices = [Index("startTime")])
data class Episode(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: EpisodeType = EpisodeType.HEADACHE,
    /** Epoch millis. */
    val startTime: Long,
    /** Epoch millis, or null while the episode is still ongoing. */
    val endTime: Long? = null,
    /** 1 (barely noticeable) .. 10 (worst imaginable). */
    val severity: Int = 5,
    val triggers: List<String> = emptyList(),
    /** Body-map region ids, see [com.migrainetracker.bodymap.BodyRegions]. */
    val locations: List<String> = emptyList(),
    val treatments: List<String> = emptyList(),
    val relief: Relief? = null,
    val notes: String = "",
    @ColumnInfo(defaultValue = "'[]'")
    val updates: List<EpisodeUpdate> = emptyList(),
)

fun Episode.isOngoing(): Boolean = endTime == null

fun Episode.durationMillis(): Long? = endTime?.let { (it - startTime).coerceAtLeast(0) }

/** The first observation remains the episode's original severity and locations. */
fun Episode.progression(): List<EpisodeUpdate> =
    listOf(EpisodeUpdate(startTime, severity, locations, notes)) + updates.sortedBy { it.time }

fun Episode.allLocations(): List<String> = (locations + updates.flatMap { it.locations }).distinct()

fun Episode.latestObservation(): EpisodeUpdate = updates.maxByOrNull { it.time }
    ?: EpisodeUpdate(startTime, severity, locations, notes)

fun Episode.progressionError(now: Long = System.currentTimeMillis()): String? {
    if (endTime != null && endTime < startTime) return "The end time must be after the start time."
    if (severity !in 1..10 || updates.any { it.severity !in 1..10 }) return "Severity must be between 1 and 10."
    if (updates.any { it.time <= startTime }) return "Each update must be after the episode's start time."
    if (updates.any { it.time > now }) return "An update cannot be in the future."
    if (endTime != null && updates.any { it.time > endTime }) return "An update is after the end time. Adjust the update or the episode's end time."
    if (updates.map { it.time }.distinct().size != updates.size) return "Two updates have the same time. Give each update a different time."
    return null
}
