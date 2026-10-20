package com.migrainetracker

import com.migrainetracker.analytics.Analytics
import com.migrainetracker.data.Converters
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeUpdate
import com.migrainetracker.data.allLocations
import com.migrainetracker.data.latestObservation
import com.migrainetracker.data.progression
import com.migrainetracker.data.progressionError
import com.migrainetracker.export.BackupCodec
import com.migrainetracker.export.BackupException
import com.migrainetracker.export.ReportGenerator
import com.migrainetracker.ui.editor.EditorState
import com.migrainetracker.ui.editor.toEpisode
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset

class ProgressionTest {
    private val start = 1_760_000_000_000L
    private val hour = 3_600_000L
    private val earlier = EpisodeUpdate(start + hour, 8, listOf("right_temple", "left_eye"), "Moved right")
    private val later = EpisodeUpdate(start + 2 * hour, 3, listOf("right_temple"), "Rest helped")
    private val episode = Episode(
        id = 12, startTime = start, endTime = start + 3 * hour, severity = 5,
        locations = listOf("left_eye"), notes = "Initial notes", updates = listOf(later, earlier),
    )

    @Test
    fun observationsAreChronologicalWithoutReplacingInitialState() {
        assertEquals(listOf(start, earlier.time, later.time), episode.progression().map { it.time })
        assertEquals(5, episode.progression().first().severity)
        assertEquals("Initial notes", episode.progression().first().notes)
        assertEquals(later, episode.latestObservation())
        assertEquals(listOf("left_eye", "right_temple"), episode.allLocations())
        assertNull(episode.progressionError())
    }

    @Test
    fun updateTimesAndSeverityAreValidated() {
        assertNotNull(episode.copy(updates = listOf(earlier.copy(time = start))).progressionError())
        assertNotNull(episode.copy(updates = listOf(earlier.copy(time = start - 1))).progressionError())
        assertNotNull(episode.copy(endTime = earlier.time - 1).progressionError())
        assertNotNull(episode.copy(updates = listOf(earlier, earlier)).progressionError())
        assertNotNull(episode.copy(updates = listOf(earlier.copy(severity = 0))).progressionError())
        assertNotNull(episode.copy(updates = listOf(earlier.copy(severity = 11))).progressionError())
        assertNotNull(episode.progressionError(now = start))
        assertNull(episode.copy(endTime = later.time).progressionError())
        assertNull(episode.copy(endTime = null).progressionError())
        assertNull(episode.copy(updates = emptyList()).progressionError())
    }

    @Test
    fun analyticsCountsAnEpisodeOnceAndIncludesAllLocations() {
        val a = Analytics.compute(listOf(episode), ZoneOffset.UTC, start + 4 * hour)
        assertEquals(1, a.total)
        assertEquals(3 * hour, a.duration.avg)
        assertEquals(5.0, a.avgSeverity!!, 0.0)
        assertEquals(mapOf("left_eye" to 1, "right_temple" to 1), a.locationCounts)
        assertEquals(listOf(0, 0, 1, 0), a.sides.map { it.count })
        assertEquals(1, a.locations.first { it.key == "right_temple" }.count)
    }

    @Test
    fun backupAndRoomConvertersPreserveUpdatesIncludingNotes() {
        val password = "testing-updates".toCharArray()
        val decoded = BackupCodec.decode(BackupCodec.encode(listOf(episode), password), password)
        assertEquals(2, decoded.version)
        assertEquals(episode, decoded.episodes.single())
        val converter = Converters()
        assertEquals(episode.updates, converter.toUpdates(converter.fromUpdates(episode.updates)))
        assertEquals(emptyList<EpisodeUpdate>(), converter.toUpdates("[]"))
    }

    @Test
    fun oldBackupsHaveNoUpdatesAndRemainReadable() {
        val json = """{"format":"headache-tracker-backup","version":1,"exportedAt":$start,"episodes":[{"startTime":$start,"severity":6,"locations":["left_eye"]}]}"""
        val password = "old-backup".toCharArray()
        val file = BackupCodec.decode(BackupCodec.encrypt(json.toByteArray(), password), password)
        assertEquals(6, file.episodes.single().severity)
        assertTrue(file.episodes.single().updates.isEmpty())
    }

    @Test(expected = BackupException::class)
    fun invalidProgressionInBackupIsRejectedBeforeImport() {
        val password = "invalid-backup".toCharArray()
        val bytes = BackupCodec.encode(listOf(episode.copy(endTime = start)), password)
        BackupCodec.decode(bytes, password)
    }

    @Test
    fun csvIncludesEveryUpdateAndEscapesNotes() {
        val withNotes = episode.copy(updates = listOf(later.copy(notes = "Rest, then \"sleep\"\nHelped"), earlier))
        val out = ByteArrayOutputStream()
        ReportGenerator.writeCsv(out, listOf(withNotes))
        val csv = out.toString("UTF-8")
        assertTrue(csv.contains("\"Update count\""))
        assertTrue(csv.contains("\"2\","))
        assertTrue(csv.indexOf("Moved right") < csv.indexOf("Rest, then"))
        assertTrue(csv.contains("8/10 | Right temple; Behind left eye"))
        assertTrue(csv.contains("Rest, then \"\"sleep\"\"\nHelped"))
    }

    @Test
    fun doctorReportProgressionRowsAreChronologicalAndRespectNotesSetting() {
        val rows = ReportGenerator.progressionRows(episode, includeNotes = true)
        assertEquals(3, rows.size)
        assertTrue(rows.first().first().endsWith("(start)"))
        assertEquals(listOf("5/10", "8/10", "3/10"), rows.map { it[2] })
        assertEquals(listOf("Initial notes", "Moved right", "Rest helped"), rows.map { it[4] })
        assertEquals("Right temple", rows.last()[3])
        val privateRows = ReportGenerator.progressionRows(episode, includeNotes = false)
        assertTrue(privateRows.all { it.size == 4 })
        assertEquals(rows.map { it.take(4) }, privateRows)
    }

    @Test
    fun editorKeepsUpdatesWhenChangingOtherEpisodeFields() {
        val saved = EditorState(start = start, ended = true, end = episode.endTime!!, updates = episode.updates, severity = 4)
            .toEpisode(episode.id)
        assertEquals(episode.id, saved.id)
        assertEquals(listOf(earlier, later), saved.updates)
        assertEquals(4, saved.severity)
    }
}
