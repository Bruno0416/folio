package dev.folio.notes.data.db

import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.LibraryCounts
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

private const val NOTE_CONTENT_BY_ID = """
    SELECT id, title, bodyMarkdown, folderId, createdAtEpochMillis, contentUpdatedAtEpochMillis,
           isPinned, isFavorite, isArchived, isTrashed, trashedAtEpochMillis, wasArchivedBeforeTrash
    FROM notes WHERE id = :noteId
"""

private const val NOTE_SUMMARY_SELECT = """
    SELECT
        n.id AS id,
        n.title AS title,
        substr(ltrim(n.previewText, char(9) || char(10) || char(13) || ' '), 1, 1024) AS previewText,
        n.folderId AS folderId,
        f.name AS folderName,
        n.createdAtEpochMillis AS createdAtEpochMillis,
        n.contentUpdatedAtEpochMillis AS contentUpdatedAtEpochMillis,
        n.isPinned AS isPinned,
        n.isFavorite AS isFavorite,
        n.isArchived AS isArchived,
        n.isTrashed AS isTrashed,
        n.trashedAtEpochMillis AS trashedAtEpochMillis,
        n.wasArchivedBeforeTrash AS wasArchivedBeforeTrash,
        n.completedTasks AS completedTasks,
        n.totalTasks AS totalTasks,
        r.noteId AS reminderNoteId,
        r.triggerAtEpochMillis AS reminderTriggerAtEpochMillis,
        r.createdZoneId AS reminderCreatedZoneId,
        r.scheduleVersion AS reminderScheduleVersion,
        r.deliveryState AS reminderDeliveryState,
        r.scheduleState AS reminderScheduleState,
        r.earlyMinutes AS reminderEarlyMinutes,
        r.earlyDeliveryState AS reminderEarlyDeliveryState
    FROM notes n
    LEFT JOIN folders f ON n.folderId = f.id
    LEFT JOIN reminders r ON n.id = r.noteId
"""

private const val REMINDER_NOTE_SUMMARY_SELECT = """
    SELECT
        n.id AS id,
        n.title AS title,
        substr(ltrim(n.previewText, char(9) || char(10) || char(13) || ' '), 1, 1024) AS previewText,
        n.folderId AS folderId,
        f.name AS folderName,
        n.createdAtEpochMillis AS createdAtEpochMillis,
        n.contentUpdatedAtEpochMillis AS contentUpdatedAtEpochMillis,
        n.isPinned AS isPinned,
        n.isFavorite AS isFavorite,
        n.isArchived AS isArchived,
        n.isTrashed AS isTrashed,
        n.trashedAtEpochMillis AS trashedAtEpochMillis,
        n.wasArchivedBeforeTrash AS wasArchivedBeforeTrash,
        n.completedTasks AS completedTasks,
        n.totalTasks AS totalTasks,
        r.noteId AS reminderNoteId,
        r.triggerAtEpochMillis AS reminderTriggerAtEpochMillis,
        r.createdZoneId AS reminderCreatedZoneId,
        r.scheduleVersion AS reminderScheduleVersion,
        r.deliveryState AS reminderDeliveryState,
        r.scheduleState AS reminderScheduleState,
        r.earlyMinutes AS reminderEarlyMinutes,
        r.earlyDeliveryState AS reminderEarlyDeliveryState
    FROM notes n
    INNER JOIN reminders r ON n.id = r.noteId
    LEFT JOIN folders f ON n.folderId = f.id
"""

@Dao
interface NoteDao {
    @Query(
        """
        SELECT COUNT(CASE WHEN NOT isTrashed AND NOT isArchived THEN 1 END) AS active,
               COUNT(CASE WHEN NOT isTrashed AND NOT isArchived AND isFavorite THEN 1 END) AS favorites,
               COUNT(CASE WHEN NOT isTrashed AND NOT isArchived AND r.noteId IS NOT NULL THEN 1 END) AS reminders,
               COUNT(CASE WHEN NOT isTrashed AND isArchived THEN 1 END) AS archived,
               COUNT(CASE WHEN isTrashed THEN 1 END) AS trashed,
               COUNT(CASE WHEN NOT isTrashed AND NOT isArchived AND folderId IS NULL THEN 1 END) AS unfiled
        FROM notes n LEFT JOIN reminders r ON n.id = r.noteId
        """,
    )
    fun observeLibraryCounts(): Flow<LibraryCounts>

