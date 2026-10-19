package com.migrainetracker.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.migrainetracker.MigraineTrackerApp
import com.migrainetracker.bodymap.BodyMap
import com.migrainetracker.bodymap.BodyRegions
import com.migrainetracker.bodymap.ViewKind
import com.migrainetracker.data.Episode
import com.migrainetracker.data.EpisodeRepository
import com.migrainetracker.data.EpisodeType
import com.migrainetracker.data.Presets
import com.migrainetracker.data.Relief
import com.migrainetracker.ui.components.ChipSelector
import com.migrainetracker.ui.components.NoInsets
import com.migrainetracker.ui.components.SectionCard
import com.migrainetracker.ui.theme.severityColor
import com.migrainetracker.util.Fmt
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

data class EditorState(
    val type: EpisodeType = EpisodeType.HEADACHE,
    val start: Long = System.currentTimeMillis(),
    val ended: Boolean = false,
    val end: Long = System.currentTimeMillis(),
    val severity: Int = 5,
    val triggers: List<String> = emptyList(),
    val locations: List<String> = emptyList(),
    val treatments: List<String> = emptyList(),
    val relief: Relief? = null,
    val notes: String = "",
)

class EditorViewModel(handle: SavedStateHandle, private val repo: EpisodeRepository) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew get() = id == 0L
    private var original: Episode? = null

    var state by mutableStateOf<EditorState?>(null)
        private set
    var triggerOptions by mutableStateOf(Presets.triggers)
        private set
    var treatmentOptions by mutableStateOf(Presets.treatments)
        private set

    init {
        viewModelScope.launch {
            val all = repo.getAll()
            // Offer custom values the user has entered before alongside the presets.
            triggerOptions = (Presets.triggers + all.flatMap { it.triggers }).distinct()
            treatmentOptions = (Presets.treatments + all.flatMap { it.treatments }).distinct()
            val e = if (isNew) null else repo.get(id)
            original = e
            state = if (e == null) EditorState() else EditorState(
                type = e.type, start = e.startTime, ended = e.endTime != null,
                end = e.endTime ?: System.currentTimeMillis(), severity = e.severity,
                triggers = e.triggers, locations = e.locations, treatments = e.treatments,
                relief = e.relief, notes = e.notes,
            )
        }
    }

    fun update(f: (EditorState) -> EditorState) { state = state?.let(f) }

    /** Returns an error message, or null after saving. */
    fun save(onSaved: () -> Unit): String? {
        val s = state ?: return null
        if (s.ended && s.end < s.start) return "The end time must be after the start time."
        val episode = Episode(
            id = original?.id ?: 0L,
            type = s.type,
            startTime = s.start,
            endTime = if (s.ended) s.end else null,
            severity = s.severity,
            triggers = s.triggers,
            locations = s.locations,
            treatments = s.treatments,
            relief = s.relief,
            notes = s.notes.trim(),
        )
        viewModelScope.launch { repo.save(episode); onSaved() }
        return null
    }

    fun delete(onDeleted: () -> Unit) {
        val e = original ?: return
        viewModelScope.launch { repo.delete(e); onDeleted() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                EditorViewModel(createSavedStateHandle(), (this[APPLICATION_KEY] as MigraineTrackerApp).repository)
            }
        }
    }
}

