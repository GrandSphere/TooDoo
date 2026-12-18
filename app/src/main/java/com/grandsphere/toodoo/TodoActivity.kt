@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.grandsphere.toodoo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.grandsphere.toodoo.data.Attachment
import com.grandsphere.toodoo.data.NoteWithAttachments
import com.grandsphere.toodoo.data.Todo
import androidx.core.content.FileProvider
import com.grandsphere.toodoo.data.formatReceived
import com.grandsphere.toodoo.data.openDocument
import com.grandsphere.toodoo.data.shareNoteArchive
import com.grandsphere.toodoo.data.sharePlainText
import com.grandsphere.toodoo.data.containsWebLink
import com.grandsphere.toodoo.data.dueFromCreated
import com.grandsphere.toodoo.data.hasOnlyDefaultDue
import com.grandsphere.toodoo.ui.CollapsibleSection
import com.grandsphere.toodoo.ui.DateEntryDialog
import com.grandsphere.toodoo.ui.SymbolIcon
import com.grandsphere.toodoo.ui.ToodooDropdownMenu
import com.grandsphere.toodoo.ui.ToodooAlertDialog
import com.grandsphere.toodoo.ui.ToodooScreenBar
import com.grandsphere.toodoo.ui.ToodooTheme
import com.grandsphere.toodoo.ui.applyToodooImmersive
import com.grandsphere.toodoo.ui.hideToodooSystemBars
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class TodoActivity : ComponentActivity() {
    private val vm: TodoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        if (id == 0L) {
            finish()
            return
        }
        vm.open(id)
        val focus = intent.getBooleanExtra(EXTRA_FOCUS, false)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.applyToodooImmersive(0xFF000000.toInt())
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val todo by vm.todo.collectAsStateWithLifecycle()
            val notes by vm.notes.collectAsStateWithLifecycle()
            LaunchedEffect(settings.bgColor) { window.applyToodooImmersive(settings.bgColor) }
            LaunchedEffect(Unit) {
                vm.toasts.collect { Toast.makeText(this@TodoActivity, it, Toast.LENGTH_SHORT).show() }
            }
            var seen by remember { mutableStateOf(false) }
            LaunchedEffect(todo) {
                if (todo != null) seen = true
                else if (seen) finish()
            }
            ToodooTheme(settings.fontScale, settings.appFontColor, settings.bgColor, settings.actionColor) {
                val current = todo
                if (current != null) {
                    TodoScreen(
                        todo = current,
                        notes = notes,
                        focusOnOpen = focus,
                        onBack = {
                            if (
                                notes.isEmpty() &&
                                current.title == "Todo" &&
                                current.sourceLabel == "Added" &&
                                current.hasOnlyDefaultDue() &&
                                !current.highPriority &&
                                !current.completed
                            ) {
                                vm.delete(current.id)
                            }
                            finish()
                        },
                        onTitle = { vm.setTitle(current.id, it) },
                        onSource = { vm.setSource(current.id, it) },
                        onReceived = { vm.setReceived(current.id, it) },
                        onDue = { vm.setDue(current.id, it) },
                        onSend = { text, uris, onDone -> vm.addNote(current.id, text, uris, onDone) },
                        onUpdate = { noteId, text, removed, uris, onDone ->
                            vm.updateNote(noteId, text, removed, uris, onDone)
                        },
                        onDeleteNote = { vm.deleteNote(it) },
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.hideToodooSystemBars()
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_FOCUS = "focus"

        fun intent(context: Context, id: Long, focus: Boolean): Intent {
            return Intent(context, TodoActivity::class.java)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_FOCUS, focus)
        }
    }
}

class TodoViewModel(app: android.app.Application) : AndroidViewModel(app) {
    private val repo = ToodooApp.repo(app)
    private val todoId = MutableStateFlow(0L)
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.grandsphere.toodoo.data.AppSettings())
    val todo = todoId.flatMapLatest { id ->
        if (id == 0L) flowOf(null) else repo.observeTodo(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val notes = todoId.flatMapLatest { id ->
        if (id == 0L) flowOf(emptyList()) else repo.observeNotes(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toasts = messages.asSharedFlow()

    fun open(id: Long) {
        todoId.value = id
    }

    fun setTitle(id: Long, title: String) = launch { repo.setTitle(id, title) }
    fun setSource(id: Long, label: String) = launch { repo.setSourceLabel(id, label) }
    fun setReceived(id: Long, at: Long) = launch { repo.setReceivedAt(id, at) }
    fun setDue(id: Long, due: Long?) = launch { repo.setDueAt(id, due) }
    fun delete(id: Long) = launch { repo.deleteTodo(id) }
    fun deleteNote(id: Long) = launch { repo.deleteNote(id) }

    fun addNote(todoId: Long, text: String, uris: List<Uri>, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.addNote(todoId, text, uris) }
                .onSuccess { onDone() }
                .onFailure { messages.tryEmit(it.message ?: "Could not add the note") }
        }
    }

    fun updateNote(noteId: Long, text: String, removed: Set<Long>, uris: List<Uri>, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.updateNote(noteId, text, removed, uris) }
                .onSuccess { onDone() }
                .onFailure { messages.tryEmit(it.message ?: "Could not save the note") }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { messages.tryEmit(it.message ?: "Something went wrong") }
        }
    }
}

