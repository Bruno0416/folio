package dev.folio.notes.reminders

import android.content.Context
import java.io.File
import java.security.SecureRandom

/**
 * Random secret that authenticates open-note requests from Folio's reminder notifications.
 *
 * It lives in no-backup storage, private to Folio, and is created once. A notification
 * PendingIntent carries it as an extra; other apps can neither read that intent nor the file, so
 * they cannot make MainActivity open a note. The token grants navigation only: private notes still
 * require Locked authentication.
 */
object OpenNoteToken {
    private const val FILE_NAME = "open_note_token"
    private const val TOKEN_BYTES = 32

    @Volatile
    private var cached: String? = null

    fun get(context: Context): String = cached ?: synchronized(this) {
        cached ?: load(context.applicationContext).also { cached = it }
    }

    private fun load(context: Context): String {
        val dir = context.noBackupFilesDir
        val file = File(dir, FILE_NAME)
        val existing = runCatching { file.readText().trim() }.getOrNull()
        if (existing != null && existing.length == TOKEN_BYTES * 2) return existing
        val bytes = ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) }
        val token = bytes.joinToString(separator = "") { "%02x".format(it) }
        val staging = File(dir, "$FILE_NAME.tmp")
        staging.writeText(token)
        if (!staging.renameTo(file)) {
            file.writeText(token)
            staging.delete()
        }
        return token
    }
}
