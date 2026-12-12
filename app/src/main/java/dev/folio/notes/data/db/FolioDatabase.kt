package dev.folio.notes.data.db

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
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(FolioTypeConverters::class)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        const val DATABASE_NAME: String = "folio_notes.db"

        fun create(
            context: Context,
            databaseName: String = DATABASE_NAME,
        ): FolioDatabase = Room.databaseBuilder(
            context.applicationContext,
            FolioDatabase::class.java,
            databaseName,
        ).build()
    }
}
