package dev.folio.notes.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        NoteEntity::class,
        FolderEntity::class,
        ReminderEntity::class,
        VaultConfigEntity::class,
        VaultNoteEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(FolioTypeConverters::class)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        const val DATABASE_NAME: String = "folio_notes.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN earlyMinutes INTEGER")
                db.execSQL("ALTER TABLE reminders ADD COLUMN earlyDeliveryState TEXT")
                db.execSQL("ALTER TABLE folders ADD COLUMN searchName TEXT NOT NULL DEFAULT ''")
                db.query("SELECT id, name FROM folders").use { rows ->
                    val names = buildList {
                        while (rows.moveToNext()) add(rows.getString(0) to rows.getString(1))
                    }
                    for ((id, name) in names) {
                        val searchName = dev.folio.notes.core.model.TextNormalizer.normalizeForSearch(name)
                        db.execSQL("UPDATE folders SET searchName = ? WHERE id = ?", arrayOf(searchName, id))
                    }
                }
                db.execSQL("CREATE INDEX index_notes_active_order ON notes(isArchived, isTrashed, isPinned DESC, contentUpdatedAtEpochMillis DESC, id)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE vault_config (id INTEGER NOT NULL PRIMARY KEY, version INTEGER NOT NULL, iterations INTEGER NOT NULL, salt BLOB NOT NULL, wrapped BLOB NOT NULL, biometricEnvelope BLOB, failures INTEGER NOT NULL, retryAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE vault_notes (id TEXT NOT NULL PRIMARY KEY, incarnation TEXT NOT NULL, revision INTEGER NOT NULL, content BLOB NOT NULL, organization BLOB NOT NULL)")
            }
        }

        fun create(
            context: Context,
            databaseName: String = DATABASE_NAME,
        ): FolioDatabase = Room.databaseBuilder(
            context.applicationContext,
            FolioDatabase::class.java,
            databaseName,
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
