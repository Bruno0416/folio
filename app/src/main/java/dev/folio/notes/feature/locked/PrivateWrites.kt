package dev.folio.notes.feature.locked

import dev.folio.notes.feature.locked.data.StagedVaultContent
import dev.folio.notes.feature.locked.data.VaultRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Process-owned pending writes contain only authenticated ciphertext. */
class PrivateWrites(
    private val vault: VaultRepository,
    private val scope: CoroutineScope,
) {
    private val pending = mutableMapOf<String, StagedVaultContent>()
    private val writer = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val failed = MutableStateFlow(false)
    val saveFailed = failed.asStateFlow()

    init {
        scope.launch {
            for (signal in wake) {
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

    /** Android can reclaim a stopped process. Wait for a pending disk commit at that boundary only. */
    fun flushForStop() {
        if (synchronized(pending) { pending.isEmpty() }) return
        val committed = CountDownLatch(1)
        scope.launch(Dispatchers.IO) {
            try {
                flush()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The encrypted batch remains available and flush reports the failure.
            } finally {
                committed.countDown()
            }
        }
        if (!committed.await(1_200, TimeUnit.MILLISECONDS)) {
            failed.value = true
            retry()
        }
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
