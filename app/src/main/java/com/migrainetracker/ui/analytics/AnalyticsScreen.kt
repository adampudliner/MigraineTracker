package com.migrainetracker.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.migrainetracker.MigraineTrackerApp
import com.migrainetracker.analytics.Analytics
import com.migrainetracker.analytics.AnalyticsResult
import com.migrainetracker.analytics.Bucket
import com.migrainetracker.analytics.DateRange
import com.migrainetracker.analytics.DurationStats
import com.migrainetracker.analytics.GroupStat
import com.migrainetracker.bodymap.BodyMap
import com.migrainetracker.bodymap.ViewKind
import com.migrainetracker.bodymap.heatColor
import com.migrainetracker.data.Episode
import com.migrainetracker.ui.components.BarRow
import com.migrainetracker.ui.components.NoInsets
import com.migrainetracker.ui.components.SectionCard
import com.migrainetracker.ui.components.StatTile
import com.migrainetracker.ui.theme.HeadacheColor
import com.migrainetracker.ui.theme.MigraineColor
import com.migrainetracker.util.Fmt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.format.DateTimeFormatter

class AnalyticsViewModel(repo: com.migrainetracker.data.EpisodeRepository) : ViewModel() {
    val episodes: StateFlow<List<Episode>?> =
        repo.episodes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory = viewModelFactory {
            initializer { AnalyticsViewModel((this[APPLICATION_KEY] as MigraineTrackerApp).repository) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(vm: AnalyticsViewModel = viewModel(factory = AnalyticsViewModel.Factory)) {
    val all by vm.episodes.collectAsStateWithLifecycle()
    var range by rememberSaveable { mutableStateOf(DateRange.DAYS_90) }
    val result = remember(all, range) { all?.let { Analytics.compute(range.filter(it)) } }

    Scaffold(contentWindowInsets = NoInsets, topBar = { TopAppBar(title = { Text("Analytics") }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DateRange.entries.forEach { r ->
                    FilterChip(selected = r == range, onClick = { range = r }, label = { Text(r.label) })
                }
            }
            val a = result ?: return@Column
            if (a.total == 0) {
                Text(
                    "No episodes in this period yet.",
                    Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center,
                )
                return@Column
            }
            Overview(a)
            Text(
                "Severity statistics use the initial rating. Location statistics include every location recorded during an episode, counted once per episode. Updates do not count as separate episodes.",
                style = MaterialTheme.typography.bodySmall,
            )
            DurationCard(a)
            MonthlyCard(a)
            GroupCard("Triggers", a.triggers, a.total, emptyText = "No triggers recorded.")
            LocationsCard(a)
            GroupCard("Treatments", a.treatments, a.total, emptyText = "No treatments recorded.", showRelief = true)
            SectionCard("Severity") { Buckets(a.severityBuckets, a.total) }
            SectionCard("Time of day (onset)") { Buckets(a.timeOfDay, a.total) }
            SectionCard("Day of week (onset)") { Buckets(a.dayOfWeek, a.total) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Overview(a: AnalyticsResult) {
    SectionCard("Overview") {
        Row {
            StatTile("Episodes", "${a.total}", Modifier.weight(1f))
            StatTile("Headaches", "${a.headaches}", Modifier.weight(1f))
            StatTile("Migraines", "${a.migraines}", Modifier.weight(1f))
        }
        Row {
            StatTile("Per month", Fmt.oneDecimal(a.episodesPerMonth), Modifier.weight(1f))
            StatTile("Avg severity", Fmt.oneDecimal(a.avgSeverity), Modifier.weight(1f))
            StatTile("Avg duration", Fmt.duration(a.duration.avg), Modifier.weight(1f))
        }
        if (a.ongoing > 0) Text("${a.ongoing} ongoing episode(s) are excluded from duration stats.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DurationCard(a: AnalyticsResult) {
    SectionCard("Duration") {
        @Composable
        fun row(name: String, d: DurationStats) {
            Row(Modifier.fillMaxWidth()) {
                Text(name, Modifier.weight(1.3f), fontWeight = FontWeight.SemiBold)
                listOf(d.avg, d.median, d.min, d.max).forEach { Text(Fmt.duration(it), Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("", Modifier.weight(1.3f))
            listOf("Avg", "Median", "Min", "Max").forEach {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        row("All", a.duration)
        row("Headache", a.durationHeadache)
        row("Migraine", a.durationMigraine)
        Text(
            "Avg severity – headaches ${Fmt.oneDecimal(a.avgSeverityHeadache)}, migraines ${Fmt.oneDecimal(a.avgSeverityMigraine)}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun MonthlyCard(a: AnalyticsResult) {
    val fmt = DateTimeFormatter.ofPattern("MMM")
    val max = a.months.maxOf { it.total }.coerceAtLeast(1)
    SectionCard("Episodes per month") {
        Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            a.months.forEach { m ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Weighted children share the column height in proportion to their counts.
                    Spacer(Modifier.weight((max - m.total).toFloat() / max + 0.0001f))
                    Text(if (m.total > 0) "${m.total}" else "", style = MaterialTheme.typography.labelSmall)
                    if (m.migraines > 0) Box(Modifier.fillMaxWidth().weight(m.migraines.toFloat() / max).background(MigraineColor))
                    if (m.headaches > 0) Box(Modifier.fillMaxWidth().weight(m.headaches.toFloat() / max).background(HeadacheColor))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            a.months.forEach { Text(fmt.format(it.month).take(3), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Legend("Headache", HeadacheColor); Legend("Migraine", MigraineColor)
        }
    }
}

@Composable
private fun Legend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color)); Spacer(Modifier.width(4.dp)); Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun GroupCard(title: String, stats: List<GroupStat>, total: Int, emptyText: String, showRelief: Boolean = false) {
    SectionCard(title) {
        if (stats.isEmpty()) { Text(emptyText); return@SectionCard }
        val max = stats.first().count.toFloat()
        stats.take(12).forEach { s ->
            val detail = buildString {
                append("Avg severity ${Fmt.oneDecimal(s.avgSeverity)} · avg duration ${Fmt.duration(s.avgDuration)}")
                if (showRelief && s.avgRelief != null) append(" · relief ${Analytics.reliefLabel(s.avgRelief).lowercase()}")
            }
            BarRow(s.label, s.count / max, "${s.count} (${Fmt.percent(s.count, total)})", detail)
        }
        if (stats.size > 12) Text("+ ${stats.size - 12} more in the PDF report", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LocationsCard(a: AnalyticsResult) {
    SectionCard("Pain locations") {
        val max = a.locationCounts.values.maxOrNull() ?: 0
        val skin = MaterialTheme.colorScheme.surfaceVariant
        if (max > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ViewKind.entries.forEach { k ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        BodyMap(
                            kind = k,
                            regionColor = { id -> a.locationCounts[id]?.let { heatColor(skin, it.toFloat() / max) } },
                            modifier = Modifier.fillMaxWidth().height(150.dp),
                        )
                        Text(k.label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text("Yellow = occasional, dark red = most frequent", style = MaterialTheme.typography.bodySmall)
        }
        if (a.locations.isEmpty()) { Text("No locations recorded."); return@SectionCard }
        val top = a.locations.first().count.toFloat()
        a.locations.take(10).forEach { s ->
            BarRow(s.label, s.count / top, "${s.count} (${Fmt.percent(s.count, a.total)})",
                "Avg severity ${Fmt.oneDecimal(s.avgSeverity)} · avg duration ${Fmt.duration(s.avgDuration)}", MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(4.dp))
        Text("Side", style = MaterialTheme.typography.titleSmall)
        Buckets(a.sides, a.sides.sumOf { it.count })
        Text("Area", style = MaterialTheme.typography.titleSmall)
        Buckets(a.bodyAreas, a.total)
    }
}

@Composable
private fun Buckets(buckets: List<Bucket>, total: Int) {
    val max = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    buckets.forEach { BarRow(it.label, it.count.toFloat() / max, "${it.count} (${Fmt.percent(it.count, total)})", color = MaterialTheme.colorScheme.secondary) }
}
