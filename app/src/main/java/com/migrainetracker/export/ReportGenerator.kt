package com.migrainetracker.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.migrainetracker.analytics.Analytics
import com.migrainetracker.analytics.AnalyticsResult
import com.migrainetracker.analytics.DateRange
import com.migrainetracker.analytics.DurationStats
import com.migrainetracker.analytics.GroupStat
import com.migrainetracker.bodymap.BodyRegions
import com.migrainetracker.bodymap.Pt
import com.migrainetracker.bodymap.ViewKind
import com.migrainetracker.data.Episode
import com.migrainetracker.data.allLocations
import com.migrainetracker.data.durationMillis
import com.migrainetracker.data.progression
import com.migrainetracker.util.Fmt
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ReportOptions(
    val patientName: String = "",
    val range: DateRange = DateRange.DAYS_90,
    val includeLog: Boolean = true,
    val includeNotes: Boolean = false,
)

object ReportGenerator {

    fun writeCsv(out: OutputStream, episodes: List<Episode>) {
        val w = OutputStreamWriter(out, Charsets.UTF_8)
        w.write("\uFEFF") // BOM so Excel detects UTF-8
        w.write(listOf(
            "Type", "Start", "End", "Duration (minutes)", "Severity at start (1-10)", "Triggers",
            "Pain locations at start", "Treatments", "Relief", "Notes",
            "Update count", "Progression (time | severity | locations | notes)",
        ).joinToString(",") { csv(it) } + "\r\n")
        for (e in episodes.sortedBy { it.startTime }) {
            w.write(listOf(
                e.type.label,
                Fmt.dateTime(e.startTime),
                e.endTime?.let { Fmt.dateTime(it) } ?: "Ongoing",
                e.durationMillis()?.let { (it / 60_000).toString() } ?: "",
                e.severity.toString(),
                e.triggers.joinToString("; "),
                e.locations.joinToString("; ") { BodyRegions.label(it) },
                e.treatments.joinToString("; "),
                e.relief?.label ?: "",
                e.notes,
                e.updates.size.toString(),
                e.updates.sortedBy { it.time }.joinToString("\n") { u ->
                    "${Fmt.dateTime(u.time)} | ${u.severity}/10 | " +
                        u.locations.joinToString("; ", transform = BodyRegions::label) + " | ${u.notes}"
                },
            ).joinToString(",") { csv(it) } + "\r\n")
        }
        w.flush()
    }

    private fun csv(value: String): String {
        // Neutralise spreadsheet formula injection, then quote.
        val v = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return "\"" + v.replace("\"", "\"\"") + "\""
    }

