package com.grandsphere.toodoo.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<AppSettings?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): AppSettings?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettings)
}

@Dao
interface TodoDao {
    @Query("SELECT * FROM todos")
    fun observeAll(): Flow<List<Todo>>

    @Query("SELECT * FROM todos ORDER BY sortOrder ASC, id ASC")
    suspend fun all(): List<Todo>

    @Query("SELECT MIN(sortOrder) FROM todos")
    suspend fun minSort(): Int?

    @Query("SELECT * FROM todos WHERE id = :id")
    fun observe(id: Long): Flow<Todo?>

    @Query("SELECT * FROM todos WHERE id = :id")
    suspend fun get(id: Long): Todo?

    @Insert
    suspend fun insert(todo: Todo): Long

    @Update
    suspend fun update(todo: Todo)

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE todos SET title = :title WHERE id = :id")
    suspend fun setTitle(id: Long, title: String)

    @Query("UPDATE todos SET completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Query("UPDATE todos SET highPriority = :high WHERE id = :id")
    suspend fun setHighPriority(id: Long, high: Boolean)

    @Query("UPDATE todos SET sourceLabel = :label WHERE id = :id")
    suspend fun setSourceLabel(id: Long, label: String)

    @Query("UPDATE todos SET receivedAt = :at WHERE id = :id")
    suspend fun setReceivedAt(id: Long, at: Long)

    @Query("UPDATE todos SET dueAt = :due WHERE id = :id")
    suspend fun setDueAt(id: Long, due: Long?)

    @Query("UPDATE todos SET sortOrder = :order WHERE id = :id")
    suspend fun setSort(id: Long, order: Int)

    @Query("UPDATE todos SET completed = :completed WHERE id IN (:ids)")
    suspend fun setCompletedIds(ids: Collection<Long>, completed: Boolean)
}

data class NoteSnippet(
    val todoId: Long,
    val content: String,
)

@Dao
interface NoteDao {
    @Transaction
    @Query("SELECT * FROM notes WHERE todoId = :todoId ORDER BY createdAt ASC, id ASC")
    fun observeForTodo(todoId: Long): Flow<List<NoteWithAttachments>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: Long): Note?

    @Query("SELECT * FROM notes WHERE todoId = :todoId ORDER BY createdAt ASC, id ASC")
    suspend fun listForTodo(todoId: Long): List<Note>

    @Query("SELECT todoId, content FROM notes")
    fun observeSnippets(): Flow<List<NoteSnippet>>

    @Query("SELECT COUNT(*) FROM notes WHERE todoId = :todoId")
    suspend fun count(todoId: Long): Int

    @Insert
    suspend fun insert(note: Note): Long

    @Update
    suspend fun update(note: Note)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface AttachmentDao {
    @Insert
    suspend fun insert(attachment: Attachment): Long

    @Query("SELECT * FROM attachments WHERE id IN (:ids)")
    suspend fun getByIds(ids: Set<Long>): List<Attachment>

    @Query("DELETE FROM attachments WHERE id IN (:ids)")
    suspend fun deleteIds(ids: Set<Long>)

    @Query(
        "SELECT filePath FROM attachments WHERE noteId IN (SELECT id FROM notes WHERE todoId = :todoId)",
    )
    suspend fun pathsForTodo(todoId: Long): List<String>

    @Query("SELECT filePath FROM attachments WHERE noteId = :noteId")
    suspend fun pathsForNote(noteId: Long): List<String>

    @Query("SELECT * FROM attachments WHERE noteId = :noteId ORDER BY id ASC")
    suspend fun listForNote(noteId: Long): List<Attachment>
}
