package dev.folio.notes.feature.locked

import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.core.model.SystemFolioClock
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import dev.folio.notes.feature.locked.data.VaultRepository
import java.util.UUID
import kotlin.system.measureNanoTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VaultTimingTest {
    @Test fun measureAuthenticatedReadWriteOnSyntheticDiskDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "vault-timing-${UUID.randomUUID()}"
        val db = FolioDatabase.create(context, name)
        try {
            val repo = VaultRepository(db, DefaultMarkdownEngine(), SystemFolioClock)
            val fixturePassword = UUID.randomUUID().toString()
            repo.setup(fixturePassword.toCharArray())
            val note = repo.createNote()
            val times = mutableMapOf<String, MutableList<Long>>()
            fun record(label: String, nanos: Long) {
                times.getOrPut(label) { mutableListOf() }.add(nanos)
            }
            repeat(5) {
                repo.lock()
                record("unlock", measureNanoTime { repo.unlock(fixturePassword.toCharArray()) })
            }
            repo.getNote(note.id)
            val body = "Synthetic Markdown task ".repeat(45)
            repeat(21) { i ->
                val edited = body + i
                val start = System.nanoTime()
                val staged = repo.stageContent(note.id, "Fixture", edited)
                val stagedAt = System.nanoTime()
                repo.persistStaged(staged)
                val committed = System.nanoTime()
                val actual = repo.getNote(note.id)
                val readAt = System.nanoTime()
                assertEquals(edited, actual?.bodyMarkdown)
                if (i > 0) {
                    record("encrypt", stagedAt - start)
                    record("commit", committed - stagedAt)
                    record("read_decrypt", readAt - committed)
                }
            }
            times.forEach { (label, samples) ->
                val sorted = samples.sorted()
                Log.i("FolioQaTiming", "$label n=${sorted.size} median_us=${sorted[sorted.size / 2] / 1000}")
            }
            repo.lock()
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