    fun writePdf(out: OutputStream, allEpisodes: List<Episode>, options: ReportOptions, now: Long = System.currentTimeMillis()) {
        val episodes = options.range.filter(allEpisodes, now).sortedBy { it.startTime }
        val a = Analytics.compute(episodes, now = now)
        val pdf = PdfBuilder()

        pdf.title("Headache & Migraine Report")
        if (options.patientName.isNotBlank()) pdf.para("Patient: ${options.patientName.trim()}", pdf.bold)
        val periodStart = options.range.days?.let { now - it * 86_400_000L } ?: a.firstStart
        pdf.para(
            "Period: ${options.range.label}" +
                (periodStart?.let { " (${Fmt.date(it)} – ${Fmt.date(now)})" } ?: "") +
                "    Generated: ${Fmt.dateTime(now)}",
        )
        pdf.gap(6f)

        if (episodes.isEmpty()) {
            pdf.para("No episodes were recorded in this period.")
            pdf.finish(out)
            return
        }

        pdf.heading("Summary")
        pdf.para("Severity statistics use the initial rating. Location statistics include all observations, counted once per episode. Updates are not separate episodes.")
        pdf.table(
            listOf("Measure", "Value"),
            listOf(
                listOf("Total episodes", "${a.total}"),
                listOf("Headaches / Migraines", "${a.headaches} / ${a.migraines}"),
                listOf("Average episodes per month", Fmt.oneDecimal(a.episodesPerMonth)),
                listOf("Average severity (1–10), all", Fmt.oneDecimal(a.avgSeverity)),
                listOf("Average severity, headaches / migraines", "${Fmt.oneDecimal(a.avgSeverityHeadache)} / ${Fmt.oneDecimal(a.avgSeverityMigraine)}"),
                listOf("Ongoing (no end time recorded)", "${a.ongoing}"),
            ),
            floatArrayOf(0.6f, 0.4f),
        )

        pdf.heading("Duration")
        fun durRow(name: String, d: DurationStats) = listOf(
            name, "${d.count}", Fmt.duration(d.avg), Fmt.duration(d.median), Fmt.duration(d.min), Fmt.duration(d.max),
        )
        pdf.table(
            listOf("Type", "Completed", "Average", "Median", "Shortest", "Longest"),
            listOf(durRow("All", a.duration), durRow("Headache", a.durationHeadache), durRow("Migraine", a.durationMigraine)),
            floatArrayOf(0.2f, 0.16f, 0.16f, 0.16f, 0.16f, 0.16f),
        )

        pdf.heading("Severity distribution")
        pdf.table(
            listOf("Severity", "Episodes", "Share"),
            a.severityBuckets.map { listOf(it.label, "${it.count}", Fmt.percent(it.count, a.total)) },
            floatArrayOf(0.5f, 0.25f, 0.25f),
        )

        pdf.heading("Monthly frequency")
        val monthFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
        val months = a.months.dropWhile { it.total == 0 }
        pdf.table(
            listOf("Month", "Headaches", "Migraines", "Total"),
            months.map { listOf(monthFmt.format(it.month), "${it.headaches}", "${it.migraines}", "${it.total}") },
            floatArrayOf(0.4f, 0.2f, 0.2f, 0.2f),
        )

        pdf.heading("Triggers")
        groupTable(pdf, a.triggers, "Trigger", a, relief = false)

        pdf.heading("Pain locations")
        pdf.heatMaps(a.locationCounts)
        groupTable(pdf, a.locations, "Location", a, relief = false)
        pdf.table(
            listOf("Side of pain", "Episodes"),
            a.sides.map { listOf(it.label, "${it.count}") },
            floatArrayOf(0.6f, 0.4f),
        )

        pdf.heading("Treatments")
        groupTable(pdf, a.treatments, "Treatment", a, relief = true)

        pdf.heading("Onset timing")
        pdf.table(
            listOf("Time of day", "Episodes"),
            a.timeOfDay.map { listOf(it.label, "${it.count}") },
            floatArrayOf(0.6f, 0.4f),
        )
        pdf.table(
            a.dayOfWeek.map { it.label },
            listOf(a.dayOfWeek.map { "${it.count}" }),
            FloatArray(7) { 1f / 7 },
        )

        if (options.includeLog) {
            pdf.heading("Episode log")
            val headers = mutableListOf("Start", "Type", "Duration", "Sev.", "Location", "Triggers", "Treatment (relief)")
            val widths = mutableListOf(0.15f, 0.1f, 0.09f, 0.06f, 0.22f, 0.18f, 0.2f)
            if (options.includeNotes) {
                headers += "Notes"
                for (i in widths.indices) widths[i] *= 0.82f
                widths += 0.18f
            }
            pdf.table(
                headers,
                episodes.map { e ->
                    val row = mutableListOf(
                        Fmt.dateTime(e.startTime),
                        e.type.label,
                        e.durationMillis()?.let { Fmt.duration(it) } ?: "Ongoing",
                        "${e.severity}",
                        e.allLocations().joinToString(", ") { BodyRegions.label(it) },
                        e.triggers.joinToString(", "),
                        e.treatments.joinToString(", ") + (e.relief?.let { " (${it.label.lowercase()})" } ?: ""),
                    )
                    if (options.includeNotes) row += e.notes
                    row
                },
                widths.toFloatArray(),
                fontSize = 8f,
            )
            for (e in episodes.filter { it.updates.isNotEmpty() }) {
                pdf.heading("${e.type.label} progression - ${Fmt.dateTime(e.startTime)}")
                pdf.para("Initial ${e.severity}/10; latest ${e.progression().last().severity}/10; peak ${e.progression().maxOf { it.severity }}/10.")
                val progressionHeaders = mutableListOf("Recorded at", "Since start", "Severity", "Pain locations")
                if (options.includeNotes) progressionHeaders += "Notes"
                pdf.table(
                    progressionHeaders,
                    progressionRows(e, options.includeNotes),
                    if (options.includeNotes) floatArrayOf(0.2f, 0.12f, 0.1f, 0.28f, 0.3f)
                    else floatArrayOf(0.25f, 0.15f, 0.15f, 0.45f),
                )
                pdf.para(e.endTime?.let { "Ended ${Fmt.dateTime(it)}; duration ${Fmt.duration(e.durationMillis())}." } ?: "Episode still ongoing.")
            }
        }
        pdf.finish(out)
    }

