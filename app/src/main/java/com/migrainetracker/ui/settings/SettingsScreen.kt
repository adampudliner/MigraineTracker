package com.migrainetracker.ui.settings

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.migrainetracker.MigraineTrackerApp
import com.migrainetracker.analytics.DateRange
import com.migrainetracker.export.BackupCodec
import com.migrainetracker.export.BackupException
import com.migrainetracker.export.ReportGenerator
import com.migrainetracker.export.ReportOptions
import com.migrainetracker.ui.components.NoInsets
import com.migrainetracker.ui.components.SectionCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDate

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val tracker = app as MigraineTrackerApp
    private val repo = tracker.repository
    private val resolver = app.contentResolver

    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var blockScreenshots by mutableStateOf(tracker.blockScreenshots); private set

    // Held only in memory between the dialog and the system file picker returning.
    var pendingPassword: CharArray? = null
    var pendingReport: ReportOptions? = null
    var pendingImportUri by mutableStateOf<Uri?>(null)

    fun updateBlockScreenshots(v: Boolean) { tracker.blockScreenshots = v; blockScreenshots = v }

    private fun launchTask(success: String?, block: suspend () -> String?) {
        busy = true
        viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) { block() } ?: success
            } catch (e: BackupException) {
                e.message
            } catch (e: IllegalArgumentException) {
                "Invalid data: ${e.message}"
            } catch (e: Exception) {
                "Something went wrong: ${e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    private fun openOut(uri: Uri): OutputStream =
        runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri, "w")
            ?: throw IllegalStateException("Cannot open file")

    fun exportBackup(uri: Uri) {
        val pw = pendingPassword ?: run { message = "Please try again – the password was cleared."; return }
        pendingPassword = null
        launchTask(null) {
            try {
                val episodes = repo.getAll()
                val bytes = BackupCodec.encode(episodes, pw)
                openOut(uri).use { it.write(bytes) }
                "Backup saved: ${episodes.size} episodes. Keep your password safe – it can't be recovered."
            } finally {
                pw.fill('\u0000')
            }
        }
    }

    fun importBackup(password: CharArray, replace: Boolean) {
        val uri = pendingImportUri ?: return
        pendingImportUri = null
        launchTask(null) {
            try {
                val bytes = resolver.openInputStream(uri)?.use { input ->
                    val data = input.readBytes()
                    if (data.size > MAX_BACKUP_BYTES) throw BackupException("That file is too large to be a backup.")
                    data
                } ?: throw BackupException("Could not open the selected file.")
                val backup = BackupCodec.decode(bytes, password)
                val r = repo.import(backup.episodes, replace)
                if (replace) "Restored ${r.added} episodes."
                else "Imported ${r.added} episodes" + if (r.skipped > 0) " (${r.skipped} duplicates skipped)." else "."
            } finally {
                password.fill('\u0000')
            }
        }
    }

    fun exportPdf(uri: Uri) {
        val opts = pendingReport ?: ReportOptions()
        pendingReport = null
        launchTask("Doctor report saved.") {
            val episodes = repo.getAll()
            openOut(uri).use { ReportGenerator.writePdf(it, episodes, opts) }
            null
        }
    }

    fun exportCsv(uri: Uri) = launchTask("Spreadsheet saved.") {
        val episodes = repo.getAll()
        openOut(uri).use { ReportGenerator.writeCsv(it, episodes) }
        null
    }

    fun deleteAll() = launchTask("All episodes deleted.") { repo.deleteAll(); null }

    companion object {
        private const val MAX_BACKUP_BYTES = 50 * 1024 * 1024
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBlockScreenshotsChanged: (Boolean) -> Unit, vm: SettingsViewModel = viewModel()) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }
    val today = LocalDate.now().toString()

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.exportBackup(uri) else vm.pendingPassword?.fill('\u0000').also { vm.pendingPassword = null }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        vm.pendingImportUri = uri
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.exportPdf(uri)
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }

    var showBackupDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = { TopAppBar(title = { Text("Data & reports") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            SectionCard("Reports for your doctor") {
                Text("Create a summary with statistics, a pain-location map and an episode log. You choose where to save or share it.", style = MaterialTheme.typography.bodySmall)
                ActionButton("Create PDF report", Icons.Filled.PictureAsPdf, !vm.busy) { showReportDialog = true }
                ActionButton("Export spreadsheet (CSV)", Icons.Filled.Description, !vm.busy) { csvLauncher.launch("headache-log-$today.csv") }
            }

            SectionCard("Backup & restore") {
                Text(
                    "Backups are encrypted with a password you choose (AES-256). Store the file somewhere safe, e.g. a computer or USB drive. Without the password the backup cannot be opened.",
                    style = MaterialTheme.typography.bodySmall,
                )
                ActionButton("Export encrypted backup", Icons.Filled.Backup, !vm.busy) { showBackupDialog = true }
                ActionButton("Import backup", Icons.Filled.Restore, !vm.busy) { importLauncher.launch(arrayOf("*/*")) }
            }

            SectionCard("Privacy") {
                Text(
                    "• All data is stored only in this app's private storage on this phone.\n" +
                        "• The app has no internet permission and never sends data anywhere.\n" +
                        "• Android cloud backup and device-to-device transfer are disabled for this app.\n" +
                        "• Other apps cannot read the data. Files leave the app only when you export them.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Block screenshots & screen recording")
                        Text("Also hides the app preview in recent apps", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(vm.blockScreenshots, onCheckedChange = { vm.updateBlockScreenshots(it); onBlockScreenshotsChanged(it) })
                }
            }

            SectionCard("Danger zone") {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    enabled = !vm.busy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.DeleteForever, null); Spacer(Modifier.width(8.dp)); Text("Delete all episodes")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showBackupDialog) {
        PasswordDialog(
            title = "Protect your backup",
            confirm = true,
            onDismiss = { showBackupDialog = false },
            onConfirm = { pw, _ ->
                showBackupDialog = false
                vm.pendingPassword = pw
                backupLauncher.launch("headache-backup-$today.htbk")
            },
        )
    }
    if (vm.pendingImportUri != null) {
        PasswordDialog(
            title = "Import backup",
            confirm = false,
            onDismiss = { vm.pendingImportUri = null },
            onConfirm = { pw, replace -> vm.importBackup(pw, replace) },
        )
    }
    if (showReportDialog) {
        ReportDialog(
            onDismiss = { showReportDialog = false },
            onConfirm = { opts ->
                showReportDialog = false
                vm.pendingReport = opts
                pdfLauncher.launch("headache-report-$today.pdf")
            },
        )
    }
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete all episodes?") },
            text = { Text("Everything will be permanently removed from this phone. Make a backup first if you might need the data.") },
            confirmButton = { TextButton(onClick = { showDeleteDialog = false; vm.deleteAll() }) { Text("Delete all", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ActionButton(text: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null); Spacer(Modifier.width(8.dp)); Text(text, Modifier.weight(1f))
    }
}

/**
 * Asks for a password. With [confirm] the user must type it twice (export);
 * otherwise the user picks merge vs. replace (import).
 */
@Composable
private fun PasswordDialog(title: String, confirm: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray, Boolean) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var replace by remember { mutableStateOf(false) }
    val tooShort = pw.length < BackupCodec.MIN_PASSWORD_LENGTH
    val mismatch = confirm && pw != pw2
    val transform = if (visible) VisualTransformation.None else PasswordVisualTransformation()
    val eye = @Composable {
        IconButton(onClick = { visible = !visible }) {
            Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (visible) "Hide password" else "Show password")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    pw, { pw = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = transform, trailingIcon = eye,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = { if (confirm) Text("At least ${BackupCodec.MIN_PASSWORD_LENGTH} characters. It cannot be recovered if forgotten.") },
                )
                if (confirm) {
                    OutlinedTextField(
                        pw2, { pw2 = it }, label = { Text("Confirm password") }, singleLine = true,
                        visualTransformation = transform,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = pw2.isNotEmpty() && mismatch,
                        supportingText = { if (pw2.isNotEmpty() && mismatch) Text("Passwords don't match") },
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(!replace, { replace = false }); Text("Merge with existing episodes")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(replace, { replace = true }); Text("Replace all existing episodes")
                    }
                    Text(
                        "Merge skips episodes with the same type and start time, including their updates. Choose Replace to fully restore a newer backup over existing history.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pw.toCharArray(), replace); pw = ""; pw2 = "" },
                enabled = if (confirm) !tooShort && !mismatch else pw.isNotEmpty(),
            ) { Text(if (confirm) "Choose location" else "Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReportDialog(onDismiss: () -> Unit, onConfirm: (ReportOptions) -> Unit) {
    var name by remember { mutableStateOf("") }
    var range by remember { mutableStateOf(DateRange.DAYS_90) }
    var log by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Doctor report") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Your name (optional)") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("Period", style = MaterialTheme.typography.labelLarge)
                DateRange.entries.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(range == r, { range = r }); Text(r.label) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(log, { log = it }); Text("Include episode log") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(notes, { notes = it }, enabled = log); Text("Include personal notes") }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(ReportOptions(name, range, log, notes && log)) }) { Text("Choose location") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
