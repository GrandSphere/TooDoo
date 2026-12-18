package com.grandsphere.toodoo.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class TodoFilter { Incomplete, Complete, HighPriority, All, ByApp, Search }

enum class AutoSort { Date, Priority, Name, Due }

private val webLink = Regex("""(?i)\b(?:https?://|www\.)\S+""")

fun String.containsWebLink(): Boolean = webLink.containsMatchIn(this)

fun dueFromCreated(created: Long): Long {
    val calendar = Calendar.getInstance()
    calendar.timeInMillis = created
    calendar.add(Calendar.DAY_OF_YEAR, 7)
    return calendar.timeInMillis
}

fun Todo.hasOnlyDefaultDue(): Boolean {
    val due = dueAt ?: return true
    return kotlin.math.abs(due - dueFromCreated(receivedAt)) < 120_000
}

fun formatReceived(at: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(at))

fun formatDue(at: Long): String =
    SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(at))

fun Todo.cardSubtitle(): String {
    val label = sourceLabel.ifBlank { "Shared" }
    val due = dueAt?.let { " · Due ${formatDue(it)}" }.orEmpty()
    return "${formatReceived(receivedAt)}$due · $label"
}

fun List<Todo>.forFilter(filter: TodoFilter): List<Todo> {
    val rows = when (filter) {
        TodoFilter.Incomplete -> filter { !it.completed }
        TodoFilter.Complete -> filter { it.completed }
        TodoFilter.HighPriority -> filter { it.highPriority }
        TodoFilter.All, TodoFilter.ByApp, TodoFilter.Search -> this
    }
    return rows.sortedBy { it.sortOrder }
}

/** Topiks-style search: every word must appear, and a word starting with ! is excluded. */
fun matchesQuery(text: String, query: String): Boolean {
    val includes = mutableListOf<String>()
    val excludes = mutableListOf<String>()
    query.split(" ").forEach { part ->
        val token = part.trim()
        if (token.isEmpty()) return@forEach
        if (token.startsWith("!") && token.length > 1) excludes += token.drop(1).lowercase()
        else if (!token.startsWith("!")) includes += token.lowercase()
    }
    if (includes.isEmpty() && excludes.isEmpty()) return true
    val hay = text.lowercase()
    return includes.all { it in hay } && excludes.none { it in hay }
}

fun List<Todo>.orderedSlots(shownIdsInOrder: List<Long>): List<Pair<Long, Int>> {
    val slots = filter { it.id in shownIdsInOrder.toSet() }.map { it.sortOrder }.sorted()
    return shownIdsInOrder.mapIndexedNotNull { index, id ->
        slots.getOrNull(index)?.let { id to it }
    }
}

fun List<Todo>.autoSorted(mode: AutoSort, ascending: Boolean): List<Todo> {
    val sorted = when (mode) {
        AutoSort.Date -> sortedBy { it.receivedAt }
        AutoSort.Priority -> sortedBy { if (it.highPriority) 1 else 0 }
        AutoSort.Name -> sortedBy { it.title.lowercase() }
        AutoSort.Due -> emptyList()
    }
    if (mode == AutoSort.Due) {
        val dated = filter { it.dueAt != null }.sortedBy { it.dueAt }
        val open = filter { it.dueAt == null }
        return (if (ascending) dated else dated.asReversed()) + open
    }
    return if (ascending) sorted else sorted.asReversed()
}

fun shareTitle(subject: String?, text: String, fileName: String?): String {
    val subjectText = subject?.trim().orEmpty()
    if (subjectText.isNotEmpty()) return subjectText.take(120)
    val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    if (line.isNotEmpty()) return line.take(120)
    val name = fileName?.substringBeforeLast('.')?.trim().orEmpty()
    if (name.isNotEmpty() && !name.equals("file", ignoreCase = true)) return name.take(120)
    return "Todo"
}

fun firstLineTitle(text: String): String? {
    val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
    return line.take(120)
}
