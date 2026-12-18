package com.grandsphere.toodoo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.grandsphere.toodoo.data.AppSettings
import com.grandsphere.toodoo.data.ExportKind
import com.grandsphere.toodoo.data.shareFile
import com.grandsphere.toodoo.ui.CollapsibleSection
import com.grandsphere.toodoo.ui.ColorPickerDialog
import com.grandsphere.toodoo.ui.ColourSettingRow
import com.grandsphere.toodoo.ui.SettingsSwitchRow
import com.grandsphere.toodoo.ui.SettingsTapRow
import com.grandsphere.toodoo.ui.SymbolIcon
import com.grandsphere.toodoo.ui.ToodooAlertDialog
import com.grandsphere.toodoo.ui.ToodooScreenBar
import com.grandsphere.toodoo.ui.ToodooTheme
import com.grandsphere.toodoo.ui.applyToodooImmersive
import com.grandsphere.toodoo.ui.hideToodooSystemBars
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class SettingsActivity : ComponentActivity() {
    private val vm: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.applyToodooImmersive(0xFF000000.toInt())
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            var draft by remember { mutableStateOf<AppSettings?>(null) }
            LaunchedEffect(Unit) { draft = vm.load() }
            val shown = draft ?: settings
            LaunchedEffect(shown.bgColor) { window.applyToodooImmersive(shown.bgColor) }
            LaunchedEffect(Unit) {
                vm.toasts.collect { Toast.makeText(this@SettingsActivity, it, Toast.LENGTH_SHORT).show() }
            }
            ToodooTheme(shown.fontScale, shown.appFontColor, shown.bgColor, shown.actionColor) {
                SettingsScreen(
                    vm = vm,
                    settings = shown,
                    onBack = { finish() },
                    onChange = { draft = it },
                    onSave = { vm.save(shown) },
                    onExport = { kind, uri -> vm.export(kind, uri) },
                    onShare = { kind ->
                        vm.share(kind) { file -> shareFile(this, file, "application/zip") }
                    },
                    onImport = { uri ->
                        vm.import(uri) { replaced ->
                            if (replaced) restartMain()
                            else Toast.makeText(this, "Imported", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onClearCompleted = { vm.clearCompleted() },
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.hideToodooSystemBars()
    }

    private fun restartMain() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}

class SettingsViewModel(app: android.app.Application) : AndroidViewModel(app) {
    private val repo = ToodooApp.repo(app)
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    private val messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toasts = messages.asSharedFlow()

    suspend fun load(): AppSettings = repo.currentSettings()

    fun save(next: AppSettings) {
        viewModelScope.launch {
            runCatching { repo.updateSettings { next } }
                .onSuccess { messages.tryEmit("Saved") }
                .onFailure { messages.tryEmit(it.message ?: "Could not save") }
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            runCatching { repo.clearCompleted() }
                .onSuccess { messages.tryEmit("Cleared") }
                .onFailure { messages.tryEmit(it.message ?: "Could not clear") }
        }
    }

    fun export(kind: ExportKind, uri: Uri) {
        viewModelScope.launch {
            runCatching { repo.export(kind, uri) }
                .onSuccess { messages.tryEmit("Exported") }
                .onFailure { messages.tryEmit(it.message ?: "Export failed") }
        }
    }

    fun share(kind: ExportKind, onReady: (File) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.exportCache(kind) }
                .onSuccess { onReady(it) }
                .onFailure { messages.tryEmit(it.message ?: "Export failed") }
        }
    }

    fun import(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val staged = repo.stageImport(uri)
                val replaces = repo.stagedReplacesDatabase(staged)
                staged to replaces
            }.onSuccess { (staged, replaces) ->
            onDoneReady(staged, replaces, onDone)
            }.onFailure { messages.tryEmit(it.message ?: "Import failed") }
        }
    }

    private fun onDoneReady(staged: File, replaces: Boolean, onDone: (Boolean) -> Unit) {
        pending = Pending(staged, replaces, onDone)
        pendingFlow.tryEmit(pending)
    }

    var pending: Pending? = null
    private val pendingFlow = MutableSharedFlow<Pending?>(extraBufferCapacity = 1)
    val pendingImport = pendingFlow.asSharedFlow()

    fun confirmPending() {
        val item = pending ?: return
        pending = null
        viewModelScope.launch {
            runCatching { repo.importStaged(item.file) }
                .onSuccess { item.onDone(it) }
                .onFailure { messages.tryEmit(it.message ?: "Import failed") }
            item.file.delete()
        }
    }

    fun cancelPending() {
        pending?.file?.delete()
        pending = null
    }

    data class Pending(val file: File, val replaces: Boolean, val onDone: (Boolean) -> Unit)
}