private fun List<String>.toggle(v: String) = if (v in this) this - v else this + v

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EpisodeEditorScreen(onDone: () -> Unit, vm: EditorViewModel = viewModel(factory = EditorViewModel.Factory)) {
    val s = vm.state
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "Log episode" else "Edit episode") },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") }
                    TextButton(onClick = { error = vm.save(onDone) }, enabled = s != null) { Text("Save") }
                },
            )
        },
    ) { padding ->
        if (s == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard("Type") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    EpisodeType.entries.forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = s.type == t,
                            onClick = { vm.update { it.copy(type = t) } },
                            shape = SegmentedButtonDefaults.itemShape(i, EpisodeType.entries.size),
                        ) { Text(t.label) }
                    }
                }
            }

            SectionCard("When") {
                DateTimeField("Started", s.start) { v -> vm.update { it.copy(start = v) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pain has ended", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(s.ended, onCheckedChange = { on ->
                        vm.update { it.copy(ended = on, end = if (on) maxOf(System.currentTimeMillis(), it.start) else it.end) }
                    })
                }
                if (s.ended) {
                    DateTimeField("Ended", s.end) { v -> vm.update { it.copy(end = v) } }
                    if (s.end >= s.start) Text("Duration: ${Fmt.duration(s.end - s.start)}", style = MaterialTheme.typography.bodyMedium)
                    else Text("End is before start", color = MaterialTheme.colorScheme.error)
                } else {
                    Text("Leave off while the pain is ongoing – you can end it later from the log.", style = MaterialTheme.typography.bodySmall)
                }
            }

            SectionCard("Severity") {
                val c = severityColor(s.severity)
                Text("${s.severity}/10 · ${Fmt.severityLabel(s.severity)}", color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Slider(
                    value = s.severity.toFloat(),
                    onValueChange = { v -> vm.update { it.copy(severity = v.toInt().coerceIn(1, 10)) } },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(thumbColor = c, activeTrackColor = c),
                )
                Row { Text("1 Mild", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text("10 Worst", style = MaterialTheme.typography.bodySmall) }
            }

            SectionCard("Where is the pain?") {
                PainLocationPicker(s.locations) { id -> vm.update { it.copy(locations = it.locations.toggle(id)) } }
            }

            SectionCard("Known triggers") {
                ChipSelector(vm.triggerOptions, s.triggers.toSet(), { v -> vm.update { it.copy(triggers = it.triggers.toggle(v)) } }, "Add another trigger")
            }

            SectionCard("What was done to treat it") {
                ChipSelector(vm.treatmentOptions, s.treatments.toSet(), { v -> vm.update { it.copy(treatments = it.treatments.toggle(v)) } }, "Add treatment (e.g. Ibuprofen 400 mg)")
                Spacer(Modifier.height(4.dp))
                Text("How much did it help?", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Relief.entries.forEach { r ->
                        FilterChip(
                            selected = s.relief == r,
                            onClick = { vm.update { it.copy(relief = if (it.relief == r) null else r) } },
                            label = { Text(r.label) },
                        )
                    }
                }
            }

            SectionCard("Notes") {
                OutlinedTextField(
                    value = s.notes,
                    onValueChange = { v -> vm.update { it.copy(notes = v.take(2000)) } },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    placeholder = { Text("Aura, nausea, light sensitivity, anything else…") },
                )
            }

            Button(onClick = { error = vm.save(onDone) }, modifier = Modifier.fillMaxWidth()) { Text("Save") }
            Spacer(Modifier.height(24.dp))
        }
    }

    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
            title = { Text("Can't save yet") },
            text = { Text(msg) },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onDone) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            title = { Text("Delete this episode?") },
            text = { Text("This can't be undone unless you restore a backup.") },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PainLocationPicker(selected: List<String>, onToggle: (String) -> Unit) {
    var view by rememberSaveable { mutableStateOf(ViewKind.FRONT) }
    val highlight = MaterialTheme.colorScheme.error
    val skin = MaterialTheme.colorScheme.surfaceVariant
    val fill = lerp(skin, highlight, 0.75f)

    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ViewKind.entries.forEachIndexed { i, k ->
            SegmentedButton(
                selected = view == k,
                onClick = { view = k },
                shape = SegmentedButtonDefaults.itemShape(i, ViewKind.entries.size),
                icon = {},
            ) { Text(k.label) }
        }
    }
    Text(view.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BodyMap(
        kind = view,
        regionColor = { id -> if (id in selected) fill else null },
        onRegionTap = onToggle,
        modifier = Modifier.fillMaxWidth().height(340.dp),
    )
    if (selected.isEmpty()) {
        Text("Tap the sketch to mark where it hurts. Switch views to reach the back and sides.", style = MaterialTheme.typography.bodySmall)
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            selected.forEach { id ->
                InputChip(
                    selected = true,
                    onClick = { onToggle(id) },
                    label = { Text(BodyRegions.label(id)) },
                    trailingIcon = { Icon(Icons.Filled.Close, "Remove", Modifier.height(16.dp)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimeField(label: String, millis: Long, onChange: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochMilli(millis).atZone(zone)
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)

    Text(label, style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { showDate = true }) {
            Icon(Icons.Filled.DateRange, null); Spacer(Modifier.padding(3.dp)); Text(Fmt.date(millis))
        }
        OutlinedButton(onClick = { showTime = true }) {
            Icon(Icons.Filled.Schedule, null); Spacer(Modifier.padding(3.dp)); Text(Fmt.time(millis))
        }
        TextButton(onClick = { onChange(System.currentTimeMillis()) }) { Text("Now") }
    }

    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = zdt.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { sel ->
                        val date = Instant.ofEpochMilli(sel).atZone(ZoneOffset.UTC).toLocalDate()
                        onChange(date.atTime(zdt.toLocalTime()).atZone(zone).toInstant().toEpochMilli())
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
    if (showTime) {
        val state = rememberTimePickerState(zdt.hour, zdt.minute, is24h)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    val d: LocalDate = zdt.toLocalDate()
                    onChange(d.atTime(LocalTime.of(state.hour, state.minute)).atZone(zone).toInstant().toEpochMilli())
                    showTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}
