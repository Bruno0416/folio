package dev.folio.notes.feature.locked.data

import androidx.room.withTransaction
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.FolioClock
import dev.folio.notes.core.model.Note
import dev.folio.notes.core.model.TextNormalizer
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.NoteEntity
import dev.folio.notes.data.db.VaultConfigEntity
import dev.folio.notes.data.db.VaultNoteEntity
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class VaultAuthException : Exception()
class VaultRetryException(val retryAtMillis: Long) : Exception()

internal enum class VaultAction { MOVE_IN, ENABLE_BIOMETRIC, DISABLE_BIOMETRIC }
class VaultActionTicket internal constructor(
    internal val action: VaultAction,
    internal val noteId: String? = null,
    internal val fromSetup: Boolean = false,
)

class StagedVaultContent internal constructor(
    internal val id: String,
    internal val incarnation: String,
    internal val revision: Long,
    internal val ciphertext: ByteArray,
)

class VaultRepository(
    private val db: FolioDatabase,
    private val markdownEngine: MarkdownEngine,
    private val clock: FolioClock,
    private val onHideNotification: (String) -> Unit = {},
) {
    private val dao = db.vaultDao()
    private val auth = Mutex()
    private val monitor = Any()
    private var generation = 0L
    private var lastStagedRevision = 0L
    private var master: ByteArray? = null
    private var pendingTicket: VaultActionTicket? = null
    private var primaryAuthenticated = false
    private var enrollmentAfterSetup = false
    private data class Cursor(val incarnation: String, var revision: Long)
    private val cursors = mutableMapOf<String, Cursor>()
    private val open = MutableStateFlow(false)
    val unlocked = open.asStateFlow()
    val credential = dao.observeConfig().map(VaultPinEnvelope::credential).distinctUntilChanged()
    val retryAt = dao.observeConfig().map { it?.retryAt ?: 0L }.distinctUntilChanged()
    val configured = dao.observeConfigured()
    val biometricEnabled = dao.observeBiometric()

    private fun epoch() = synchronized(monitor) { generation }

    fun lock() = synchronized(monitor) {
        generation++
        pendingTicket = null
        primaryAuthenticated = false
        enrollmentAfterSetup = false
        master?.fill(0)
        master = null
        cursors.clear()
        open.value = false
    }

    private fun activate(key: ByteArray, expected: Long, primary: Boolean = true, newSetup: Boolean = false) = synchronized(monitor) {
        check(key.size == 32 && generation == expected)
        master?.fill(0)
        master = key.copyOf()
        primaryAuthenticated = primary
        enrollmentAfterSetup = newSetup
        cursors.clear()
        open.value = true
    }

    fun beginMoveIn(noteId: String): VaultActionTicket = beginAction(VaultActionTicket(VaultAction.MOVE_IN, noteId))

    fun beginBiometricChange(enable: Boolean): VaultActionTicket = beginAction(
        VaultActionTicket(if (enable) VaultAction.ENABLE_BIOMETRIC else VaultAction.DISABLE_BIOMETRIC),
    )

    private fun beginAction(ticket: VaultActionTicket) = synchronized(monitor) {
        lock()
        pendingTicket = ticket
        ticket
    }

    fun beginEnrollmentAfterSetup(): VaultActionTicket = synchronized(monitor) {
        check(enrollmentAfterSetup && primaryAuthenticated && master != null && pendingTicket == null)
        enrollmentAfterSetup = false
        VaultActionTicket(VaultAction.ENABLE_BIOMETRIC, fromSetup = true).also { pendingTicket = it }
    }

    fun finishSetupEnrollment() = synchronized(monitor) {
        enrollmentAfterSetup = false
        if (pendingTicket?.fromSetup == true) pendingTicket = null
    }

    private fun consume(ticket: VaultActionTicket, action: VaultAction, expected: Long) = synchronized(monitor) {
        requireFresh(expected)
        check(ticket === pendingTicket && ticket.action == action)
        check(action == VaultAction.MOVE_IN || primaryAuthenticated)
        pendingTicket = null
    }

    private fun requireFresh(expected: Long) = synchronized(monitor) {
        check(generation == expected && master != null)
    }

    private suspend fun <T> withKey(action: suspend (ByteArray, Long) -> T): T {
        val (key, expected) = synchronized(monitor) { checkNotNull(master).copyOf() to generation }
        return try {
            withContext(Dispatchers.IO) {
                requireFresh(expected)
                action(key, expected).also { requireFresh(expected) }
            }
        } finally {
            key.fill(0)
        }
    }

    private fun wrap(password: CharArray, key: ByteArray): VaultConfigEntity {
        require(Character.codePointCount(password, 0, password.size) >= 12)
        val salt = VaultCipher.bytes(16)
        val derived = VaultCipher.derive(password, salt, VaultCipher.ITERATIONS)
        return try {
            VaultConfigEntity(
                version = VaultCipher.VERSION, iterations = VaultCipher.ITERATIONS, salt = salt,
                wrapped = VaultCipher.seal(derived, key, VaultCipher.passwordContext),
            )
        } finally {
            derived.fill(0)
        }
    }

    internal suspend fun setup(password: CharArray) {
        val expected = epoch()
        withContext(Dispatchers.IO) {
            auth.withLock {
                check(dao.config() == null)
                val key = VaultCipher.bytes(32)
                try {
                    dao.configure(wrap(password, key))
                    activate(key, expected)
                } finally {
                    key.fill(0)
                }
            }
        }
    }

    suspend fun setupPin(pin: CharArray) {
        val expected = epoch()
        withContext(Dispatchers.IO) {
            auth.withLock {
                check(dao.config() == null)
                val key = VaultCipher.bytes(32)
                try {
                    val wrapped = verifiedPinEnvelope(pin, key, true)
                    db.withTransaction {
                        check(epoch() == expected)
                        dao.configure(wrapped)
                    }
                    activate(key, expected, newSetup = true)
                } finally { key.fill(0) }
            }
        }
    }

    private fun verifiedPinEnvelope(pin: CharArray, key: ByteArray, allowCreateKey: Boolean): VaultConfigEntity {
        val replacement = VaultPinEnvelope.wrap(pin, key, allowCreateKey)
        val recovered = VaultPinEnvelope.unwrap(pin, replacement)
        try { check(MessageDigest.isEqual(key, recovered)) } finally { recovered.fill(0) }
        return replacement
    }

    private fun openLegacy(password: CharArray, config: VaultConfigEntity): ByteArray {
        if (config.iterations != VaultCipher.ITERATIONS || config.salt.size != 16 ||
            config.wrapped.size != VaultCipher.IV_SIZE + 32 + 16) throw VaultCorruptException()
        val derived = VaultCipher.derive(password, config.salt, config.iterations)
        return try {
            VaultCipher.open(derived, config.wrapped, VaultCipher.passwordContext)
        } catch (_: AEADBadTagException) {
            throw VaultAuthException()
        } finally { derived.fill(0) }
    }

    private suspend fun authenticate(secret: CharArray, pin: Boolean = false): Pair<VaultConfigEntity, ByteArray> {
        val config = checkNotNull(dao.config())
        if (config.version != (if (pin) VaultPinEnvelope.VERSION else VaultCipher.VERSION)) throw VaultCorruptException()
        val now = clock.nowEpochMillis()
        if (config.retryAt > now) throw VaultRetryException(config.retryAt)
        val key = try {
            if (pin) VaultPinEnvelope.unwrap(secret, config) else openLegacy(secret, config)
        } catch (rejected: VaultAuthException) {
            val failures = (config.failures + 1).coerceIn(1, 20)
            val delay = if (failures < 5) 0L else (1_000L shl (failures - 5).coerceAtMost(10)).coerceAtMost(900_000L)
            val retryAt = if (delay > 0) clock.nowEpochMillis() + delay else 0L
            dao.updateConfig(config.copy(failures = failures, retryAt = retryAt))
            if (delay > 0) throw VaultRetryException(retryAt)
            throw rejected
        }
        val reset = config.copy(failures = 0, retryAt = 0)
        try {
            if (config.failures != 0 || config.retryAt != 0L) dao.updateConfig(reset)
            return reset to key
        } catch (failure: Throwable) {
            key.fill(0)
            throw failure
        }
    }

    suspend fun unlock(password: CharArray) = unlockCredential(password, false)

    suspend fun unlockPin(pin: CharArray) = unlockCredential(pin, true)

    private suspend fun unlockCredential(secret: CharArray, pin: Boolean) {
        val expected = epoch()
        withContext(Dispatchers.IO) {
            auth.withLock {
                val (_, key) = authenticate(secret, pin)
                try { activate(key, expected) } finally { key.fill(0) }
            }
        }
    }

    suspend fun migrateToPin(password: CharArray, pin: CharArray) = replaceCredential(password, pin, legacy = true)

    suspend fun changePin(current: CharArray, next: CharArray) = replaceCredential(current, next, legacy = false)

    private suspend fun replaceCredential(current: CharArray, next: CharArray, legacy: Boolean) {
        val expected = epoch()
        withContext(Dispatchers.IO) {
            auth.withLock {
                val (old, masterKey) = authenticate(current, pin = !legacy)
                try {
                    val replacement = verifiedPinEnvelope(next, masterKey, allowCreateKey = legacy)
                    db.withTransaction {
                        enableSecureDelete()
                        dao.firstNote()?.let { read(masterKey, it) }
                        check(epoch() == expected)
                        dao.updateConfig(replacement.copy(biometricEnvelope = old.biometricEnvelope))
                    }
                    truncateHistory()
                } finally { masterKey.fill(0) }
            }
        }
    }

    internal suspend fun changePassword(current: CharArray, next: CharArray) = withKey { sessionKey, expected ->
        auth.withLock {
            val (config, checked) = authenticate(current)
            try {
                check(MessageDigest.isEqual(checked, sessionKey))
                val replacement = wrap(next, checked).copy(biometricEnvelope = config.biometricEnvelope)
                requireFresh(expected)
                dao.updateConfig(replacement)
            } finally {
                checked.fill(0)
            }
        }
    }

    suspend fun enableBiometric(cipher: Cipher, ticket: VaultActionTicket) = withKey { key, expected ->
        auth.withLock {
            val config = checkNotNull(dao.config())
            require(cipher.iv.size == VaultCipher.IV_SIZE)
            consume(ticket, VaultAction.ENABLE_BIOMETRIC, expected)
            cipher.updateAAD(VaultCipher.biometricContext)
            val wrapped = cipher.iv + cipher.doFinal(key)
            requireFresh(expected)
            dao.updateConfig(config.copy(biometricEnvelope = wrapped))
        }
    }

    suspend fun disableBiometric(ticket: VaultActionTicket) = withKey { _, expected ->
        auth.withLock {
            val config = checkNotNull(dao.config())
            requireFresh(expected)
            consume(ticket, VaultAction.DISABLE_BIOMETRIC, expected)
            dao.updateConfig(config.copy(biometricEnvelope = null))
        }
    }

    suspend fun biometricIv(): ByteArray? = dao.config()?.biometricEnvelope?.copyOfRange(0, VaultCipher.IV_SIZE)

    suspend fun unlockBiometric(cipher: Cipher) {
        val expected = epoch()
        withContext(Dispatchers.IO) {
            auth.withLock {
                val config = checkNotNull(dao.config())
                val envelope = checkNotNull(config.biometricEnvelope)
                val offset = VaultCipher.IV_SIZE
                check(envelope.size == offset + 32 + 16 && cipher.iv.contentEquals(envelope.copyOfRange(0, offset)))
                cipher.updateAAD(VaultCipher.biometricContext)
                val key = cipher.doFinal(envelope, offset, envelope.size - offset)
                try {
                    if (config.failures != 0) dao.updateConfig(config.copy(failures = 0, retryAt = 0))
                    activate(key, expected, primary = false)
                } finally {
                    key.fill(0)
                }
            }
        }
    }

    suspend fun isPrivate(id: String) = dao.contains(id)

    private fun observeCursor(row: VaultNoteEntity, expected: Long) = synchronized(monitor) {
        requireFresh(expected)
        val current = cursors[row.id]
        if (current == null || current.incarnation != row.incarnation || current.revision < row.revision) {
            cursors[row.id] = Cursor(row.incarnation, row.revision)
        }
    }

    private fun contentAad(id: String, incarnation: String, revision: Long) =
        VaultCipher.context("content", id, incarnation, revision.toString())

    private fun organizationAad(id: String, incarnation: String) =
        VaultCipher.context("organization", id, incarnation)

    private fun sealed(key: ByteArray, payload: ByteArray, aad: ByteArray): ByteArray =
        try { VaultCipher.seal(key, payload, aad) } finally { payload.fill(0) }

    private fun seal(key: ByteArray, note: Note): VaultNoteEntity {
        val incarnation = UUID.randomUUID().toString()
        return VaultNoteEntity(
            note.id, incarnation, 0,
            sealed(key, VaultPayload.content(note.title, note.bodyMarkdown, note.contentUpdatedAtEpochMillis), contentAad(note.id, incarnation, 0)),
            sealed(key, VaultPayload.organization(note), organizationAad(note.id, incarnation)),
        )
    }

    private fun read(key: ByteArray, row: VaultNoteEntity): Note {
        val content = VaultCipher.open(key, row.content, contentAad(row.id, row.incarnation, row.revision))
        try {
            val org = VaultCipher.open(key, row.organization, organizationAad(row.id, row.incarnation))
            return try { VaultPayload.decode(row.id, content, org) } finally { org.fill(0) }
        } finally {
            content.fill(0)
        }
    }

    suspend fun listNotes(): List<Note> = withKey { key, expected ->
        dao.notes().map { row -> read(key, row).also { observeCursor(row, expected) } }
            .sortedByDescending { it.contentUpdatedAtEpochMillis }
    }

    suspend fun getNote(id: String): Note? = withKey { key, expected ->
        dao.note(id)?.let { row -> read(key, row).also { observeCursor(row, expected) } }
    }

    suspend fun createNote(): Note = withKey { key, expected ->
        val now = clock.nowEpochMillis()
        val note = Note(UUID.randomUUID().toString(), "", "", null, now, now)
        val row = seal(key, note)
        requireFresh(expected)
        dao.insert(row)
        observeCursor(row, expected)
        note
    }

    fun stageContent(id: String, title: String, body: String): StagedVaultContent = synchronized(monitor) {
        val key = checkNotNull(master)
        val cursor = checkNotNull(cursors[id])
        val revision = Math.addExact(maxOf(cursor.revision, lastStagedRevision), 1L)
        val ciphertext = sealed(
            key, VaultPayload.content(title, body, clock.nowEpochMillis()),
            contentAad(id, cursor.incarnation, revision),
        )
        lastStagedRevision = revision
        cursor.revision = revision
        StagedVaultContent(id, cursor.incarnation, revision, ciphertext)
    }

    suspend fun saveContent(id: String, title: String, body: String) {
        withContext(Dispatchers.IO) { persistStaged(stageContent(id, title, body)) }
    }

    suspend fun persistStaged(edit: StagedVaultContent) = db.withTransaction {
        val affected = dao.writeContent(edit.id, edit.incarnation, edit.revision, edit.ciphertext)
        if (affected == 0) {
            val row = checkNotNull(dao.note(edit.id))
            check(row.incarnation == edit.incarnation && row.revision >= edit.revision)
            if (row.revision == edit.revision) check(row.content.contentEquals(edit.ciphertext))
        }
    }

    suspend fun setTrashed(id: String, trashed: Boolean) = withKey { key, expected ->
        db.withTransaction {
            val row = checkNotNull(dao.note(id))
            val previous = read(key, row)
            val note = previous.copy(isTrashed = trashed, trashedAtEpochMillis = if (trashed) clock.nowEpochMillis() else null)
            val org = sealed(key, VaultPayload.organization(note), organizationAad(id, row.incarnation))
            requireFresh(expected)
            check(dao.writeOrganization(id, row.incarnation, org) == 1)
            if (trashed) db.reminderDao().deleteReminderByNoteId(id)
        }
        if (trashed) onHideNotification(id)
    }

    suspend fun moveIn(ticket: VaultActionTicket) = withKey { key, expected ->
        consume(ticket, VaultAction.MOVE_IN, expected)
        val id = checkNotNull(ticket.noteId)
        db.withTransaction {
            val note = checkNotNull(db.noteDao().getNoteById(id)).toDomain()
            val protected = seal(key, note)
            check(read(key, protected) == note)
            requireFresh(expected)
            dao.insert(protected)
            enableSecureDelete()
            check(db.noteDao().deleteNoteById(id) == 1)
            // Do not commit the privacy transition while an old public notification is posted.
            onHideNotification(id)
            requireFresh(expected)
        }
        truncateHistory()
        Unit
    }

    private fun enableSecureDelete() {
        db.openHelper.writableDatabase.query("PRAGMA secure_delete=ON").use { check(it.moveToFirst() && it.getInt(0) == 1) }
    }

    private fun truncateHistory() {
        // Readers can temporarily pin WAL frames. The committed move remains authoritative.
        try {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } catch (_: android.database.sqlite.SQLiteException) {
            // The transaction already committed. Reporting a failed credential change here
            // would incorrectly imply the old credential is still active.
        }
    }

    suspend fun moveOut(id: String) = withKey { key, expected ->
        db.withTransaction {
            val row = checkNotNull(dao.note(id))
            val note = read(key, row)
            val preview = markdownEngine.extractPreview(note.bodyMarkdown)
            val entity = NoteEntity(
                id, note.title, note.bodyMarkdown, preview.visibleText,
                TextNormalizer.normalizeForSearch(note.title + "\n" + preview.searchText),
                note.folderId?.takeIf { db.folderDao().getFolderById(it) != null },
                note.createdAtEpochMillis, note.contentUpdatedAtEpochMillis, note.isPinned, note.isFavorite,
                note.isArchived, note.isTrashed, note.trashedAtEpochMillis, note.wasArchivedBeforeTrash,
                preview.taskSummary.completed, preview.taskSummary.total,
            )
            requireFresh(expected)
            db.noteDao().insertNote(entity)
            check(dao.delete(id) == 1)
        }
        synchronized(monitor) { cursors.remove(id) }
        Unit
    }
}
