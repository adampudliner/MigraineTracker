package com.migrainetracker.ui.history

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import com.migrainetracker.MigraineTrackerApp
import com.migrainetracker.bodymap.BodyRegions
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeRepository
import com.migrainetracker.data.EpisodeType
import com.migrainetracker.data.durationMillis
import com.migrainetracker.data.latestObservation
import com.migrainetracker.ui.components.NoInsets
import com.migrainetracker.ui.components.Pill
import com.migrainetracker.ui.theme.HeadacheColor
import com.migrainetracker.ui.theme.MigraineColor
import com.migrainetracker.ui.theme.severityColor
import com.migrainetracker.util.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class HistoryViewModel(private val repo: EpisodeRepository) : ViewModel() {
    var error by mutableStateOf<String?>(null)
    val episodes: StateFlow<List<Episode>?> =
        repo.episodes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun endNow(e: Episode) {
        viewModelScope.launch {
            try {
                repo.save(e.copy(endTime = System.currentTimeMillis().coerceAtLeast(e.startTime)))
            } catch (e: IllegalArgumentException) {
                error = e.message
            } catch (e: SQLiteException) {
                error = "Could not end the episode. Please try again."
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { HistoryViewModel((this[APPLICATION_KEY] as MigraineTrackerApp).repository) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onEdit: (Long) -> Unit, vm: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory)) {
    val episodes by vm.episodes.collectAsStateWithLifecycle()

    // Tick every 30 s so ongoing durations stay fresh.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    vm.error?.let {
        AlertDialog(
            onDismissRequest = { vm.error = null },
            title = { Text("Could not end episode") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { vm.error = null }) { Text("OK") } },
        )
    }

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = { TopAppBar(title = { Text("Headache & Migraine Log") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEdit(0L) },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Log episode") },
            )
        },
    ) { padding ->
        val list = episodes ?: return@Scaffold
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No episodes yet.\nTap “Log episode” when a headache or migraine starts.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            return@Scaffold
        }
        val zone = ZoneId.systemDefault()
        val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy")
        val ongoing = list.filter { it.endTime == null }
        val grouped = list.groupBy { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) }

        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ongoing, key = { "ongoing-${it.id}" }) { e ->
                OngoingCard(e, now, onEnd = { vm.endNow(e) }, onEdit = { onEdit(e.id) })
            }
            grouped.forEach { (month, items) ->
                item(key = "h-$month") {
                    Text(
                        monthFmt.format(month),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(items, key = { it.id }) { e -> EpisodeRow(e, now) { onEdit(e.id) } }
            }
        }
    }
}

@Composable
private fun OngoingCard(e: Episode, now: Long, onEnd: () -> Unit, onEdit: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onEdit),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Ongoing ${e.type.label.lowercase()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Started ${Fmt.dateTime(e.startTime)} · ${Fmt.duration(now - e.startTime)} so far · latest severity ${e.latestObservation().severity}")
            Text("Tap to view progression or add an update.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.padding(4.dp))
            Button(onClick = onEnd) {
                Icon(Icons.Filled.CheckCircle, null)
                Spacer(Modifier.width(8.dp))
                Text("Pain has ended now")
            }
        }
    }
}

@Composable
private fun EpisodeRow(e: Episode, now: Long, onClick: () -> Unit) {
    val latest = e.latestObservation()
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(e.type.label, if (e.type == EpisodeType.MIGRAINE) MigraineColor else HeadacheColor)
                Pill("${latest.severity}/10", severityColor(latest.severity))
                Spacer(Modifier.weight(1f))
                Text(
                    e.durationMillis()?.let { Fmt.duration(it) } ?: "Ongoing · ${Fmt.duration(now - e.startTime)}",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(Fmt.dateTime(e.startTime), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (e.updates.isNotEmpty()) {
                Text("Initial ${e.severity}/10 → latest ${latest.severity}/10 · ${e.updates.size} update(s)", style = MaterialTheme.typography.bodySmall)
            }
            if (latest.locations.isNotEmpty()) {
                Text(
                    "Latest pain: " + latest.locations.joinToString(", ") { BodyRegions.label(it) },
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (e.triggers.isNotEmpty()) {
                Text("Triggers: " + e.triggers.joinToString(", "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (e.treatments.isNotEmpty()) {
                Text("Treated: " + e.treatments.joinToString(", "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
