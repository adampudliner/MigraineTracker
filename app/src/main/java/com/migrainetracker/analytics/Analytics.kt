package com.migrainetracker.analytics

import com.migrainetracker.bodymap.BodyArea
import com.migrainetracker.bodymap.BodyRegions
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeType
import com.migrainetracker.data.allLocations
import com.migrainetracker.data.durationMillis
import java.time.DayOfWeek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class DateRange(val label: String, val days: Long?) {
    DAYS_30("30 days", 30),
    DAYS_90("90 days", 90),
    YEAR("1 year", 365),
    ALL("All time", null);

    fun filter(episodes: List<Episode>, now: Long = System.currentTimeMillis()): List<Episode> =
        if (days == null) episodes else episodes.filter { it.startTime >= now - days * 86_400_000L }
}

data class DurationStats(val count: Int, val avg: Long?, val median: Long?, val min: Long?, val max: Long?) {
    companion object {
        fun of(durations: List<Long>): DurationStats {
            if (durations.isEmpty()) return DurationStats(0, null, null, null, null)
            val s = durations.sorted()
            val median = if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
            return DurationStats(s.size, s.average().toLong(), median, s.first(), s.last())
        }
    }
}

/** Stats for one trigger / location / treatment value. */
data class GroupStat(
    val key: String,
    val label: String,
    val count: Int,
    val share: Double,
    val avgSeverity: Double?,
    val avgDuration: Long?,
    val avgRelief: Double? = null,
)

data class Bucket(val label: String, val count: Int)

data class MonthStat(val month: YearMonth, val headaches: Int, val migraines: Int) {
    val total get() = headaches + migraines
}

data class AnalyticsResult(
    val total: Int,
    val headaches: Int,
    val migraines: Int,
    val ongoing: Int,
    val firstStart: Long?,
    val lastStart: Long?,
    val episodesPerMonth: Double?,
    val avgSeverity: Double?,
    val avgSeverityHeadache: Double?,
    val avgSeverityMigraine: Double?,
    val duration: DurationStats,
    val durationHeadache: DurationStats,
    val durationMigraine: DurationStats,
    val severityBuckets: List<Bucket>,
    val triggers: List<GroupStat>,
    val locations: List<GroupStat>,
    val locationCounts: Map<String, Int>,
    val bodyAreas: List<Bucket>,
    val sides: List<Bucket>,
    val treatments: List<GroupStat>,
    val months: List<MonthStat>,
    val timeOfDay: List<Bucket>,
    val dayOfWeek: List<Bucket>,
)

object Analytics {

    fun compute(
        episodes: List<Episode>,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Long = System.currentTimeMillis(),
    ): AnalyticsResult {
        val total = episodes.size
        val byType = episodes.groupBy { it.type }
        val headaches = byType[EpisodeType.HEADACHE].orEmpty()
        val migraines = byType[EpisodeType.MIGRAINE].orEmpty()

        val first = episodes.minOfOrNull { it.startTime }
        val last = episodes.maxOfOrNull { it.startTime }
        val perMonth = first?.let {
            val spanDays = ((now - it) / 86_400_000.0).coerceAtLeast(30.0)
            total / (spanDays / 30.4375)
        }

        fun avgSev(list: List<Episode>) = list.takeIf { it.isNotEmpty() }?.map { it.severity }?.average()
        fun durStats(list: List<Episode>) = DurationStats.of(list.mapNotNull { it.durationMillis() })

        val severityBuckets = listOf(
            Bucket("Mild (1–3)", episodes.count { it.severity in 1..3 }),
            Bucket("Moderate (4–6)", episodes.count { it.severity in 4..6 }),
            Bucket("Severe (7–8)", episodes.count { it.severity in 7..8 }),
            Bucket("Extreme (9–10)", episodes.count { it.severity >= 9 }),
        )

        val locationCounts = episodes.flatMap { it.allLocations() }.groupingBy { it }.eachCount()

        val bodyAreas = BodyArea.entries.map { a ->
            Bucket(a.label, episodes.count { e -> e.allLocations().any { BodyRegions.area(it) == a } })
        }

        val sides = run {
            var left = 0; var right = 0; var both = 0; var center = 0
            for (e in episodes) {
                val locations = e.allLocations()
                if (locations.isEmpty()) continue
                val l = locations.any { it.startsWith("left_") }
                val r = locations.any { it.startsWith("right_") }
                when {
                    l && r -> both++
                    l -> left++
                    r -> right++
                    else -> center++
                }
            }
            listOf(
                Bucket("Left side only", left),
                Bucket("Right side only", right),
                Bucket("Both sides", both),
                Bucket("Central only", center),
            )
        }

        val months = run {
            val end = YearMonth.from(Instant.ofEpochMilli(now).atZone(zone))
            val counts = episodes.groupBy { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) }
            (11 downTo 0).map { back ->
                val ym = end.minusMonths(back.toLong())
                val list = counts[ym].orEmpty()
                MonthStat(ym, list.count { it.type == EpisodeType.HEADACHE }, list.count { it.type == EpisodeType.MIGRAINE })
            }
        }