@Composable
private fun SettingsScreen(
    vm: SettingsViewModel,
    settings: AppSettings,
    onBack: () -> Unit,
    onChange: (AppSettings) -> Unit,
    onSave: () -> Unit,
    onExport: (ExportKind, Uri) -> Unit,
    onShare: (ExportKind) -> Unit,
    onImport: (Uri) -> Unit,
    onClearCompleted: () -> Unit,
) {
    var exportKind by remember { mutableStateOf(ExportKind.Json) }
    var picking by remember { mutableStateOf<Pick?>(null) }
    var confirmDb by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val on = MaterialTheme.colorScheme.onBackground
    val bg = MaterialTheme.colorScheme.background

    val createExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) onExport(exportKind, uri)
    }
    val openImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onImport(uri)
        }
    }

    LaunchedEffect(Unit) {
        vm.pendingImport.collect { pending ->
            if (pending == null) return@collect
            if (pending.replaces) confirmDb = true
            else vm.confirmPending()
        }
    }

    Column(Modifier.fillMaxSize()) {
        ToodooScreenBar(
            title = "Settings",
            onBack = onBack,
            actions = {
                IconButton(onClick = onSave) {
                    SymbolIcon("check", contentDescription = "Save", tint = on)
                }
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CollapsibleSection(
                title = "Appearance",
                hint = "Background, font colour, action colour, and font size. Long-press a colour to reset it. Highlight colour can replace gold on high priority items.",
            ) {
                ColourSettingRow("Background", settings.bgColor, { picking = Pick.Background }) {
                    onChange(settings.copy(bgColor = AppSettings.DEFAULT_BG))
                }
                ColourSettingRow("Font", settings.appFontColor, { picking = Pick.Font }) {
                    onChange(settings.copy(appFontColor = AppSettings.DEFAULT_FONT))
                }
                ColourSettingRow("Action", settings.actionColor, { picking = Pick.Action }) {
                    onChange(settings.copy(actionColor = AppSettings.DEFAULT_ACTION))
                }
                Text("Font size", color = on.copy(alpha = 0.7f), fontSize = 16.sp)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.75f to "Tiny", 0.85f to "Smaller", 1f to "Default", 1.15f to "Larger").forEach { (scale, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(settings.fontScale - scale) < 0.01f,
                            onClick = { onChange(settings.copy(fontScale = scale)) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                labelColor = on,
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = bg,
                            ),
                        )
                    }
                }
                HorizontalDivider(color = on.copy(alpha = 0.15f))
                SettingsSwitchRow("Use highlight colour for priority", settings.priorityHighlight) {
                    onChange(settings.copy(priorityHighlight = it))
                }
            }
            CollapsibleSection(
                title = "Interaction",
                hint = "Swipe complete marks a todo done. Compact mode hides the smaller line. Additional tag adds extra share detail, such as a name, to new items.",
            ) {
                SettingsSwitchRow("Swipe complete", settings.swipeComplete) {
                    onChange(settings.copy(swipeComplete = it))
                }
                SettingsSwitchRow("Compact mode", settings.compactMode) {
                    onChange(settings.copy(compactMode = it))
                }
                SettingsSwitchRow("Additional Tag", settings.additionalTag) {
                    onChange(settings.copy(additionalTag = it))
                }
            }
            CollapsibleSection(
                title = "Manage",
                hint = "Delete every todo that is already complete, including its notes and files.",
            ) {
                SettingsTapRow(label = "Clear completed", onClick = { confirmClear = true })
            }
            CollapsibleSection(
                title = "Export",
                hint = "Save or share a JSON backup or the full database. Import reads either.",
            ) {
                SettingsTapRow(
                    label = "Export",
                    onClick = {
                        exportKind = ExportKind.Json
                        createExport.launch("TooDoo.json.zip")
                    },
                    onShare = {
                        exportKind = ExportKind.Json
                        onShare(ExportKind.Json)
                    },
                )
                SettingsTapRow(
                    label = "Export database",
                    onClick = {
                        exportKind = ExportKind.Database
                        createExport.launch("TooDoo.db.zip")
                    },
                    onShare = { onShare(ExportKind.Database) },
                )
                SettingsTapRow(
                    label = "Import",
                    onClick = { openImport.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "*/*")) },
                )
            }
        }
    }

    when (picking) {
        Pick.Background -> ColorPickerDialog("Background", settings.bgColor, { onChange(settings.copy(bgColor = it)); picking = null }, { picking = null })
        Pick.Font -> ColorPickerDialog("Font", settings.appFontColor, { onChange(settings.copy(appFontColor = it)); picking = null }, { picking = null })
        Pick.Action -> ColorPickerDialog("Action", settings.actionColor, { onChange(settings.copy(actionColor = it)); picking = null }, { picking = null })
        null -> Unit
    }
    if (confirmClear) {
        ToodooAlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear completed") },
            text = { Text("Delete every completed todo?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearCompleted()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
    if (confirmDb) {
        ToodooAlertDialog(
            onDismissRequest = {
                confirmDb = false
                vm.cancelPending()
            },
            title = { Text("Import database") },
            text = { Text("This replaces every todo, note, and setting.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDb = false
                    vm.confirmPending()
                }) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDb = false
                    vm.cancelPending()
                }) { Text("Cancel") }
            },
        )
    }
}

private enum class Pick { Background, Font, Action }