@Composable
private fun TodoScreen(
    todo: Todo,
    notes: List<NoteWithAttachments>,
    focusOnOpen: Boolean,
    onBack: () -> Unit,
    onTitle: (String) -> Unit,
    onSource: (String) -> Unit,
    onReceived: (Long) -> Unit,
    onDue: (Long) -> Unit,
    onSend: (String, List<Uri>, () -> Unit) -> Unit,
    onUpdate: (Long, String, Set<Long>, List<Uri>, () -> Unit) -> Unit,
    onDeleteNote: (Long) -> Unit,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var removed by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var rename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var sourceEdit by remember { mutableStateOf(false) }
    var sourceText by remember { mutableStateOf("") }
    var editingReceived by remember { mutableStateOf(false) }
    var editingDue by remember { mutableStateOf(false) }
    var selectedNotes by remember { mutableStateOf(setOf<Long>()) }
    var confirmNotes by remember { mutableStateOf(false) }
    var askShare by remember { mutableStateOf(false) }
    val lastHold = remember { longArrayOf(0L) }
    val pickingNow = remember { androidx.compose.runtime.mutableStateOf(false) }
    pickingNow.value = selectedNotes.isNotEmpty()
    fun holdNote(id: Long) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastHold[0] < 350) return
        lastHold[0] = now
        selectedNotes = if (selectedNotes.isEmpty()) setOf(id) else toggleNote(selectedNotes, id)
    }
    fun tapNote(id: Long) {
        if (android.os.SystemClock.uptimeMillis() - lastHold[0] < 800) return
        if (selectedNotes.isNotEmpty()) selectedNotes = toggleNote(selectedNotes, id)
    }
    var viewing by remember { mutableStateOf<String?>(null) }
    var gallery by remember { mutableStateOf<List<Attachment>?>(null) }
    val on = MaterialTheme.colorScheme.onBackground
    val bg = MaterialTheme.colorScheme.background
    val action = MaterialTheme.colorScheme.secondaryContainer

    LaunchedEffect(focusOnOpen) {
        if (focusOnOpen) {
            delay(200)
            runCatching {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
    }
    LaunchedEffect(notes.size) {
        if (notes.isNotEmpty()) listState.animateScrollToItem(notes.lastIndex)
    }
    BackHandler(enabled = selectedNotes.isNotEmpty()) { selectedNotes = emptySet() }

    fun clearComposer() {
        draft = ""
        pending = emptyList()
        editingId = null
        removed = emptySet()
    }

    val pickingNotes = selectedNotes.isNotEmpty()
    Column(Modifier.fillMaxSize().background(bg).imePadding()) {
        ToodooScreenBar(
            title = if (pickingNotes) "${selectedNotes.size} selected" else todo.title,
            onBack = { if (pickingNotes) selectedNotes = emptySet() else onBack() },
            onTitleClick = if (pickingNotes) {
                null
            } else {
                {
                    renameText = todo.title
                    rename = true
                }
            },
            actions = {
                if (pickingNotes) {
                    IconButton(onClick = {
                        val chosen = notes.filter { it.note.id in selectedNotes }
                        if (chosen.any { it.attachments.isNotEmpty() }) {
                            askShare = true
                        } else {
                            shareSelectedText(context, chosen)
                        }
                    }) {
                        SymbolIcon("share", contentDescription = "Share", tint = on)
                    }
                    IconButton(onClick = { confirmNotes = true }) {
                        SymbolIcon("delete", contentDescription = "Delete", tint = on)
                    }
                }
            },
        )
        Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        CollapsibleSection(
            title = "Edit",
            hint = "Source, when it arrived, and when it is due.",
        ) {
            MetaRow("Source", todo.sourceLabel.ifBlank { "Shared" }) {
                sourceText = todo.sourceLabel
                sourceEdit = true
            }
            MetaRow("Received", formatReceived(todo.receivedAt)) {
                editingReceived = true
            }
            MetaRow("Due by", todo.dueAt?.let { formatReceived(it) } ?: "None") {
                editingDue = true
            }
        }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(notes, key = { it.note.id }) { item ->
                NoteBubble(
                    item = item,
                    selected = item.note.id in selectedNotes,
                    onClick = { tapNote(item.note.id) },
                    onLongPress = { holdNote(item.note.id) },
                    allowLinks = {
                        !pickingNow.value && android.os.SystemClock.uptimeMillis() - lastHold[0] > 800
                    },
                    onImage = { path -> if (selectedNotes.isEmpty()) viewing = path },
                    onMore = { gallery = it },
                    onFile = { openDocument(context, it) },
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(bg)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            if (editingId != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Editing note", color = on.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { clearComposer() }) { Text("Cancel") }
                }
                val editing = notes.firstOrNull { it.note.id == editingId }
                editing?.attachments?.filter { it.id !in removed }?.forEach { attachment ->
                    PendingRow(attachment.displayName) { removed = removed + attachment.id }
                }
            }
            pending.forEach { uri ->
                PendingRow(pendingName(uri)) {
                    pending = pending - uri
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp, max = 120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text("Type a message…", color = on.copy(alpha = 0.4f), fontSize = 16.sp)
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = androidx.compose.ui.text.TextStyle(color = on, fontSize = 16.sp),
                        cursorBrush = SolidColor(action),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                AttachButton(onAttach = { pending = pending + it })
                IconButton(
                    onClick = {
                        val text = draft
                        val files = pending
                        val edit = editingId
                        val drop = removed
                        if (text.isBlank() && files.isEmpty() && (edit == null || notes.firstOrNull { it.note.id == edit }?.attachments?.none { it.id !in drop } != false)) {
                            return@IconButton
                        }
                        if (edit == null) onSend(text, files) { clearComposer() }
                        else onUpdate(edit, text, drop, files) { clearComposer() }
                    },
                ) {
                    SymbolIcon(
                        if (editingId == null) "send" else "check",
                        contentDescription = if (editingId == null) "Send" else "Save note",
                        tint = action,
                    )
                }
            }
        }
    }

    if (rename) {
        TextPrompt(
            title = "Name",
            value = renameText,
            onValue = { renameText = it },
            onDismiss = { rename = false },
            onConfirm = {
                onTitle(renameText)
                rename = false
            },
        )
    }
    if (editingReceived) {
        DateEntryDialog(
            initial = todo.receivedAt,
            onDismiss = { editingReceived = false },
            onConfirm = {
                onReceived(it)
                editingReceived = false
            },
        )
    }
    if (editingDue) {
        DateEntryDialog(
            initial = todo.dueAt ?: dueFromCreated(todo.receivedAt),
            onDismiss = { editingDue = false },
            onConfirm = {
                onDue(it)
                editingDue = false
            },
        )
    }
    if (sourceEdit) {
        TextPrompt(
            title = "Source",
            value = sourceText,
            onValue = { sourceText = it },
            onDismiss = { sourceEdit = false },
            onConfirm = {
                onSource(sourceText)
                sourceEdit = false
            },
        )
    }
    if (confirmNotes) {
        ToodooAlertDialog(
            onDismissRequest = { confirmNotes = false },
            title = { Text("Delete") },
            text = { Text("Delete ${selectedNotes.size} selected?") },
            confirmButton = {
                TextButton(onClick = {
                    val drop = selectedNotes
                    if (editingId != null && editingId in drop) clearComposer()
                    drop.forEach(onDeleteNote)
                    selectedNotes = emptySet()
                    confirmNotes = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmNotes = false }) { Text("Cancel") } },
        )
    }
    if (askShare) {
        val chosen = notes.filter { it.note.id in selectedNotes }
        ToodooAlertDialog(
            onDismissRequest = { askShare = false },
            title = { Text("Share") },
            text = { Text("Export the messages as text, or as a zip with that text and the files.") },
            confirmButton = {
                TextButton(onClick = {
                    askShare = false
                    shareSelectedText(context, chosen)
                }) { Text("Text") }
                TextButton(onClick = {
                    askShare = false
                    shareSelectedFiles(context, chosen)
                }) { Text("Files") }
            },
            dismissButton = { TextButton(onClick = { askShare = false }) { Text("Cancel") } },
        )
    }
    viewing?.let { path ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(bg)
                    .clickable { viewing = null },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = File(context.filesDir, path),
                    contentDescription = "Picture",
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
    gallery?.let { images ->
        Dialog(onDismissRequest = { gallery = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(bg)) {
                ToodooScreenBar(title = "Pictures", onBack = { gallery = null })
                LazyColumn(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(images, key = { it.id }) { image ->
                        AsyncImage(
                            model = File(context.filesDir, image.filePath),
                            contentDescription = image.displayName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewing = image.filePath },
                            contentScale = ContentScale.FillWidth,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachButton(onAttach: (Uri) -> Unit) {
    var addMenu by remember { mutableStateOf(false) }
    var cameraTarget by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val action = MaterialTheme.colorScheme.secondaryContainer
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach(onAttach)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraTarget
        if (ok && uri != null) onAttach(uri)
    }
    Box {
        IconButton(onClick = { addMenu = true }) {
            SymbolIcon("add", contentDescription = "Add picture or document", tint = action)
        }
        ToodooDropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
            DropdownMenuItem(
                text = { Text("Take picture") },
                onClick = {
                    addMenu = false
                    val dir = File(context.cacheDir, "tempFiles").apply { mkdirs() }
                    val file = File(dir, "camera-${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    cameraTarget = uri
                    camera.launch(uri)
                },
            )
            DropdownMenuItem(
                text = { Text("Choose file") },
                onClick = {
                    addMenu = false
                    picker.launch(arrayOf("*/*"))
                },
            )
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String, onClick: () -> Unit) {
    val on = MaterialTheme.colorScheme.onBackground
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = on.copy(alpha = 0.55f), fontSize = 14.sp, modifier = Modifier.width(96.dp))
        Text(value, color = on, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

private fun pendingName(uri: Uri): String {
    val raw = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty()
    return raw.ifBlank { "File" }
}

@Composable
private fun PendingRow(name: String, onRemove: () -> Unit) {
    val on = MaterialTheme.colorScheme.onBackground
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
        Text(name, color = on.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            SymbolIcon("close", contentDescription = "Remove", tint = on, size = 16.dp)
        }
    }
}

private fun toggleNote(selected: Set<Long>, id: Long): Set<Long> =
    if (id in selected) selected - id else selected + id

private fun selectedPlainText(items: List<NoteWithAttachments>): String =
    items.map { it.note.content.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")

private fun shareSelectedText(context: Context, items: List<NoteWithAttachments>) {
    val text = selectedPlainText(items)
    if (text.isEmpty()) return
    runCatching { sharePlainText(context, text) }
}

@Composable
private fun Modifier.holdSelects(onLongPress: () -> Unit): Modifier {
    val press = rememberUpdatedState(onLongPress)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(pass = PointerEventPass.Initial)
            val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                waitForUpOrCancellation(pass = PointerEventPass.Initial)
            }
            if (released == null) {
                press.value()
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }
}

private fun shareSelectedFiles(context: Context, items: List<NoteWithAttachments>) {
    val text = selectedPlainText(items)
    val files = items.flatMap { it.attachments }.map { attachment ->
        attachment.displayName.ifBlank { "file" } to File(context.filesDir, attachment.filePath)
    }
    if (text.isEmpty() && files.none { it.second.isFile }) return
    runCatching { shareNoteArchive(context, text, files) }
}

@Composable
private fun NoteBubble(
    item: NoteWithAttachments,
    selected: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    allowLinks: () -> Boolean,
    onImage: (String) -> Unit,
    onMore: (List<Attachment>) -> Unit,
    onFile: (Attachment) -> Unit,
) {
    val on = MaterialTheme.colorScheme.onBackground
    val action = MaterialTheme.colorScheme.secondaryContainer
    val images = item.attachments.filter { it.fileType == "Image" && !item.note.content.containsWebLink() }
    val files = item.attachments.filter { it.fileType != "Image" }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .then(if (selected) Modifier.border(2.dp, action, RoundedCornerShape(16.dp)) else Modifier)
            .holdSelects(onLongPress)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.note.content.isNotBlank()) {
                NoteText(item.note.content, on, allowLinks)
            }
            if (images.isNotEmpty()) {
                val shown = images.take(4)
                val columns = if (shown.size == 1) 1 else 2
                shown.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { image ->
                            AsyncImage(
                                model = File(LocalContext.current.filesDir, image.filePath),
                                contentDescription = image.displayName,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(if (shown.size == 1) 1.5f else 1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = { if (allowLinks()) onImage(image.filePath) else onClick() },
                                        onLongClick = onLongPress,
                                    ),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        if (row.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
                if (images.size > 4) {
                    Text(
                        "Show more",
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        fontSize = 14.sp,
                        modifier = Modifier.combinedClickable(
                            onClick = { if (allowLinks()) onMore(images) else onClick() },
                            onLongClick = onLongPress,
                        ),
                    )
                }
            }
            files.forEach { file ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { if (allowLinks()) onFile(file) else onClick() },
                            onLongClick = onLongPress,
                        )
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SymbolIcon("description", contentDescription = null, tint = on, size = 18.dp)
                    Text(
                        file.displayName,
                        color = on,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            val edited = item.note.editedAt - item.note.createdAt > 1000
            Text(
                formatReceived(item.note.createdAt) + if (edited) " · edited" else "",
                color = on.copy(alpha = 0.45f),
                fontSize = 11.sp,
            )
        }
    }
}

private val webLink = Regex("""(?i)\b(?:https?://|www\.)\S+""")

@Composable
private fun NoteText(text: String, color: androidx.compose.ui.graphics.Color, allowLinks: () -> Boolean) {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.secondaryContainer
    val annotated = buildAnnotatedString {
        var cursor = 0
        webLink.findAll(text).forEach { match ->
            append(text.substring(cursor, match.range.first))
            val raw = match.value.trimEnd('.', ',', ';', ':', ')', ']', '>')
            val href = if (raw.startsWith("www.", ignoreCase = true)) "https://$raw" else raw
            withLink(
                LinkAnnotation.Url(
                    href,
                    linkInteractionListener = LinkInteractionListener {
                        if (!allowLinks()) return@LinkInteractionListener
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(href)))
                        }
                    },
                ),
            ) {
                withStyle(SpanStyle(color = linkColor)) { append(match.value) }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
    Text(annotated, color = color, fontSize = 16.sp)
}

@Composable
private fun TextPrompt(
    title: String,
    value: String,
    onValue: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ToodooAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onValue,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 16.sp,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
