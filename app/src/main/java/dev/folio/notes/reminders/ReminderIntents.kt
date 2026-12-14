package dev.folio.notes.reminders

import java.nio.ByteBuffer
import java.security.MessageDigest

object ReminderIntents {
    const val ACTION_FIRE_REMINDER: String = "dev.folio.notes.action.FIRE_REMINDER"
    const val EXTRA_EARLY = "dev.folio.notes.EXTRA_EARLY"
    const val EXTRA_NOTE_ID: String = "dev.folio.notes.EXTRA_NOTE_ID"
    const val EXTRA_SCHEDULE_VERSION: String = "dev.folio.notes.EXTRA_SCHEDULE_VERSION"
    const val EXTRA_OPEN_NOTE_ID: String = "dev.folio.notes.EXTRA_OPEN_NOTE_ID"
    const val MAIN_ACTIVITY_CLASS_NAME: String = "dev.folio.notes.app.MainActivity"

    /**
     * Non-exported alias of MainActivity. Only Folio's own immutable notification PendingIntents
     * can start it, so it is the only component whose open-note request MainActivity honours.
     */
    const val OPEN_NOTE_ALIAS_CLASS_NAME: String = "dev.folio.notes.app.ReminderOpenNote"
    const val CHANNEL_ID: String = "folio_reminders"

    private const val NOTIFICATION_ID_OFFSET: Int = 1_000
    private const val NOTIFICATION_ID_MODULO: Int = Int.MAX_VALUE - NOTIFICATION_ID_OFFSET

    fun alarmDataUriString(noteId: String, scheduleVersion: Long): String =
        "folio://reminder/${encodePathSegment(noteId)}/$scheduleVersion"

    fun openNoteDataUriString(noteId: String): String =
        "folio://open_note/${encodePathSegment(noteId)}"

    /**
     * Returns the note a launch may open, or null. The exported launcher entry point ignores the
     * request; only the non-exported alias carries it, and a restored activity never reopens it.
     */
    fun trustedOpenNoteId(launchedComponentClassName: String?, noteId: String?, restoring: Boolean): String? =
        noteId?.takeIf {
            !restoring && launchedComponentClassName == OPEN_NOTE_ALIAS_CLASS_NAME && it.isNotBlank()
        }

    fun alarmRequestCode(noteId: String, scheduleVersion: Long): Int {
        val raw = stablePositiveInt("alarm:$noteId#$scheduleVersion")
        return if (raw == 0) 1 else raw
    }

    fun notificationIdForNote(noteId: String): Int {
        val raw = stablePositiveInt("notification:$noteId")
        return NOTIFICATION_ID_OFFSET + (raw % NOTIFICATION_ID_MODULO)
    }

    private fun stablePositiveInt(seed: String): Int {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
        return ByteBuffer.wrap(digest, 0, 4).int and 0x7FFF_FFFF
    }

    private fun encodePathSegment(segment: String): String {
        val bytes = segment.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size)
        for (byte in bytes) {
            val unsigned = byte.toInt() and 0xFF
            val ch = unsigned.toChar()
            val isUnreserved = (ch in 'a'..'z') ||
                (ch in 'A'..'Z') ||
                (ch in '0'..'9') ||
                ch == '-' || ch == '.' || ch == '_' || ch == '~'
            if (isUnreserved) {
                sb.append(ch)
            } else {
                sb.append('%')
                sb.append(HEX_DIGITS[unsigned ushr 4])
                sb.append(HEX_DIGITS[unsigned and 0x0F])
            }
        }
        return sb.toString()
    }

    private val HEX_DIGITS = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'B', 'C', 'D', 'E', 'F',
    )
}
