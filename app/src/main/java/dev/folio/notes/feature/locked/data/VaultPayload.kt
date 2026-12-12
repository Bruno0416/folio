package dev.folio.notes.feature.locked.data

import dev.folio.notes.core.model.Note
import java.nio.ByteBuffer

/** Length-prefixed UTF-16 preserves every source offset, including isolated code units. */
internal object VaultPayload {
    private fun fieldSize(value: String?) = 4 + 2 * (value?.length ?: 0)
    private fun ByteBuffer.putField(value: String?) {
        putInt(value?.length ?: -1)
        value?.forEach { putChar(it) }
    }

    private fun ByteBuffer.field(): String? {
        val count = int
        if (count == -1) return null
        require(count in 0..remaining() / 2)
        return buildString(count) { repeat(count) { append(this@field.char) } }
    }

    fun content(title: String, body: String, updatedAt: Long): ByteArray =
        ByteBuffer.allocate(8 + fieldSize(title) + fieldSize(body)).apply {
            putLong(updatedAt)
            putField(title)
            putField(body)
        }.array()

    fun organization(note: Note): ByteArray = ByteBuffer.allocate(22 + fieldSize(note.folderId)).apply {
        putLong(note.createdAtEpochMillis)
        putField(note.folderId)
        for (flag in listOf(note.isFavorite, note.isPinned, note.isArchived, note.isTrashed, note.wasArchivedBeforeTrash)) {
            put(if (flag) 1.toByte() else 0.toByte())
        }
        put(if (note.trashedAtEpochMillis != null) 1.toByte() else 0.toByte())
        putLong(note.trashedAtEpochMillis ?: 0)
    }.array()

    fun decode(id: String, content: ByteArray, organization: ByteArray): Note {
        val c = ByteBuffer.wrap(content)
        val updated = c.long
        val title = checkNotNull(c.field())
        val body = checkNotNull(c.field())
        require(!c.hasRemaining())
        val o = ByteBuffer.wrap(organization)
        val created = o.long
        val folder = o.field()
        fun flag() = when (val value = o.get().toInt()) {
            0 -> false
            1 -> true
            else -> error("Invalid organization flag $value")
        }
        val favorite = flag()
        val pinned = flag()
        val archived = flag()
        val trashed = flag()
        val previousArchive = flag()
        val hasTrashDate = flag()
        val trashDate = o.long.takeIf { hasTrashDate }
        require(!o.hasRemaining())
        return Note(id, title, body, folder, created, updated, pinned, favorite, archived, trashed, trashDate, previousArchive)
    }
}
