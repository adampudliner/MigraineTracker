package com.migrainetracker

import com.migrainetracker.analytics.Analytics
import com.migrainetracker.bodymap.BodyRegions
import com.migrainetracker.bodymap.Pt
import com.migrainetracker.bodymap.ViewKind
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeType
import com.migrainetracker.data.Relief
import com.migrainetracker.export.BackupCodec
import com.migrainetracker.export.BackupException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneOffset

class CoreTest {
    private val hour = 3_600_000L
    private val base = 1_760_000_000_000L

    private val sample = listOf(
        Episode(1, EpisodeType.MIGRAINE, base, base + 4 * hour, 8, listOf("Stress", "Lack of sleep"), listOf("left_temple", "left_eye"), listOf("Triptan"), Relief.COMPLETE, "aura"),
        Episode(2, EpisodeType.HEADACHE, base + 48 * hour, base + 50 * hour, 4, listOf("Stress"), listOf("right_back_neck"), listOf("Ibuprofen"), Relief.SLIGHT),
        Episode(3, EpisodeType.HEADACHE, base + 96 * hour, null, 3, emptyList(), listOf("top_head"), emptyList()),
    )

    @Test
    fun backupRoundTrip() {
        val bytes = BackupCodec.encode(sample, "secret-pw".toCharArray())
        val decoded = BackupCodec.decode(bytes, "secret-pw".toCharArray())
        assertEquals(sample, decoded.episodes)
    }

    @Test
    fun backupWrongPasswordAndTamperingRejected() {
        val bytes = BackupCodec.encode(sample, "secret-pw".toCharArray())
        try { BackupCodec.decode(bytes, "wrong-pw".toCharArray()); fail() } catch (_: BackupException) {}
        val tampered = bytes.copyOf().also { it[it.size - 20] = (it[it.size - 20] + 1).toByte() }
        try { BackupCodec.decode(tampered, "secret-pw".toCharArray()); fail() } catch (_: BackupException) {}
        try { BackupCodec.decode("not a backup".toByteArray(), "x".toCharArray()); fail() } catch (_: BackupException) {}
    }

    @Test
    fun analyticsComputesDurationsTriggersLocations() {
        val a = Analytics.compute(sample, ZoneOffset.UTC, now = base + 100 * hour)
        assertEquals(3, a.total)
        assertEquals(1, a.migraines)
        assertEquals(1, a.ongoing)
        assertEquals(2, a.duration.count)
        assertEquals(3 * hour, a.duration.avg)
        assertEquals(4 * hour, a.duration.max)
        assertEquals("Stress", a.triggers.first().label)
        assertEquals(2, a.triggers.first().count)
        assertEquals(3 * hour, a.triggers.first().avgDuration)
        assertEquals(1, a.locationCounts["left_temple"])
        assertEquals(listOf(1, 1, 0, 1), a.sides.map { it.count })
        assertEquals(3.0, a.treatments.first { it.label == "Triptan" }.avgRelief!!, 0.0)
        assertEquals(3, a.months.last().total)
    }

    @Test
    fun bodyMapHitTesting() {
        val front = BodyRegions.view(ViewKind.FRONT)
        // Viewer-left on the front view is the patient's right.
        assertEquals("right_temple", front.hitTest(Pt(32f, 25f)))
        assertEquals("left_forehead", front.hitTest(Pt(55f, 20f)))
        assertEquals("right_top_head", front.hitTest(Pt(45f, 8f)))
        assertEquals("left_top_head", front.hitTest(Pt(55f, 8f)))
        assertEquals("left_top_head", BodyRegions.view(ViewKind.BACK).hitTest(Pt(45f, 8f)))
        assertEquals("left_top_head", BodyRegions.view(ViewKind.LEFT).hitTest(Pt(52f, 8f)))
        assertEquals("right_top_head", BodyRegions.view(ViewKind.RIGHT).hitTest(Pt(48f, 8f)))
        assertEquals("left_front_neck", front.hitTest(Pt(55f, 68f)))
        assertNull(front.hitTest(Pt(2f, 2f)))
        val back = BodyRegions.view(ViewKind.BACK)
        assertEquals("left_base_skull", back.hitTest(Pt(40f, 50f)))
        assertEquals("upper_spine", back.hitTest(Pt(50f, 110f)))
        val right = BodyRegions.view(ViewKind.RIGHT)
        assertEquals("right_ear", right.hitTest(Pt(46f, 36f)))
        assertEquals("right_back_neck", right.hitTest(Pt(40f, 70f)))
        // Every region id used by the views has a human-readable label.
        val ids = BodyRegions.views.values.flatMap { v -> v.layers.flatMap { l -> l.areas.map { it.regionId } } }.toSet()
        assertTrue(ids.all { it in BodyRegions.labels })
    }

    @Test
    fun legacyTopOfHeadIsSplitIntoBothSides() {
        assertEquals(
            listOf("left_eye", "right_top_head", "left_top_head"),
            BodyRegions.upgradeIds(listOf("left_eye", "top_head", "left_top_head")),
        )
        assertEquals(listOf("left_eye"), BodyRegions.upgradeIds(listOf("left_eye")))
    }
}
