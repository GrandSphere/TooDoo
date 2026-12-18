package com.grandsphere.toodoo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import com.grandsphere.toodoo.data.AutoSort
import com.grandsphere.toodoo.data.Todo
import com.grandsphere.toodoo.data.cardSubtitle
import kotlin.math.abs

private val sortChoices = listOf(
    AutoSort.Date to "Date",
    AutoSort.Priority to "Priority",
    AutoSort.Name to "Name",
    AutoSort.Due to "Due",
)

@Composable
fun OrderScreen(
    todos: List<Todo>,
    onDismiss: () -> Unit,
    onReorder: (List<Long>) -> Unit,
    onDelete: (Long) -> Unit,
    onAutoSort: (AutoSort, Boolean) -> Unit,
) {
    var local by remember { mutableStateOf(todos) }
    val listState = rememberLazyListState()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var fromIndex by remember { mutableIntStateOf(-1) }
    var insertIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var grabInItemY by remember { mutableFloatStateOf(0f) }
    var itemStartOffset by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }
    var sortOpen by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(AutoSort.Date) }
    var ascending by remember { mutableStateOf(false) }
    val on = MaterialTheme.colorScheme.onBackground

    LaunchedEffect(todos.map { it.id to it.sortOrder }) { if (draggingId == null) local = todos }

    fun finishDrag() {
        if (draggingId != null && fromIndex in local.indices) {
            val next = local.toMutableList()
            val moved = next.removeAt(fromIndex)
            next.add(insertIndex.coerceIn(0, next.size), moved)
            if (next.map { it.id } != local.map { it.id }) {
                local = next
                onReorder(next.map { it.id })
            }
        }
        draggingId = null
        fromIndex = -1
        insertIndex = -1
        dragOffsetY = 0f
    }

    ToodooOverlay(onDismiss = onDismiss) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                SymbolIcon("arrow_back", contentDescription = "Back", tint = on)
            }
            Text("Order", color = on, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { sortOpen = true }) {
                    SymbolIcon("sort", contentDescription = "Auto sort", tint = on)
                }
                ToodooDropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    val bg = MaterialTheme.colorScheme.background
                    val action = MaterialTheme.colorScheme.secondaryContainer
                    sortChoices.forEach { (mode, label) ->
                        val chosen = sortMode == mode
                        DropdownMenuItem(
                            text = {
                                Text(label, color = if (chosen) bg else on, fontSize = 16.sp)
                            },
                            onClick = {
                                sortMode = mode
                                sortOpen = false
                                onAutoSort(mode, ascending)
                            },
                            modifier = if (chosen) Modifier.background(action) else Modifier,
                        )
                    }
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Ascending",
                            color = on,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Switch(
                            checked = ascending,
                            onCheckedChange = { checked ->
                                ascending = checked
                                onAutoSort(sortMode, checked)
                            },
                            modifier = Modifier.scale(LocalDensity.current.fontScale.coerceIn(0.7f, 1.4f)),
                        )
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                userScrollEnabled = draggingId == null,
            ) {
                itemsIndexed(local, key = { _, item -> item.id }) { index, item ->
                    val hidden = item.id == draggingId
                    val shift = when {
                        draggingId == null || fromIndex < 0 -> 0f
                        fromIndex < insertIndex && index in (fromIndex + 1)..insertIndex -> -rowHeightPx
                        fromIndex > insertIndex && index in insertIndex until fromIndex -> rowHeightPx
                        else -> 0f
                    }
                    OrderRow(
                        item = item,
                        hidden = hidden,
                        shiftY = shift,
                        onDelete = { onDelete(item.id) },
                        onHeight = { if (it > 0f && draggingId == null) rowHeightPx = it },
                        onDragStart = { innerY ->
                            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == item.id }
                            draggingId = item.id
                            fromIndex = local.indexOfFirst { it.id == item.id }
                            insertIndex = fromIndex
                            grabInItemY = innerY
                            itemStartOffset = info?.offset?.toFloat() ?: 0f
                            if (info != null) rowHeightPx = info.size.toFloat()
                            dragOffsetY = 0f
                        },
                        onDrag = { dy ->
                            dragOffsetY += dy
                            val fingerY = itemStartOffset + grabInItemY + dragOffsetY
                            val over = listState.layoutInfo.visibleItemsInfo.minByOrNull { vis ->
                                abs((vis.offset + vis.size / 2f) - fingerY)
                            }?.index
                            if (over != null) insertIndex = over
                        },
                        onDragEnd = { finishDrag() },
                    )
                }
            }
            val dragged = local.find { it.id == draggingId }
            if (dragged != null && fromIndex >= 0) {
                OrderRowContent(
                    item = dragged,
                    onDelete = {},
                    modifier = Modifier
                        .zIndex(2f)
                        .graphicsLayer {
                            translationY = itemStartOffset + dragOffsetY
                            scaleX = 1.02f
                            scaleY = 1.02f
                            shadowElevation = 12.dp.toPx()
                        }
                        .background(MaterialTheme.colorScheme.background),
                )
            }
        }
    }
}

@Composable
private fun OrderRow(
    item: Todo,
    hidden: Boolean,
    shiftY: Float,
    onDelete: () -> Unit,
    onHeight: (Float) -> Unit,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    OrderRowContent(
        item = item,
        onDelete = onDelete,
        modifier = Modifier
            .onSizeChanged { onHeight(it.height.toFloat()) }
            .clickable(enabled = !hidden, onClick = {})
            .pointerInput(item.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> onDragStart(offset.y) },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                    onDrag = { change, amount ->
                        change.consume()
                        onDrag(amount.y)
                    },
                )
            }
            .graphicsLayer {
                translationY = shiftY
                alpha = if (hidden) 0f else 1f
            },
    )
}

@Composable
private fun OrderRowContent(
    item: Todo,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val on = MaterialTheme.colorScheme.onBackground
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = on,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (item.completed) TextDecoration.LineThrough else null,
            )
            Text(
                item.cardSubtitle(),
                color = on.copy(alpha = 0.75f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
            SymbolIcon("close", contentDescription = "Delete", tint = on)
        }
    }
}
