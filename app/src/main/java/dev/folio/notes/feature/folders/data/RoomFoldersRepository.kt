package dev.folio.notes.feature.folders.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import dev.folio.notes.core.contracts.FolderActionResult
import dev.folio.notes.core.contracts.FoldersRepository
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.Folder
import dev.folio.notes.core.model.FolderWithCount
import dev.folio.notes.core.model.TextNormalizer
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.FolderEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomFoldersRepository(
    private val database: FolioDatabase,
    private val clock: FolioClock,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : FoldersRepository {

    private val folderDao = database.folderDao()
    private val noteDao = database.noteDao()

    override fun observeFoldersWithCounts(): Flow<List<FolderWithCount>> =
        folderDao.observeFoldersWithCounts().map { rows ->
            rows.map { it.toFolderWithCount() }
        }

    override suspend fun getFolder(folderId: String): Folder? =
        folderDao.getFolderById(folderId)?.toDomain()

    override suspend fun createFolder(rawName: String): FolderActionResult {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return FolderActionResult.EmptyName
        }
        val normalizedKey = TextNormalizer.normalizeFolderKey(trimmed)
        return try {
            database.withTransaction {
                if (folderDao.getFolderByNormalizedKey(normalizedKey) != null) {
                    return@withTransaction FolderActionResult.DuplicateName
                }
                val entity = FolderEntity(
                    id = idGenerator(),
                    name = trimmed,
                    normalizedKey = normalizedKey,
                    createdAtEpochMillis = clock.nowEpochMillis(),
                )
                folderDao.insertFolder(entity)
                FolderActionResult.Success(entity.toDomain())
            }
        } catch (_: SQLiteConstraintException) {
            FolderActionResult.DuplicateName
        }
    }

    override suspend fun renameFolder(folderId: String, rawName: String): FolderActionResult {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return FolderActionResult.EmptyName
        }
        val normalizedKey = TextNormalizer.normalizeFolderKey(trimmed)
        return try {
            database.withTransaction {
                val existing = folderDao.getFolderById(folderId)
                    ?: return@withTransaction FolderActionResult.NotFound
                val conflict = folderDao.getFolderByNormalizedKey(normalizedKey)
                if (conflict != null && conflict.id != folderId) {
                    return@withTransaction FolderActionResult.DuplicateName
                }
                folderDao.updateFolderName(folderId, trimmed, normalizedKey, TextNormalizer.normalizeForSearch(trimmed))
                FolderActionResult.Success(
                    existing.copy(
                        name = trimmed,
                        normalizedKey = normalizedKey,
                    ).toDomain(),
                )
            }
        } catch (_: SQLiteConstraintException) {
            FolderActionResult.DuplicateName
        }
    }

    override suspend fun deleteFolder(folderId: String) {
        database.withTransaction {
            noteDao.clearFolderFromAllNotes(folderId)
            folderDao.deleteFolderById(folderId)
        }
    }
}