        val hours = episodes.map { Instant.ofEpochMilli(it.startTime).atZone(zone).hour }
        val timeOfDay = listOf(
            Bucket("Night (0–6)", hours.count { it < 6 }),
            Bucket("Morning (6–12)", hours.count { it in 6..11 }),
            Bucket("Afternoon (12–18)", hours.count { it in 12..17 }),
            Bucket("Evening (18–24)", hours.count { it >= 18 }),
        )

        val days = episodes.map { Instant.ofEpochMilli(it.startTime).atZone(zone).dayOfWeek }
        val dayOfWeek = DayOfWeek.values().map { d ->
            Bucket(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()), days.count { it == d })
        }

        return AnalyticsResult(
            total = total,
            headaches = headaches.size,
            migraines = migraines.size,
            ongoing = episodes.count { it.endTime == null },
            firstStart = first,
            lastStart = last,
            episodesPerMonth = perMonth,
            avgSeverity = avgSev(episodes),
            avgSeverityHeadache = avgSev(headaches),
            avgSeverityMigraine = avgSev(migraines),
            duration = durStats(episodes),
            durationHeadache = durStats(headaches),
            durationMigraine = durStats(migraines),
            severityBuckets = severityBuckets,
            triggers = groupStats(episodes, { it.triggers }, { it }),
            locations = groupStats(episodes, { it.allLocations() }, BodyRegions::label),
            locationCounts = locationCounts,
            bodyAreas = bodyAreas,
            sides = sides,
            treatments = groupStats(episodes, { it.treatments }, { it }, withRelief = true),
            months = months,
            timeOfDay = timeOfDay,
            dayOfWeek = dayOfWeek,
        )
    }

    private fun groupStats(
        episodes: List<Episode>,
        keys: (Episode) -> List<String>,
        label: (String) -> String,
        withRelief: Boolean = false,
    ): List<GroupStat> {
        val total = episodes.size
        val groups = mutableMapOf<String, MutableList<Episode>>()
        for (e in episodes) for (k in keys(e).distinct()) groups.getOrPut(k) { mutableListOf() }.add(e)
        return groups.map { (k, list) ->
            val durations = list.mapNotNull { it.durationMillis() }
            val reliefs = list.mapNotNull { it.relief?.score }
            GroupStat(
                key = k,
                label = label(k),
                count = list.size,
                share = if (total == 0) 0.0 else list.size.toDouble() / total,
                avgSeverity = list.map { it.severity }.average(),
                avgDuration = durations.takeIf { it.isNotEmpty() }?.average()?.toLong(),
                avgRelief = if (withRelief && reliefs.isNotEmpty()) reliefs.average() else null,
            )
        }.sortedWith(compareByDescending<GroupStat> { it.count }.thenBy { it.label })
    }

    fun reliefLabel(avg: Double?): String = when {
        avg == null -> "—"
        avg < 0.5 -> "None"
        avg < 1.5 -> "Slight"
        avg < 2.5 -> "Moderate"
        else -> "Complete"
    }
}