    internal fun progressionRows(episode: Episode, includeNotes: Boolean): List<List<String>> =
        episode.progression().mapIndexed { index, point ->
            val row = mutableListOf(
                Fmt.dateTime(point.time) + if (index == 0) " (start)" else "",
                Fmt.duration(point.time - episode.startTime),
                "${point.severity}/10",
                point.locations.joinToString(", ", transform = BodyRegions::label).ifEmpty { "Not recorded" },
            )
            if (includeNotes) row += point.notes
            row
        }

    private fun groupTable(pdf: PdfBuilder, stats: List<GroupStat>, name: String, a: AnalyticsResult, relief: Boolean) {
        if (stats.isEmpty()) {
            pdf.para("None recorded.")
            return
        }
        val headers = mutableListOf(name, "Episodes", "Share", "Avg severity", "Avg duration")
        if (relief) headers += "Avg relief"
        val w = if (relief) floatArrayOf(0.32f, 0.12f, 0.1f, 0.15f, 0.16f, 0.15f) else floatArrayOf(0.4f, 0.13f, 0.12f, 0.17f, 0.18f)
        pdf.table(
            headers,
            stats.map {
                val row = mutableListOf(
                    it.label, "${it.count}", Fmt.percent(it.count, a.total), Fmt.oneDecimal(it.avgSeverity), Fmt.duration(it.avgDuration),
                )
                if (relief) row += Analytics.reliefLabel(it.avgRelief)
                row
            },
            w,
        )
    }
}

