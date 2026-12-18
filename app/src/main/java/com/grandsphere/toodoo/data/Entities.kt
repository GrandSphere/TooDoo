package com.grandsphere.toodoo.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val bgColor: Int = DEFAULT_BG,
    val appFontColor: Int = DEFAULT_FONT,
    val actionColor: Int = DEFAULT_ACTION,
    val fontScale: Float = 1f,
    val swipeComplete: Boolean = true,
    val compactMode: Boolean = false,
    val additionalTag: Boolean = true,
    val priorityHighlight: Boolean = false,
) {
    companion object {
        val DEFAULT_BG: Int = 0xFF000000.toInt()
        val DEFAULT_FONT: Int = 0xFFE8EAED.toInt()
        val DEFAULT_ACTION: Int = 0xFFE6D6F5.toInt()
    }
}

@Entity(tableName = "todos")
data class Todo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dueAt: Long? = null,
    val completed: Boolean = false,
    val highPriority: Boolean = false,
    val sourcePackage: String = "",
    val sourceLabel: String = "",
    val receivedAt: Long = 0,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = Todo::class,
            parentColumns = ["id"],
            childColumns = ["todoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("todoId")],
)
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val todoId: Long,
    val content: String,
    val createdAt: Long,
    val editedAt: Long,
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = Note::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("noteId")],
)
data class Attachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val fileType: String,
    val displayName: String,
    val filePath: String,
    val createdAt: Long,
)

data class NoteWithAttachments(
    @Embedded val note: Note,
    @Relation(parentColumn = "id", entityColumn = "noteId")
    val attachments: List<Attachment>,
)
