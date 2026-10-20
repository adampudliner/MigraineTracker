package com.migrainetracker.ui.editor

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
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
import com.migrainetracker.data.EpisodeUpdate
import com.migrainetracker.data.Presets
import com.migrainetracker.data.Relief
import com.migrainetracker.data.latestObservation
import com.migrainetracker.data.progressionError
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
    val updates: List<EpisodeUpdate> = emptyList(),
)

fun EditorState.toEpisode(id: Long = 0) = Episode(
    id = id, type = type, startTime = start, endTime = if (ended) end else null,
    severity = severity, triggers = triggers, locations = locations, treatments = treatments,
    relief = relief, notes = notes.trim(), updates = updates.sortedBy { it.time },
)

class EditorViewModel(handle: SavedStateHandle, private val repo: EpisodeRepository) : ViewModel() {
    private val id: Long = handle["id"] ?: 0L
    val isNew get() = id == 0L
    private var original: Episode? = null
    private var initialState: EditorState? = null
    val hasChanges get() = state != initialState

    var state by mutableStateOf<EditorState?>(null)
        private set
    var triggerOptions by mutableStateOf(Presets.triggers)
        private set
    var treatmentOptions by mutableStateOf(Presets.treatments)
        private set
    var saving by mutableStateOf(false)
        private set
    var operationError by mutableStateOf<String?>(null)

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
                relief = e.relief, notes = e.notes, updates = e.updates,
            )
            initialState = state
        }
    }

    fun update(f: (EditorState) -> EditorState) { state = state?.let(f) }

    /** Returns an error message, or null after saving. */
    fun save(onSaved: () -> Unit): String? {
        val s = state ?: return "The episode has not loaded yet."
        if (saving) return "Please wait for the current save to finish."
        val episode = s.toEpisode(original?.id ?: 0L)
        episode.progressionError()?.let { return it }
        saving = true
        viewModelScope.launch {
            try {
                repo.save(episode)
                onSaved()
            } catch (e: SQLiteException) {
                operationError = "Could not save the episode. Your edits are still here; please try again."
            } catch (e: IllegalArgumentException) {
                operationError = e.message
            } finally {
                saving = false
            }
        }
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
    var addingUpdate by rememberSaveable { mutableStateOf(false) }
    var editingUpdateTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingUpdateTime by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val goBack: () -> Unit = { if (vm.hasChanges) confirmDiscard = true else onDone() }
    BackHandler(enabled = vm.hasChanges, onBack = goBack)

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "Log episode" else "Edit episode") },
                navigationIcon = { IconButton(onClick = goBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") }
                    TextButton(onClick = { error = vm.save(onDone) }, enabled = s != null && !vm.saving) { Text("Save") }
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

            EpisodeProgression(
                episode = s.toEpisode(),
                onAdd = { addingUpdate = true },
                onEdit = { editingUpdateTime = it.time },
                onDelete = { deletingUpdateTime = it.time },
            )

            SectionCard("Severity at start") {
                SeverityPicker(s.severity) { v -> vm.update { it.copy(severity = v) } }
            }

            SectionCard("Pain locations at start") {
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

            Button(onClick = { error = vm.save(onDone) }, enabled = !vm.saving, modifier = Modifier.fillMaxWidth()) { Text("Save episode") }
            Spacer(Modifier.height(24.dp))
        }
    }

    (error ?: vm.operationError)?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null; vm.operationError = null },
            confirmButton = { TextButton(onClick = { error = null; vm.operationError = null }) { Text("OK") } },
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
    if (s != null && (addingUpdate || editingUpdateTime != null)) {
        val initial = s.updates.firstOrNull { it.time == editingUpdateTime }
            ?: s.toEpisode().latestObservation().copy(
                time = minOf(System.currentTimeMillis(), if (s.ended) s.end else Long.MAX_VALUE),
                notes = "",
            )
        UpdateDialog(
            initial = initial,
            episode = s.toEpisode(),
            originalTime = editingUpdateTime,
            onDismiss = { addingUpdate = false; editingUpdateTime = null },
            onConfirm = { observation ->
                val oldTime = editingUpdateTime
                vm.update { it.copy(updates = (it.updates.filterNot { u -> u.time == oldTime } + observation).sortedBy { u -> u.time }) }
                addingUpdate = false
                editingUpdateTime = null
            },
        )
    }
    deletingUpdateTime?.let { time ->
        AlertDialog(
            onDismissRequest = { deletingUpdateTime = null },
            title = { Text("Remove this update?") },
            text = { Text("The episode and its other observations will be kept. Save the episode to keep this change.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.update { it.copy(updates = it.updates.filterNot { u -> u.time == time }) }
                    deletingUpdateTime = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { deletingUpdateTime = null }) { Text("Cancel") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("Your episode updates and other edits have not been saved yet.") },
            confirmButton = { TextButton(onClick = onDone) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun SeverityPicker(severity: Int, onChange: (Int) -> Unit) {
    val c = severityColor(severity)
    Text("$severity/10 · ${Fmt.severityLabel(severity)}", color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
    Slider(
        value = severity.toFloat(), onValueChange = { onChange(it.toInt().coerceIn(1, 10)) },
        valueRange = 1f..10f, steps = 8,
        colors = SliderDefaults.colors(thumbColor = c, activeTrackColor = c),
    )
    Row {
        Text("1 Mild", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text("10 Worst", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun UpdateDialog(
    initial: EpisodeUpdate,
    episode: Episode,
    originalTime: Long?,
    onDismiss: () -> Unit,
    onConfirm: (EpisodeUpdate) -> Unit,
) {
    var time by rememberSaveable { mutableLongStateOf(initial.time) }
    var severity by rememberSaveable { mutableIntStateOf(initial.severity) }
    var locations by rememberSaveable(stateSaver = listSaver<List<String>, String>(save = { it }, restore = { it })) {
        mutableStateOf(initial.locations)
    }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    val draft = EpisodeUpdate(time, severity, locations.toList(), notes.trim())
    val validationError = episode.copy(
        updates = episode.updates.filterNot { it.time == originalTime } + draft,
    ).progressionError()

    Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp).heightIn(max = 620.dp)) {
                Text(if (originalTime == null) "Add episode update" else "Edit episode update", style = MaterialTheme.typography.titleLarge)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Record the pain at this time. The starting observation stays unchanged.", style = MaterialTheme.typography.bodySmall)
                    DateTimeField("Update time", time) { time = it }
                    SeverityPicker(severity) { severity = it }
                    PainLocationPicker(locations) { locations = locations.toggle(it) }
                    OutlinedTextField(
                        notes, { notes = it.take(2000) }, label = { Text("Update notes") },
                        placeholder = { Text("What changed, treatment taken, symptoms...") },
                        minLines = 2, modifier = Modifier.fillMaxWidth(),
                    )
                }
                validationError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = { onConfirm(draft) }, enabled = validationError == null) {
                        Text(if (originalTime == null) "Add to episode" else "Apply update")
                    }
                }
            }
        }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DateTimeField(label: String, millis: Long, onChange: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochMilli(millis).atZone(zone)
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val is24h = android.text.format.DateFormat.is24HourFormat(LocalContext.current)

    Text(label, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
