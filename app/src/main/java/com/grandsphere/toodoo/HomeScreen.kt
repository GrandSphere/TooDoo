package com.grandsphere.toodoo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grandsphere.toodoo.data.AppSettings
import com.grandsphere.toodoo.data.AutoSort
import com.grandsphere.toodoo.data.Todo
import com.grandsphere.toodoo.data.TodoFilter
import com.grandsphere.toodoo.data.cardSubtitle
import com.grandsphere.toodoo.data.forFilter
import com.grandsphere.toodoo.data.matchesQuery
import com.grandsphere.toodoo.ui.OrderScreen
import com.grandsphere.toodoo.ui.PriorityGold
import com.grandsphere.toodoo.ui.PriorityOnGold
import com.grandsphere.toodoo.ui.SymbolIcon
import com.grandsphere.toodoo.ui.ToodooAlertDialog
import com.grandsphere.toodoo.ui.ToodooDropdownMenu
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    settings: AppSettings,
    todos: List<Todo>?,
    notes: Map<Long, String>,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onComplete: (Todo, Boolean) -> Unit,
    onPriority: (Todo, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onCompleteIds: (Set<Long>) -> Unit,
    onDeleteIds: (Set<Long>) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onAutoSort: (List<Todo>, AutoSort, Boolean) -> Unit,
    onExportSelected: (Set<Long>, Uri) -> Unit,
    onShareSelected: (Set<Long>) -> Unit,
) {
    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(TodoFilter.Incomplete) }
    var appQuery by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var pendingDelete by remember { mutableStateOf<Todo?>(null) }
    var confirmBulk by remember { mutableStateOf(false) }
    var orderOpen by remember { mutableStateOf(false) }
    var exportIds by remember { mutableStateOf(setOf<Long>()) }
    val searchFocus = remember { FocusRequester() }
    val saveSelected = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null && exportIds.isNotEmpty()) onExportSelected(exportIds, uri)
    }
    val shown = remember(todos, notes, filter, appQuery, searchQuery) {
        var rows = (todos ?: emptyList()).forFilter(filter)
        if (filter == TodoFilter.ByApp && appQuery.isNotBlank()) {
            rows = rows.filter { matchesQuery(it.sourceLabel, appQuery) }
        }
        if (filter == TodoFilter.Search && searchQuery.isNotBlank()) {
            rows = rows.filter { todo ->
                val hay = listOf(todo.title, todo.sourceLabel, notes[todo.id].orEmpty()).joinToString("\n")
                matchesQuery(hay, searchQuery)
            }
        }
        rows
    }
    val on = MaterialTheme.colorScheme.onBackground
    val bg = MaterialTheme.colorScheme.background
    val selecting = selected.isNotEmpty()

    LaunchedEffect(filter) {
        if (filter == TodoFilter.Search || filter == TodoFilter.ByApp) {
            runCatching { searchFocus.requestFocus() }
        }
    }

    BackHandler(enabled = drawerState.isOpen || selecting) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            selecting -> selected = emptySet()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(280.dp), drawerContainerColor = bg) {
                Column(
                    Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                        .padding(vertical = 12.dp),
                ) {
                    Text(
                        "TooDoo",
                        color = on,
                        fontSize = 22.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    )
                    DrawerItem("Order") {
                        scope.launch { drawerState.close() }
                        orderOpen = true
                    }
                    DrawerItem("Incomplete", selected = filter == TodoFilter.Incomplete) {
                        filter = if (filter == TodoFilter.Incomplete) TodoFilter.All else TodoFilter.Incomplete
                    }
                    DrawerItem("Complete", selected = filter == TodoFilter.Complete) {
                        filter = if (filter == TodoFilter.Complete) TodoFilter.All else TodoFilter.Complete
                    }
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = on.copy(alpha = 0.15f),
                    )
                    DrawerItem("About") {
                        scope.launch { drawerState.close() }
                        context.startActivity(Intent(context, AboutActivity::class.java))
                    }
                    DrawerItem("Settings") {
                        scope.launch { drawerState.close() }
                        context.startActivity(Intent(context, SettingsActivity::class.java))
                    }
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = on.copy(alpha = 0.15f),
                    )
                    DrawerItem("Quit") {
                        (context as? Activity)?.finishAffinity()
                    }
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize().background(bg)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    if (selecting) selected = emptySet() else scope.launch { drawerState.open() }
                }) {
                    SymbolIcon(if (selecting) "close" else "menu", contentDescription = if (selecting) "Cancel" else "Menu", tint = on)
                }
                Text(
                    if (selecting) "${selected.size} selected" else "TooDoo",
                    color = on,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                if (selecting) {
                    IconButton(onClick = {
                        exportIds = selected
                        saveSelected.launch("TooDoo.json.zip")
                    }) { SymbolIcon("download", contentDescription = "Export", tint = on) }
                    IconButton(onClick = { onShareSelected(selected) }) {
                        SymbolIcon("share", contentDescription = "Share", tint = on)
                    }
                    IconButton(onClick = {
                        onCompleteIds(selected)
                        selected = emptySet()
                    }) { SymbolIcon("check", contentDescription = "Complete", tint = on) }
                    IconButton(onClick = { confirmBulk = true }) {
                        SymbolIcon("delete", contentDescription = "Delete", tint = on)
                    }
                } else {
                    FilterMenu(filter) { item ->
                        filter = item
                        if (item == TodoFilter.ByApp) appQuery = ""
                    }
                    IconButton(onClick = onAdd) {
                        SymbolIcon("add", contentDescription = "Add todo", tint = on)
                    }
                }
            }
            if (filter == TodoFilter.Search || filter == TodoFilter.ByApp) {
                val query = if (filter == TodoFilter.Search) searchQuery else appQuery
                val hint = if (filter == TodoFilter.Search) "Search" else "Source"
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { next ->
                            if (filter == TodoFilter.Search) searchQuery = next else appQuery = next
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = on, fontSize = 16.sp),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocus)
                            .padding(vertical = 8.dp),
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) {
                                    Text(hint, color = on.copy(alpha = 0.4f), fontSize = 16.sp)
                                }
                                inner()
                            }
                        },
                    )
                }
            }
            if (todos != null && shown.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No todos", color = on.copy(alpha = 0.45f), fontSize = 16.sp)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shown, key = { it.id }) { todo ->
                        val picked = todo.id in selected
                        SwipeActions(
                            enabled = settings.swipeComplete && !selecting,
                            completed = todo.completed,
                            onToggleComplete = { onComplete(todo, !todo.completed) },
                            onTogglePriority = { onPriority(todo, !todo.highPriority) },
                        ) {
                            TodoCard(
                                todo = todo,
                                compact = settings.compactMode,
                                highlightPriority = settings.priorityHighlight,
                                selected = picked,
                                onOpen = {
                                    if (selecting) selected = toggle(selected, todo.id) else onOpen(todo.id)
                                },
                                onComplete = { onComplete(todo, it) },
                                onLongPress = { selected = if (selecting) toggle(selected, todo.id) else setOf(todo.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (orderOpen) {
        OrderScreen(
            todos = shown,
            onDismiss = { orderOpen = false },
            onReorder = onReorder,
            onDelete = { id -> pendingDelete = todos?.firstOrNull { it.id == id } },
            onAutoSort = { mode, ascending -> onAutoSort(shown, mode, ascending) },
        )
    }

    pendingDelete?.let { todo ->
        ToodooAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete") },
            text = { Text("Delete “${todo.title}”?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(todo.id)
                    selected = selected - todo.id
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
    if (confirmBulk) {
        ToodooAlertDialog(
            onDismissRequest = { confirmBulk = false },
            title = { Text("Delete") },
            text = { Text("Delete ${selected.size} selected?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteIds(selected)
                    selected = emptySet()
                    confirmBulk = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmBulk = false }) { Text("Cancel") } },
        )
    }
}

private val filterChoices = listOf(
    TodoFilter.Incomplete to "Incomplete",
    TodoFilter.Complete to "Complete",
    TodoFilter.HighPriority to "High priority",
    TodoFilter.All to "All",
    TodoFilter.ByApp to "Source",
    TodoFilter.Search to "Search",
)

private fun toggle(selected: Set<Long>, id: Long): Set<Long> =
    if (id in selected) selected - id else selected + id

@Composable
private fun DrawerItem(label: String, selected: Boolean = false, onClick: () -> Unit) {
    val action = MaterialTheme.colorScheme.secondaryContainer
    val bg = MaterialTheme.colorScheme.background
    val on = MaterialTheme.colorScheme.onBackground
    Text(
        label,
        color = if (selected) bg else on,
        fontSize = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) action else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

@Composable
private fun FilterMenu(filter: TodoFilter, onFilter: (TodoFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val on = MaterialTheme.colorScheme.onBackground
    val bg = MaterialTheme.colorScheme.background
    val action = MaterialTheme.colorScheme.secondaryContainer
    Box {
        IconButton(onClick = { open = true }) {
            SymbolIcon("filter_list", contentDescription = "Filter", tint = on)
        }
        ToodooDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            filterChoices.forEach { (item, label) ->
                val chosen = filter == item
                DropdownMenuItem(
                    text = { Text(label, color = if (chosen) bg else on) },
                    onClick = {
                        open = false
                        onFilter(item)
                    },
                    modifier = if (chosen) Modifier.background(action) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun SwipeActions(
    enabled: Boolean,
    completed: Boolean,
    onToggleComplete: () -> Unit,
    onTogglePriority: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val completeAction = rememberUpdatedState(onToggleComplete)
    val priorityAction = rememberUpdatedState(onTogglePriority)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> completeAction.value()
                SwipeToDismissBoxValue.EndToStart -> priorityAction.value()
                else -> Unit
            }
            false
        },
    )
    val action = MaterialTheme.colorScheme.secondaryContainer
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            if (state.progress > 0f) {
                val fromStart = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (fromStart) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    SymbolIcon(
                        when {
                            fromStart && completed -> "undo"
                            fromStart -> "check"
                            else -> "star"
                        },
                        contentDescription = null,
                        tint = action,
                    )
                }
            }
        },
    ) {
        content()
    }
}

@Composable
private fun TodoCard(
    todo: Todo,
    compact: Boolean,
    highlightPriority: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onComplete: (Boolean) -> Unit,
    onLongPress: () -> Unit,
) {
    val marked = todo.highPriority
    val useAction = marked && highlightPriority
    val bg = MaterialTheme.colorScheme.background
    val action = MaterialTheme.colorScheme.secondaryContainer
    val on = when {
        useAction -> bg
        marked -> PriorityOnGold
        else -> MaterialTheme.colorScheme.onBackground
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 56.dp else 84.dp)
            .then(
                if (selected) Modifier.border(2.dp, action, RoundedCornerShape(20.dp)) else Modifier,
            ),
        shape = RoundedCornerShape(20.dp),
        color = when {
            useAction -> action
            marked -> PriorityGold
            else -> {
                val tint = MaterialTheme.colorScheme.surfaceVariant
                Color(
                    red = tint.red * 0.4f + bg.red * 0.6f,
                    green = tint.green * 0.4f + bg.green * 0.6f,
                    blue = tint.blue * 0.4f + bg.blue * 0.6f,
                    alpha = 1f,
                )
            }
        },
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .combinedClickable(
                        onClick = onOpen,
                        onLongClick = onLongPress,
                    ),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    todo.title,
                    color = on,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (todo.completed) TextDecoration.LineThrough else null,
                )
                if (!compact) {
                    Text(
                        todo.cardSubtitle(),
                        color = on.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Checkbox(
                checked = todo.completed,
                onCheckedChange = onComplete,
                colors = CheckboxDefaults.colors(
                    checkedColor = if (marked) on else action,
                    uncheckedColor = if (marked) on else on.copy(alpha = 0.7f),
                    checkmarkColor = when {
                        useAction -> action
                        marked -> PriorityGold
                        else -> bg
                    },
                ),
                modifier = Modifier.semantics { contentDescription = "Complete" },
            )
        }
    }
}
