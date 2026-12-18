package com.grandsphere.toodoo.data

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class ToodooRepository(private val context: Context) {
    private val db = AppDatabase.get(context)

    val settings: Flow<AppSettings> = db.settingsDao().observe().map { it ?: AppSettings() }
    val todos: Flow<List<Todo>> = db.todoDao().observeAll()
    val noteText: Flow<Map<Long, String>> = db.noteDao().observeSnippets().map { rows ->
        rows.groupBy { it.todoId }.mapValues { (_, notes) -> notes.joinToString("\n") { it.content } }
    }

    fun observeTodo(id: Long): Flow<Todo?> = db.todoDao().observe(id)

    fun observeNotes(id: Long): Flow<List<NoteWithAttachments>> = db.noteDao().observeForTodo(id)

    suspend fun addManualTodo(): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db.todoDao().insert(
            Todo(
                title = "Todo",
                sourceLabel = "Added",
                receivedAt = now,
                dueAt = dueFromCreated(now),
                sortOrder = topSlot(),
            ),
        )
    }

    private suspend fun topSlot(): Int = (db.todoDao().minSort() ?: 0) - 1

    suspend fun ingestShare(activity: Activity, text: String, subject: String?, streams: List<Uri>, sourcePackage: String, sourceLabel: String): Boolean =
        withContext(Dispatchers.IO) {
            val stored = mutableListOf<StoredFile>()
            var copyError: String? = null
            val linked = text.containsWebLink()
            streams.forEach { uri ->
                if (linked && classify(context, uri, displayName(context, uri)) == "Image") return@forEach
                runCatching { storeUri(context, uri) }
                    .onSuccess { stored += it }
                    .onFailure { error ->
                        android.util.Log.w("TooDoo", "Could not copy $uri", error)
                        copyError = error.message ?: "Could not read the shared file"
                    }
            }
            if (text.isBlank() && stored.isEmpty()) {
                if (copyError != null) error(copyError!!)
                return@withContext false
            }
            try {
                db.withTransaction {
                    val now = System.currentTimeMillis()
                    val todoId = db.todoDao().insert(
                        Todo(
                            title = shareTitle(subject, text, stored.firstOrNull()?.displayName),
                            sourcePackage = sourcePackage,
                            sourceLabel = sourceLabel.ifBlank { "Shared" },
                            receivedAt = now,
                            dueAt = dueFromCreated(now),
                            sortOrder = topSlot(),
                        ),
                    )
                    val noteId = db.noteDao().insert(
                        Note(
                            todoId = todoId,
                            content = text.trim(),
                            createdAt = now,
                            editedAt = now,
                        ),
                    )
                    stored.forEach { file ->
                        db.attachmentDao().insert(
                            Attachment(
                                noteId = noteId,
                                fileType = file.fileType,
                                displayName = file.displayName,
                                filePath = file.relativePath,
                                createdAt = now,
                            ),
                        )
                    }
                }
                true
            } catch (error: Exception) {
                stored.forEach { deleteStored(context, it.relativePath) }
                throw error
            }
        }

    suspend fun setCompleted(id: Long, completed: Boolean) = withContext(Dispatchers.IO) {
        db.todoDao().setCompleted(id, completed)
    }

    suspend fun setCompletedIds(ids: Collection<Long>, completed: Boolean) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) db.todoDao().setCompletedIds(ids, completed)
    }

    suspend fun clearCompleted() {
        val ids = withContext(Dispatchers.IO) {
            db.todoDao().all().filter { it.completed }.map { it.id }
        }
        deleteTodos(ids)
    }

    suspend fun deleteTodos(ids: Collection<Long>) = withContext(Dispatchers.IO) {
        ids.forEach { id ->
            val paths = db.attachmentDao().pathsForTodo(id)
            db.todoDao().delete(id)
            paths.forEach { deleteStored(context, it) }
        }
    }

    suspend fun applyOrder(pairs: List<Pair<Long, Int>>) = withContext(Dispatchers.IO) {
        db.withTransaction {
            pairs.forEach { (id, order) -> db.todoDao().setSort(id, order) }
        }
    }

    suspend fun setHighPriority(id: Long, high: Boolean) = withContext(Dispatchers.IO) {
        db.todoDao().setHighPriority(id, high)
    }

    suspend fun deleteTodo(id: Long) = withContext(Dispatchers.IO) {
        val paths = db.attachmentDao().pathsForTodo(id)
        db.todoDao().delete(id)
        paths.forEach { deleteStored(context, it) }
    }

    suspend fun setTitle(id: Long, title: String) = withContext(Dispatchers.IO) {
        val clean = title.trim().take(120)
        if (clean.isNotEmpty()) db.todoDao().setTitle(id, clean)
    }

    suspend fun setSourceLabel(id: Long, label: String) = withContext(Dispatchers.IO) {
        val clean = label.trim().ifBlank { "Shared" }.take(80)
        db.todoDao().setSourceLabel(id, clean)
    }

    suspend fun setReceivedAt(id: Long, at: Long) = withContext(Dispatchers.IO) {
        db.todoDao().setReceivedAt(id, at)
    }

    suspend fun setDueAt(id: Long, due: Long?) = withContext(Dispatchers.IO) {
        db.todoDao().setDueAt(id, due)
    }

    suspend fun currentSettings(): AppSettings = withContext(Dispatchers.IO) {
        db.settingsDao().get() ?: AppSettings()
    }

    suspend fun updateSettings(block: (AppSettings) -> AppSettings) = withContext(Dispatchers.IO) {
        val current = db.settingsDao().get() ?: AppSettings()
        db.settingsDao().upsert(block(current))
    }

    suspend fun addNote(todoId: Long, text: String, uris: List<Uri>) = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty() && uris.isEmpty()) return@withContext
        val stored = uris.map { storeUri(context, it) }
        try {
            db.withTransaction {
                val now = System.currentTimeMillis()
                val noteId = db.noteDao().insert(
                    Note(todoId = todoId, content = clean, createdAt = now, editedAt = now),
                )
                stored.forEach { file ->
                    db.attachmentDao().insert(
                        Attachment(
                            noteId = noteId,
                            fileType = file.fileType,
                            displayName = file.displayName,
                            filePath = file.relativePath,
                            createdAt = now,
                        ),
                    )
                }
                val todo = db.todoDao().get(todoId)
                if (todo != null && todo.title == "Todo") {
                    val line = firstLineTitle(clean)
                    if (line != null) db.todoDao().setTitle(todoId, line)
                }
            }
        } catch (error: Exception) {
            stored.forEach { deleteStored(context, it.relativePath) }
            throw error
        }
    }

    suspend fun updateNote(noteId: Long, text: String, removeIds: Set<Long>, addUris: List<Uri>) =
        withContext(Dispatchers.IO) {
            val clean = text.trim()
            val remaining = db.attachmentDao().listForNote(noteId).count { it.id !in removeIds }
            if (clean.isEmpty() && remaining == 0 && addUris.isEmpty()) {
                error("A note needs text or a file")
            }
            val stored = addUris.map { storeUri(context, it) }
            try {
                val doomed = db.withTransaction {
                    val note = db.noteDao().get(noteId) ?: error("Note missing")
                    db.noteDao().update(note.copy(content = clean, editedAt = System.currentTimeMillis()))
                    val removed = if (removeIds.isEmpty()) emptyList() else db.attachmentDao().getByIds(removeIds)
                    if (removeIds.isNotEmpty()) db.attachmentDao().deleteIds(removeIds)
                    val now = System.currentTimeMillis()
                    stored.forEach { file ->
                        db.attachmentDao().insert(
                            Attachment(
                                noteId = noteId,
                                fileType = file.fileType,
                                displayName = file.displayName,
                                filePath = file.relativePath,
                                createdAt = now,
                            ),
                        )
                    }
                    removed.map { it.filePath }
                }
                doomed.forEach { deleteStored(context, it) }
            } catch (error: Exception) {
                stored.forEach { deleteStored(context, it.relativePath) }
                throw error
            }
        }

    suspend fun deleteNote(noteId: Long) = withContext(Dispatchers.IO) {
        val paths = db.attachmentDao().pathsForNote(noteId)
        db.noteDao().delete(noteId)
        paths.forEach { deleteStored(context, it) }
    }

    suspend fun export(kind: ExportKind, dest: Uri, onlyIds: Set<Long>? = null) = withContext(Dispatchers.IO) {
        Backup.exportZip(context, db, kind, dest, onlyIds)
    }

    suspend fun exportCache(kind: ExportKind, onlyIds: Set<Long>? = null): File = withContext(Dispatchers.IO) {
        Backup.exportToCache(context, db, kind, onlyIds)
    }

    suspend fun stageImport(uri: Uri): File = withContext(Dispatchers.IO) {
        Backup.stage(context, uri)
    }

    fun stagedReplacesDatabase(file: File): Boolean = Backup.replacesDatabase(file)

    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        Backup.import(context, db, uri)
    }

    suspend fun importStaged(file: File): Boolean = withContext(Dispatchers.IO) {
        Backup.importStaged(context, db, file)
    }
}