    @Query(NOTE_CONTENT_BY_ID)
    fun observeNote(noteId: String): Flow<Note?>

    @Query(NOTE_CONTENT_BY_ID)
    suspend fun getNoteContent(noteId: String): Note?

    @Query("SELECT * FROM notes WHERE id = :noteId")
    suspend fun getNoteById(noteId: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertNote(note: NoteEntity)

    @Query(
        """
        UPDATE notes
        SET title = :title,
            bodyMarkdown = :bodyMarkdown,
            previewText = :previewText,
            searchKey = :searchKey,
            completedTasks = :completedTasks,
            totalTasks = :totalTasks,
            contentUpdatedAtEpochMillis = :contentUpdatedAtEpochMillis
        WHERE id = :noteId
        """,
    )
    suspend fun updateNoteContent(
        noteId: String,
        title: String,
        bodyMarkdown: String,
        previewText: String,
        searchKey: String,
        completedTasks: Int,
        totalTasks: Int,
        contentUpdatedAtEpochMillis: Long,
    ): Int

    @Query("UPDATE notes SET isPinned = :pinned WHERE id = :noteId")
    suspend fun setPinned(noteId: String, pinned: Boolean): Int

    @Query("UPDATE notes SET isFavorite = :favorite WHERE id = :noteId")
    suspend fun setFavorite(noteId: String, favorite: Boolean): Int

    @Query("UPDATE notes SET folderId = :folderId WHERE id = :noteId")
    suspend fun moveToFolder(noteId: String, folderId: String?): Int

    @Query("UPDATE notes SET isArchived = :archived WHERE id = :noteId")
    suspend fun setArchived(noteId: String, archived: Boolean): Int

    @Query(
        """
        UPDATE notes
        SET isTrashed = 1,
            isArchived = 0,
            trashedAtEpochMillis = :trashedAtEpochMillis,
            wasArchivedBeforeTrash = :wasArchivedBeforeTrash
        WHERE id = :noteId
        """,
    )
    suspend fun moveToTrash(
        noteId: String,
        trashedAtEpochMillis: Long,
        wasArchivedBeforeTrash: Boolean,
    ): Int

    @Query(
        """
        UPDATE notes
        SET isTrashed = 0,
            isArchived = wasArchivedBeforeTrash,
            trashedAtEpochMillis = NULL,
            wasArchivedBeforeTrash = 0
        WHERE id = :noteId
        """,
    )
    suspend fun restoreFromTrash(noteId: String): Int

    @Query("UPDATE notes SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolderFromAllNotes(folderId: String): Int

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: String): Int

    @Query(
        NOTE_SUMMARY_SELECT + """
        WHERE n.isArchived = 0
          AND n.isTrashed = 0
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY n.isPinned DESC, n.contentUpdatedAtEpochMillis DESC, n.id ASC
        """,
    )
    fun observeAllActiveNotes(hasQuery: Int, escapedQuery: String): Flow<List<NoteSummaryRow>>

    @Query(
        NOTE_SUMMARY_SELECT + """
        WHERE n.isArchived = 0
          AND n.isTrashed = 0
          AND n.folderId = :folderId
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY n.isPinned DESC, n.contentUpdatedAtEpochMillis DESC, n.id ASC
        """,
    )
    fun observeFolderNotes(
        folderId: String,
        hasQuery: Int,
        escapedQuery: String,
    ): Flow<List<NoteSummaryRow>>

    @Query(
        NOTE_SUMMARY_SELECT + """
        WHERE n.isArchived = 0
          AND n.isTrashed = 0
          AND n.folderId IS NULL
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY n.isPinned DESC, n.contentUpdatedAtEpochMillis DESC, n.id ASC
        """,
    )
    fun observeUnfiledNotes(hasQuery: Int, escapedQuery: String): Flow<List<NoteSummaryRow>>

    @Query(
        NOTE_SUMMARY_SELECT + """
        WHERE n.isArchived = 0
          AND n.isTrashed = 0
          AND n.isFavorite = 1
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY n.isPinned DESC, n.contentUpdatedAtEpochMillis DESC, n.id ASC
        """,
    )
    fun observeFavoriteNotes(hasQuery: Int, escapedQuery: String): Flow<List<NoteSummaryRow>>

    @Query(
        NOTE_SUMMARY_SELECT + """
        WHERE n.isArchived = 1
          AND n.isTrashed = 0
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY n.isPinned DESC, n.contentUpdatedAtEpochMillis DESC, n.id ASC
        """,
    )
    fun observeArchivedNotes(hasQuery: Int, escapedQuery: String): Flow<List<NoteSummaryRow>>

    @Query(
        NOTE_SUMMARY_SELECT + """
        WHERE n.isTrashed = 1
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY n.trashedAtEpochMillis DESC, n.id ASC
        """,
    )
    fun observeTrashedNotes(hasQuery: Int, escapedQuery: String): Flow<List<NoteSummaryRow>>

    @Query(
        REMINDER_NOTE_SUMMARY_SELECT + """
        WHERE n.isArchived = 0
          AND n.isTrashed = 0
          AND (:hasQuery = 0 OR n.searchKey LIKE '%' || :escapedQuery || '%' ESCAPE '\'
               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\')
        ORDER BY r.triggerAtEpochMillis ASC, n.id ASC
        """,
    )
    fun observeReminderNotes(hasQuery: Int, escapedQuery: String): Flow<List<NoteSummaryRow>>
}

@Dao
interface FolderDao {
    @Query(
        """
        SELECT f.*, COUNT(n.id) AS activeNoteCount
        FROM folders f
        LEFT JOIN notes n
            ON n.folderId = f.id
            AND n.isArchived = 0
            AND n.isTrashed = 0
        GROUP BY f.id
        ORDER BY f.normalizedKey ASC, f.id ASC
        """,
    )
    fun observeFoldersWithCounts(): Flow<List<FolderWithCountRow>>

