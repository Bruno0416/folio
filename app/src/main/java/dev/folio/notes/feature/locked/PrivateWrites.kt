package dev.folio.notes.feature.locked

import dev.folio.notes.feature.locked.data.StagedVaultContent
import dev.folio.notes.feature.locked.data.VaultRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Process-owned pending writes contain only authenticated ciphertext. */
class PrivateWrites(
    private val vault: VaultRepository,
    scope: CoroutineScope,
) {
    private val pending = mutableMapOf<String, StagedVaultContent>()
    private val writer = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val failed = MutableStateFlow(false)
    val saveFailed = failed.asStateFlow()

    init {
        scope.launch {
            for (signal in wake) {
                delay(120)
                try {
                    flush()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // Retain sealed edits for retry. The UI observes saveFailed.
                }
            }
        }
    }

    fun stage(id: String, title: String, body: String) {
        val edit = vault.stageContent(id, title, body)
        synchronized(pending) { pending[id] = edit }
        wake.trySend(Unit)
    }

    fun retry() {
        wake.trySend(Unit)
    }

    suspend fun flush() = writer.withLock {
        try {
            while (true) {
                val (id, edit) = synchronized(pending) {
                    pending.entries.firstOrNull()?.let { it.key to it.value }
                } ?: break
                vault.persistStaged(edit)
                synchronized(pending) {
                    if (pending[id] === edit) pending.remove(id)
                }
            }
            failed.value = false
        } catch (exception: Exception) {
            failed.value = true
            throw exception
        }
    }
}
