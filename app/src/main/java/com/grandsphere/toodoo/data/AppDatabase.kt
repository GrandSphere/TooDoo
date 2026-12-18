package com.grandsphere.toodoo.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AppSettings::class, Todo::class, Note::class, Attachment::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun settingsDao(): SettingsDao
    abstract fun todoDao(): TodoDao
    abstract fun noteDao(): NoteDao
    abstract fun attachmentDao(): AttachmentDao

    companion object {
        private const val NAME = "TooDoo.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }
        }

        fun reset() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE todos ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE settings ADD COLUMN swipeComplete INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE settings ADD COLUMN compactMode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE settings ADD COLUMN additionalTag INTEGER NOT NULL DEFAULT 1")
                val cursor = db.query("SELECT id FROM todos ORDER BY receivedAt DESC, id DESC")
                var order = 0
                while (cursor.moveToNext()) {
                    db.execSQL("UPDATE todos SET sortOrder = ? WHERE id = ?", arrayOf(order, cursor.getLong(0)))
                    order++
                }
                cursor.close()
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE settings ADD COLUMN priorityHighlight INTEGER NOT NULL DEFAULT 0")
            }
        }

        private fun build(context: Context): AppDatabase {
            return Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        val bg = AppSettings.DEFAULT_BG
                        val font = AppSettings.DEFAULT_FONT
                        val action = AppSettings.DEFAULT_ACTION
                        db.execSQL(
                            "INSERT OR IGNORE INTO settings (id, bgColor, appFontColor, actionColor, fontScale, swipeComplete, compactMode, additionalTag, priorityHighlight) " +
                                "VALUES (1, $bg, $font, $action, 1.0, 1, 0, 1, 0)",
                        )
                    }
                })
                .build()
        }
    }
}
