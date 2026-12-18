package com.grandsphere.toodoo.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ExportKind { Json, Database }

object Backup {
    const val FORMAT = "TooDoo"
    private const val SCHEMA = 1

    suspend fun exportZip(context: Context, db: AppDatabase, kind: ExportKind, dest: Uri, onlyIds: Set<Long>? = null) {
        val file = File(context.cacheDir, "tempFiles/toodoo-build.zip")
        file.parentFile?.mkdirs()
        write(context, db, kind, file, onlyIds)
        context.contentResolver.openOutputStream(dest)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: error("Could not write the export")
        file.delete()
    }

    suspend fun exportToCache(context: Context, db: AppDatabase, kind: ExportKind, onlyIds: Set<Long>? = null): File {
        val name = if (kind == ExportKind.Json) "TooDoo.json.zip" else "TooDoo.db.zip"
        val file = File(context.cacheDir, "tempFiles/$name")
        file.parentFile?.mkdirs()
        write(context, db, kind, file, onlyIds)
        return file
    }

    fun stage(context: Context, uri: Uri): File {
        val temp = File(context.cacheDir, "tempFiles/toodoo-stage.bin")
        temp.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { input.copyTo(it) }
        } ?: error("Could not read the file")
        return temp
    }

    fun replacesDatabase(file: File): Boolean {
        val header = ByteArray(16)
        file.inputStream().use { if (it.read(header) <= 0) return false }
        if (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
            ZipFile(file).use { zip ->
                val json = zip.getEntry("toodoo.json") != null
                val database = zip.getEntry("TooDoo.db") != null
                return database && !json
            }
        }
        return String(header, Charsets.UTF_8).startsWith("SQLite format 3")
    }

    /** True when the database was replaced and the process must restart. */
    suspend fun import(context: Context, db: AppDatabase, uri: Uri): Boolean {
        val temp = File(context.cacheDir, "tempFiles/toodoo-import.bin")
        temp.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { input.copyTo(it) }
        } ?: error("Could not read the file")
        return try {
            importFile(context, db, temp)
        } finally {
            temp.delete()
        }
    }

    suspend fun importStaged(context: Context, db: AppDatabase, file: File): Boolean {
        return importFile(context, db, file)
    }

    private suspend fun write(context: Context, db: AppDatabase, kind: ExportKind, dest: File, onlyIds: Set<Long>?) {
        when (kind) {
            ExportKind.Json -> writeJsonZip(context, db, dest, onlyIds)
            ExportKind.Database -> writeDatabaseZip(context, db, dest)
        }
    }

    private suspend fun importFile(context: Context, db: AppDatabase, file: File): Boolean {
        val header = ByteArray(16)
        file.inputStream().use { stream ->
            if (stream.read(header) <= 0) error("The file is empty")
        }
        if (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
            return importZip(context, db, file)
        }
        if (String(header, Charsets.UTF_8).startsWith("SQLite format 3")) {
            replaceDatabase(context, file, emptyList())
            return true
        }
        val text = file.readText()
        if (text.trimStart().startsWith("{")) {
            importJson(context, db, text, emptyMap())
            return false
        }
        error("That file is not a TooDoo backup")
    }

    private suspend fun importZip(context: Context, db: AppDatabase, file: File): Boolean {
        val staging = File(context.cacheDir, "tempFiles/unzip-${System.nanoTime()}")
        staging.mkdirs()
        var json: String? = null
        var database: File? = null
        val packed = mutableMapOf<String, File>()
        try {
            ZipInputStream(file.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = safeZipName(entry.name)
                    if (name != null && !entry.isDirectory) {
                        val out = File(staging, name.replace('/', '_'))
                        FileOutputStream(out).use { zip.copyTo(it) }
                        when (name) {
                            "toodoo.json" -> json = out.readText()
                            "TooDoo.db" -> database = out
                            else -> packed[name] = out
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val jsonText = json
            if (jsonText != null) {
                importJson(context, db, jsonText, packed)
                return false
            }
            val dbFile = database ?: error("The archive has no TooDoo backup")
            replaceDatabase(context, dbFile, packed.toList())
            return true
        } finally {
            staging.deleteRecursively()
        }
    }

    private suspend fun importJson(
        context: Context,
        db: AppDatabase,
        text: String,
        packed: Map<String, File>,
    ) {
        val root = JSONObject(text)
        if (root.optString("format") != FORMAT && root.optString("app") != FORMAT) error("That file is not a TooDoo backup")
        val settingsJson = root.optJSONObject("settings")
        if (root.optString("intent") != "entries" && settingsJson != null) {
            val existing = db.settingsDao().get() ?: AppSettings()
            db.settingsDao().upsert(
                existing.copy(
                    bgColor = settingsJson.optLong("bgColor", existing.bgColor.toULongBits()).toInt(),
                    appFontColor = settingsJson.optLong("appFontColor", existing.appFontColor.toULongBits()).toInt(),
                    actionColor = settingsJson.optLong("actionColor", existing.actionColor.toULongBits()).toInt(),
                    fontScale = settingsJson.optDouble("fontScale", existing.fontScale.toDouble()).toFloat(),
                    swipeComplete = if (settingsJson.has("swipeComplete")) settingsJson.optBoolean("swipeComplete") else existing.swipeComplete,
                    compactMode = if (settingsJson.has("compactMode")) settingsJson.optBoolean("compactMode") else existing.compactMode,
                    additionalTag = if (settingsJson.has("additionalTag")) settingsJson.optBoolean("additionalTag") else existing.additionalTag,
                    priorityHighlight = if (settingsJson.has("priorityHighlight")) settingsJson.optBoolean("priorityHighlight") else existing.priorityHighlight,
                ),
            )
        }
        val todos = root.optJSONArray("todos") ?: JSONArray()
        db.withTransaction {
            for (index in 0 until todos.length()) {
                val item = todos.getJSONObject(index)
                val todoId = db.todoDao().insert(
                    Todo(
                        title = item.optString("title").ifBlank { "Todo" }.take(120),
                        dueAt = if (item.isNull("dueAt")) null else item.optLong("dueAt"),
                        completed = item.optBoolean("completed"),
                        highPriority = item.optBoolean("highPriority"),
                        sourcePackage = item.optString("sourcePackage"),
                        sourceLabel = item.optString("sourceLabel").ifBlank { "Shared" },
                        receivedAt = item.optLong("receivedAt", System.currentTimeMillis()),
                        sortOrder = item.optInt("sortOrder", index),
                    ),
                )
                val notes = item.optJSONArray("notes") ?: JSONArray()
                for (noteIndex in 0 until notes.length()) {
                    val noteJson = notes.getJSONObject(noteIndex)
                    val now = System.currentTimeMillis()
                    val noteId = db.noteDao().insert(
                        Note(
                            todoId = todoId,
                            content = noteJson.optString("content"),
                            createdAt = noteJson.optLong("createdAt", now),
                            editedAt = noteJson.optLong("editedAt", now),
                        ),
                    )
                    val attachments = noteJson.optJSONArray("attachments") ?: JSONArray()
                    for (fileIndex in 0 until attachments.length()) {
                        val fileJson = attachments.getJSONObject(fileIndex)
                        val key = fileJson.optString("file")
                        val stored = packed[key] ?: continue
                        val safe = sanitizeFileName(fileJson.optString("displayName").ifBlank { "file" })
                        val relative = "Files/${System.nanoTime()}_$safe"
                        val dest = File(context.filesDir, relative)
                        dest.parentFile?.mkdirs()
                        stored.copyTo(dest, overwrite = true)
                        db.attachmentDao().insert(
                            Attachment(
                                noteId = noteId,
                                fileType = fileJson.optString("fileType").ifBlank { "Document" },
                                displayName = fileJson.optString("displayName").ifBlank { safe },
                                filePath = relative,
                                createdAt = fileJson.optLong("createdAt", now),
                            ),
                        )
                    }
                }
            }
        }
    }

    private suspend fun writeJsonZip(context: Context, db: AppDatabase, dest: File, onlyIds: Set<Long>?) {
        val settings = db.settingsDao().get() ?: AppSettings()
        val todos = db.todoDao().all().let { rows ->
            if (onlyIds == null) rows else rows.filter { it.id in onlyIds }
        }
        val used = HashSet<String>()
        val files = mutableListOf<Pair<String, File>>()
        val todoArray = JSONArray()
        todos.forEach { todo ->
            val noteArray = JSONArray()
            db.noteDao().listForTodo(todo.id).forEach { note ->
                val attachmentArray = JSONArray()
                db.attachmentDao().listForNote(note.id).forEach { attachment ->
                    val safe = sanitizeFileName(attachment.displayName)
                    var entry = "files/${note.id}_$safe"
                    var salt = 1
                    while (!used.add(entry)) {
                        entry = "files/${note.id}_${salt}_$safe"
                        salt++
                    }
                    val source = File(context.filesDir, attachment.filePath)
                    if (source.exists()) files += entry to source
                    attachmentArray.put(
                        JSONObject()
                            .put("fileType", attachment.fileType)
                            .put("displayName", attachment.displayName)
                            .put("file", entry)
                            .put("createdAt", attachment.createdAt),
                    )
                }
                noteArray.put(
                    JSONObject()
                        .put("content", note.content)
                        .put("createdAt", note.createdAt)
                        .put("editedAt", note.editedAt)
                        .put("attachments", attachmentArray),
                )
            }
            todoArray.put(
                JSONObject()
                    .put("title", todo.title)
                    .put("dueAt", todo.dueAt ?: JSONObject.NULL)
                    .put("completed", todo.completed)
                    .put("highPriority", todo.highPriority)
                    .put("sourcePackage", todo.sourcePackage)
                    .put("sourceLabel", todo.sourceLabel)
                    .put("receivedAt", todo.receivedAt)
                    .put("sortOrder", todo.sortOrder)
                    .put("notes", noteArray),
            )
        }
        val entriesOnly = onlyIds != null
        val root = JSONObject()
            .put("app", FORMAT)
            .put("intent", if (entriesOnly) "entries" else "backup")
            .put("format", FORMAT)
            .put("schemaVersion", SCHEMA)
            .put("todos", todoArray)
        if (!entriesOnly) {
            root.put(
                "settings",
                JSONObject()
                    .put("bgColor", settings.bgColor.toULongBits())
                    .put("appFontColor", settings.appFontColor.toULongBits())
                    .put("actionColor", settings.actionColor.toULongBits())
                    .put("fontScale", settings.fontScale.toDouble())
                    .put("swipeComplete", settings.swipeComplete)
                    .put("compactMode", settings.compactMode)
                    .put("additionalTag", settings.additionalTag)
                    .put("priorityHighlight", settings.priorityHighlight),
            )
        }
        ZipOutputStream(FileOutputStream(dest)).use { zip ->
            zip.putNextEntry(ZipEntry("toodoo.json"))
            zip.write(root.toString(2).toByteArray())
            zip.closeEntry()
            files.forEach { (entryName, file) ->
                zip.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun writeDatabaseZip(context: Context, db: AppDatabase, dest: File) {
        val cursor = db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)")
        cursor.use { it.moveToFirst() }
        val database = context.getDatabasePath("TooDoo.db")
        ZipOutputStream(FileOutputStream(dest)).use { zip ->
            zip.putNextEntry(ZipEntry("TooDoo.db"))
            database.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            File(context.filesDir, "Files").listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                zip.putNextEntry(ZipEntry("Files/${file.name}"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun replaceDatabase(context: Context, database: File, packed: List<Pair<String, File>>) {
        AppDatabase.reset()
        context.deleteDatabase("TooDoo.db")
        val target = context.getDatabasePath("TooDoo.db")
        target.parentFile?.mkdirs()
        database.copyTo(target, overwrite = true)
        File(target.path + "-wal").delete()
        File(target.path + "-shm").delete()
        val files = File(context.filesDir, "Files")
        files.deleteRecursively()
        files.mkdirs()
        packed.forEach { (name, stored) ->
            if (!name.startsWith("Files/")) return@forEach
            val dest = File(context.filesDir, name)
            val root = files.canonicalFile
            if (!dest.canonicalFile.path.startsWith(root.path)) return@forEach
            dest.parentFile?.mkdirs()
            stored.copyTo(dest, overwrite = true)
        }
    }
}

private fun safeZipName(name: String): String? {
    val clean = name.replace('\\', '/').trimStart('/')
    if (clean.isEmpty() || clean.contains("..")) return null
    return clean
}

private fun Int.toULongBits(): Long = this.toLong() and 0xFFFFFFFFL