    @Query("SELECT * FROM folders WHERE id = :folderId")
    suspend fun getFolderById(folderId: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE normalizedKey = :normalizedKey")
    suspend fun getFolderByNormalizedKey(normalizedKey: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFolder(folder: FolderEntity)

    @Query("UPDATE folders SET name = :name, normalizedKey = :normalizedKey, searchName = :searchName WHERE id = :folderId")
    suspend fun updateFolderName(folderId: String, name: String, normalizedKey: String, searchName: String): Int

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: String): Int
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE noteId = :noteId")
    fun observeReminder(noteId: String): Flow<ReminderEntity?>

    @Query("SELECT * FROM reminders ORDER BY triggerAtEpochMillis ASC, noteId ASC")
    fun observeAllReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE noteId = :noteId")
    suspend fun getReminderByNoteId(noteId: String): ReminderEntity?

    @Query(
        """
        SELECT r.*, CASE WHEN n.isTrashed = 0 OR EXISTS(SELECT 1 FROM vault_notes v WHERE v.id=r.noteId) THEN 1 ELSE 0 END AS hasLiveNote
        FROM reminders r LEFT JOIN notes n ON n.id = r.noteId
        ORDER BY r.triggerAtEpochMillis, r.noteId
        """,
    )
    suspend fun getReconciliationRows(): List<ReminderReconciliationRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE noteId = :noteId")
    suspend fun deleteReminderByNoteId(noteId: String): Int
}
