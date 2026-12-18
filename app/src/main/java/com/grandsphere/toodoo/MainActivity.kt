package com.grandsphere.toodoo

import android.app.Activity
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.grandsphere.toodoo.data.AppSettings
import com.grandsphere.toodoo.data.AutoSort
import com.grandsphere.toodoo.data.ExportKind
import com.grandsphere.toodoo.data.Todo
import com.grandsphere.toodoo.data.TodoFilter
import com.grandsphere.toodoo.data.autoSorted
import com.grandsphere.toodoo.data.cardSubtitle
import com.grandsphere.toodoo.data.forFilter
import com.grandsphere.toodoo.data.isShare
import com.grandsphere.toodoo.data.matchesQuery
import com.grandsphere.toodoo.data.orderedSlots
import com.grandsphere.toodoo.data.readSource
import com.grandsphere.toodoo.data.shareFile
import com.grandsphere.toodoo.data.shareMarker
import com.grandsphere.toodoo.data.shareNote
import com.grandsphere.toodoo.data.sharedStreams
import com.grandsphere.toodoo.ui.OrderScreen
import com.grandsphere.toodoo.ui.PriorityGold
import com.grandsphere.toodoo.ui.PriorityOnGold
import com.grandsphere.toodoo.ui.SymbolIcon
import com.grandsphere.toodoo.ui.ToodooAlertDialog
import com.grandsphere.toodoo.ui.ToodooTheme
import com.grandsphere.toodoo.ui.applyToodooImmersive
import com.grandsphere.toodoo.ui.hideToodooSystemBars
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.applyToodooImmersive(0xFF000000.toInt())
        handleShare(intent)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val todos by vm.todos.collectAsStateWithLifecycle()
            LaunchedEffect(settings.bgColor) { window.applyToodooImmersive(settings.bgColor) }
            val context = this
            LaunchedEffect(Unit) {
                vm.toasts.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            }
            val notes by vm.noteText.collectAsStateWithLifecycle()
            ToodooTheme(settings.fontScale, settings.appFontColor, settings.bgColor, settings.actionColor) {
                HomeScreen(
                    settings = settings,
                    todos = todos,
                    notes = notes,
                    onAdd = {
                        vm.add { id ->
                            startActivity(TodoActivity.intent(this, id, focus = true))
                        }
                    },
                    onOpen = { id -> startActivity(TodoActivity.intent(this, id, focus = false)) },
                    onComplete = vm::setCompleted,
                    onPriority = vm::setHighPriority,
                    onDelete = vm::delete,
                    onCompleteIds = vm::completeIds,
                    onDeleteIds = vm::deleteIds,
                    onReorder = vm::reorder,
                    onAutoSort = vm::autoSort,
                    onExportSelected = vm::exportSelected,
                    onShareSelected = vm::shareSelected,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.hideToodooSystemBars()
    }

    private fun handleShare(incoming: Intent?) {
        val share = incoming ?: return
        if (!share.isShare()) return
        val marker = shareMarker(share)
        val now = System.currentTimeMillis()
        if (marker == lastMarker && now - lastAt < 4000) return
        lastMarker = marker
        lastAt = now
        lifecycleScope.launch {
            val repo = ToodooApp.repo(application)
            val (pkg, label) = readSource(this@MainActivity, repo.currentSettings().additionalTag)
            val message = runCatching {
                val added = repo.ingestShare(
                    activity = this@MainActivity,
                    text = share.shareNote(share.getStringExtra(Intent.EXTRA_SUBJECT)),
                    subject = share.getStringExtra(Intent.EXTRA_SUBJECT),
                    streams = share.sharedStreams(),
                    sourcePackage = pkg,
                    sourceLabel = label,
                )
                if (added) "Added" else "Nothing to add"
            }.getOrElse { it.message ?: "Could not add" }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        }
    }

    companion object {
        private var lastMarker: String? = null
        private var lastAt: Long = 0
    }
}

class HomeViewModel(app: android.app.Application) : androidx.lifecycle.AndroidViewModel(app) {
    private val repo = ToodooApp.repo(app)
    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val todos = repo.todos
        .map<List<Todo>, List<Todo>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val noteText = repo.noteText.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    private val messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toasts = messages.asSharedFlow()

    fun add(onReady: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching { repo.addManualTodo() }
                .onSuccess { onReady(it) }
                .onFailure { messages.tryEmit(it.message ?: "Could not add") }
        }
    }

    fun setCompleted(todo: Todo, completed: Boolean) {
        viewModelScope.launch { repo.setCompleted(todo.id, completed) }
    }

    fun setHighPriority(todo: Todo, high: Boolean) {
        viewModelScope.launch { repo.setHighPriority(todo.id, high) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.deleteTodo(id) }
    }

    fun completeIds(ids: Set<Long>) {
        viewModelScope.launch { repo.setCompletedIds(ids, true) }
    }

    fun deleteIds(ids: Set<Long>) {
        viewModelScope.launch { repo.deleteTodos(ids) }
    }

    fun reorder(ids: List<Long>) {
        viewModelScope.launch {
            val current = todos.value ?: return@launch
            repo.applyOrder(current.orderedSlots(ids))
        }
    }

    fun autoSort(shown: List<Todo>, mode: AutoSort, ascending: Boolean) {
        reorder(shown.autoSorted(mode, ascending).map { it.id })
    }

    fun exportSelected(ids: Set<Long>, uri: Uri) {
        viewModelScope.launch {
            runCatching { repo.export(ExportKind.Json, uri, ids) }
                .onSuccess { messages.tryEmit("Exported") }
                .onFailure { messages.tryEmit(it.message ?: "Export failed") }
        }
    }

    fun shareSelected(ids: Set<Long>) {
        viewModelScope.launch {
            runCatching { repo.exportCache(ExportKind.Json, ids) }
                .onSuccess { file ->
                    runCatching { shareFile(getApplication(), file, "application/zip") }
                        .onFailure { messages.tryEmit(it.message ?: "Could not share") }
                }
                .onFailure { messages.tryEmit(it.message ?: "Export failed") }
        }
    }
}

