package com.grandsphere.toodoo.data

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class StoredFile(
    val relativePath: String,
    val displayName: String,
    val fileType: String,
)

fun storeUri(context: Context, uri: Uri): StoredFile {
    val display = displayName(context, uri)
    val safe = sanitizeFileName(display)
    val type = classify(context, uri, display)
    val relative = "Files/${System.nanoTime()}_$safe"
    val dest = File(context.filesDir, relative)
    dest.parentFile?.mkdirs()
    context.contentResolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
    } ?: error("Could not read the shared file")
    return StoredFile(relative, display.ifBlank { safe }, type)
}

fun deleteStored(context: Context, relativePath: String) {
    if (relativePath.isBlank() || relativePath.contains("..")) return
    File(context.filesDir, relativePath).delete()
}

fun displayName(context: Context, uri: Uri): String {
    if (uri.scheme == "content") {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) {
                            val name = cursor.getString(index)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast('\\') ?: "file"
}

fun sanitizeFileName(name: String): String {
    val cleaned = name.substringAfterLast('/').substringAfterLast('\\').trim()
    val safe = cleaned.map { ch ->
        if (ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_') ch else '_'
    }.joinToString("").trim('_', '.')
    return safe.ifBlank { "file" }.take(80)
}

fun classify(context: Context, uri: Uri, name: String): String {
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") || ext in imageExtensions -> "Image"
        mime == "application/pdf" || ext == "pdf" -> "PDF"
        else -> "Document"
    }
}

fun mimeOf(attachment: Attachment): String {
    if (attachment.fileType == "Image") return "image/*"
    if (attachment.fileType == "PDF") return "application/pdf"
    val ext = attachment.displayName.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
}

fun openDocument(context: Context, attachment: Attachment) {
    val file = File(context.filesDir, attachment.filePath)
    if (!file.exists()) {
        Toast.makeText(context, "File missing", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeOf(attachment))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}

fun sharePlainText(context: Context, text: String) {
    val dir = File(context.cacheDir, "tempFiles").apply { mkdirs() }
    val file = File(dir, "TooDoo.txt")
    file.writeText(text)
    shareFile(context, file, "text/plain")
}

fun shareNoteArchive(context: Context, text: String, files: List<Pair<String, File>>) {
    val dir = File(context.cacheDir, "tempFiles").apply { mkdirs() }
    val zipFile = File(dir, "TooDoo.zip")
    val used = HashSet<String>()
    ZipOutputStream(zipFile.outputStream()).use { zip ->
        if (text.isNotEmpty()) {
            zip.putNextEntry(ZipEntry(uniqueEntry("TooDoo.txt", used)))
            zip.write(text.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        files.forEach { (display, file) ->
            if (!file.isFile) return@forEach
            zip.putNextEntry(ZipEntry(uniqueEntry(sanitizeFileName(display), used)))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    shareFile(context, zipFile, "application/zip")
}

private fun uniqueEntry(name: String, used: MutableSet<String>): String {
    if (used.add(name)) return name
    val stem = name.substringBeforeLast('.', name)
    val ext = if (name.contains('.')) ".${name.substringAfterLast('.')}" else ""
    var index = 2
    while (true) {
        val candidate = "$stem ($index)$ext"
        if (used.add(candidate)) return candidate
        index++
    }
}

fun shareFile(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, null).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

private val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "bmp")