/** Minimal paginated text/table layout on top of [PdfDocument] (US Letter, points). */
private class PdfBuilder {
    private val doc = PdfDocument()
    private val pageW = 612
    private val pageH = 792
    private val margin = 44f
    private val contentW = pageW - 2 * margin
    private var page: PdfDocument.Page? = null
    private lateinit var canvas: Canvas
    private var y = 0f
    private var pageNo = 0

    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.rgb(33, 33, 33) }
    val bold = Paint(body).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val small = Paint(body).apply { textSize = 8f; color = Color.GRAY }
    private val titlePaint = Paint(bold).apply { textSize = 20f; color = Color.rgb(74, 58, 128) }
    private val headingPaint = Paint(bold).apply { textSize = 13f; color = Color.rgb(74, 58, 128) }
    private val line = Paint().apply { color = Color.rgb(200, 200, 200); strokeWidth = 0.6f }
    private val headerFill = Paint().apply { color = Color.rgb(235, 231, 245) }

    init { newPage() }

    private fun newPage() {
        page?.let { finishPage(it) }
        pageNo++
        val p = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        page = p
        canvas = p.canvas
        y = margin
    }

    private fun finishPage(p: PdfDocument.Page) {
        val c = p.canvas
        c.drawText("Headache Tracker report – confidential health information", margin, pageH - 22f, small)
        val label = "Page $pageNo"
        c.drawText(label, pageW - margin - small.measureText(label), pageH - 22f, small)
        doc.finishPage(p)
    }

    private fun ensure(h: Float) { if (y + h > pageH - margin - 10) newPage() }

    fun gap(h: Float) { y += h }

    fun title(text: String) {
        ensure(30f); y += 18f
        canvas.drawText(text, margin, y, titlePaint); y += 12f
    }

    fun heading(text: String) {
        ensure(60f); y += 16f
        canvas.drawText(text, margin, y, headingPaint); y += 4f
        canvas.drawLine(margin, y, margin + contentW, y, line); y += 8f
    }

    fun para(text: String, paint: Paint = body) {
        for (l in wrap(text, paint, contentW)) {
            ensure(paint.textSize + 4)
            y += paint.textSize + 2
            canvas.drawText(l, margin, y, paint)
        }
        y += 4f
    }

    fun table(headers: List<String>, rows: List<List<String>>, widths: FloatArray, fontSize: Float = 9f) {
        val cell = Paint(body).apply { textSize = fontSize }
        val head = Paint(bold).apply { textSize = fontSize }
        val pad = 3f
        val lh = fontSize + 2.5f
        val colW = widths.map { it * contentW }

        fun drawLines(wrapped: List<List<String>>, start: Int, count: Int, paint: Paint, fill: Paint?) {
            val h = count * lh + 2 * pad
            fill?.let { canvas.drawRect(margin, y, margin + contentW, y + h, it) }
            var x = margin
            wrapped.forEachIndexed { i, lines ->
                lines.drop(start).take(count).forEachIndexed { li, l ->
                    canvas.drawText(l, x + pad, y + pad + (li + 1) * lh - 2.5f, paint)
                }
                x += colW[i]
            }
            y += h
            canvas.drawLine(margin, y, margin + contentW, y, line)
        }

        val wrappedHeaders = headers.mapIndexed { i, s -> wrap(s, head, colW[i] - 2 * pad) }
        val headerLines = wrappedHeaders.maxOf { it.size }
        ensure((headerLines + 2) * lh + 4 * pad)
        drawLines(wrappedHeaders, 0, headerLines, head, headerFill)
        for (r in rows) {
            val wrapped = r.mapIndexed { i, s -> wrap(s, cell, colW[i] - 2 * pad) }
            val lineCount = wrapped.maxOf { it.size }
            var start = 0
            while (start < lineCount) {
                var available = ((pageH - margin - 10 - y - 2 * pad) / lh).toInt()
                if (available < 1) {
                    newPage()
                    drawLines(wrappedHeaders, 0, headerLines, head, headerFill)
                    available = ((pageH - margin - 10 - y - 2 * pad) / lh).toInt()
                }
                val count = minOf(lineCount - start, available)
                drawLines(wrapped, start, count, cell, null)
                start += count
            }
        }
        y += 8f
    }

    /** Four small body sketches shaded by how often each region was painful. */
    fun heatMaps(counts: Map<String, Int>) {
        val max = counts.values.maxOrNull() ?: 0
        val gapX = 12f
        val w = (contentW - 3 * gapX) / 4
        val h = w * BodyRegions.HEIGHT / BodyRegions.WIDTH
        ensure(h + 30f)
        val skin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(238, 234, 242) }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.rgb(90, 90, 90) }
        val detail = Paint(stroke).apply { strokeWidth = 0.7f; color = Color.rgb(130, 130, 130) }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        ViewKind.entries.forEachIndexed { idx, kind ->
            val view = BodyRegions.view(kind)
            val ox = margin + idx * (w + gapX)
            val oy = y
            val s = w / BodyRegions.WIDTH
            fun path(pts: List<Pt>, close: Boolean = true) = Path().apply {
                pts.forEachIndexed { i, p -> if (i == 0) moveTo(ox + p.x * s, oy + p.y * s) else lineTo(ox + p.x * s, oy + p.y * s) }
                if (close) close()
            }
            for (layer in view.layers) {
                val p = path(layer.outline)
                canvas.drawPath(p, skin)
                canvas.save()
                canvas.clipPath(p)
                for (area in layer.areas) {
                    val c = counts[area.regionId] ?: 0
                    if (c == 0 || max == 0) continue
                    fill.color = heat(c.toFloat() / max)
                    canvas.drawRect(
                        ox + area.box.l.coerceAtLeast(-5f) * s, oy + area.box.t.coerceAtLeast(-5f) * s,
                        ox + area.box.r.coerceAtMost(105f) * s, oy + area.box.b.coerceAtMost(175f) * s, fill,
                    )
                }
                canvas.restore()
                canvas.drawPath(p, stroke)
            }
            for (d in view.details) canvas.drawPath(path(d, close = false), detail)
            val label = kind.label
            canvas.drawText(label, ox + (w - small.measureText(label)) / 2, oy + h + 10f, small)
        }
        y += h + 16f
        para("Shading: yellow = occasionally painful, dark red = most frequently painful area. Front view is drawn facing the reader (patient's right on the left).", small)
    }

    private fun heat(t: Float): Int {
        val a = intArrayOf(255, 213, 79)
        val b = intArrayOf(198, 40, 40)
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (a[0] + (b[0] - a[0]) * f).toInt(), (a[1] + (b[1] - a[1]) * f).toInt(), (a[2] + (b[2] - a[2]) * f).toInt(),
        )
    }

    fun finish(out: OutputStream) {
        try {
            page?.let { finishPage(it) }
            page = null
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    private fun wrap(text: String, paint: Paint, width: Float): List<String> {
        if (text.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        for (para in text.split('\n')) {
            var current = ""
            for (word in para.split(' ')) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= width) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) result += current
                    var w = word
                    while (paint.measureText(w) > width && w.length > 1) {
                        val n = paint.breakText(w, true, width, null).coerceAtLeast(1)
                        result += w.substring(0, n)
                        w = w.substring(n)
                    }
                    current = w
                }
            }
            result += current
        }
        return result
    }
}
