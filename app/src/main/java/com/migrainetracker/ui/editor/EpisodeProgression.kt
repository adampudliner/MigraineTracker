package com.migrainetracker.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.migrainetracker.bodymap.BodyRegions
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeUpdate
import com.migrainetracker.data.progression
import com.migrainetracker.ui.components.SectionCard
import com.migrainetracker.ui.theme.severityColor
import com.migrainetracker.util.Fmt

@Composable
internal fun EpisodeProgression(
    episode: Episode,
    onAdd: () -> Unit,
    onEdit: (EpisodeUpdate) -> Unit,
    onDelete: (EpisodeUpdate) -> Unit,
) {
    val points = episode.progression()
    SectionCard("Episode progression") {
        Text("Initial ${episode.severity}/10  |  Latest ${points.last().severity}/10  |  Peak ${points.maxOf { it.severity }}/10")
        if (points.size > 1) {
            SeverityChart(points)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Start", style = MaterialTheme.typography.labelSmall)
                Text("+${Fmt.duration(points.last().time - episode.startTime)}", style = MaterialTheme.typography.labelSmall)
            }
            Text("Recorded severity (1-10) over elapsed time. Lines connect observations; they are not continuous measurements.", style = MaterialTheme.typography.bodySmall)
        }
        points.forEachIndexed { index, point ->
            HorizontalDivider()
            Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    (if (index == 0) "Started" else "Update ${index}") + " - ${Fmt.dateTime(point.time)}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "${point.severity}/10 - ${Fmt.severityLabel(point.severity)}" +
                        if (index == 0) "" else " (+${Fmt.duration(point.time - episode.startTime)})",
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    point.locations.takeIf { it.isNotEmpty() }?.joinToString(", ", transform = BodyRegions::label)
                        ?: "No locations recorded",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (point.notes.isNotBlank()) Text(point.notes, style = MaterialTheme.typography.bodySmall)
                if (index > 0) {
                    Row {
                        TextButton(onClick = { onEdit(point) }) { Text("Edit update $index") }
                        TextButton(onClick = { onDelete(point) }) { Text("Remove update $index") }
                    }
                }
            }
        }
        episode.endTime?.let { Text("Ended - ${Fmt.dateTime(it)} (duration ${Fmt.duration(it - episode.startTime)})") }
        if (episode.endTime == null) Text("Episode still ongoing", style = MaterialTheme.typography.bodySmall)
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("Add update") }
        Text(
            "You can add updates now or backdate them within the episode. Tap Save episode to keep your changes. Edit the starting observation in the fields below.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SeverityChart(points: List<EpisodeUpdate>) {
    val axis = MaterialTheme.colorScheme.outlineVariant
    val line = MaterialTheme.colorScheme.primary
    val description = points.joinToString("; ") { "${Fmt.dateTime(it.time)}: ${it.severity} out of 10" }
    Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = "Severity progression: $description" }) {
        val inset = 8.dp.toPx()
        val span = (points.last().time - points.first().time).coerceAtLeast(1).toDouble()
        fun position(p: EpisodeUpdate) = Offset(
            inset + ((p.time - points.first().time) / span).toFloat() * (size.width - 2 * inset),
            inset + (10 - p.severity) / 9f * (size.height - 2 * inset),
        )
        for (level in listOf(1, 5, 10)) {
            val y = inset + (10 - level) / 9f * (size.height - 2 * inset)
            drawLine(axis, Offset(inset, y), Offset(size.width - inset, y), 1.dp.toPx())
        }
        points.zipWithNext().forEach { (a, b) -> drawLine(line, position(a), position(b), 2.dp.toPx()) }
        points.forEach { drawCircle(severityColor(it.severity), 4.dp.toPx(), position(it)) }
    }
}
