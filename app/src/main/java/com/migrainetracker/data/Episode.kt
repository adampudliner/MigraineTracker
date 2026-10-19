package com.migrainetracker.data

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
)

fun Episode.isOngoing(): Boolean = endTime == null

fun Episode.durationMillis(): Long? = endTime?.let { (it - startTime).coerceAtLeast(0) }
