package dev.folio.qa.storage

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.os.Process
import dev.folio.notes.core.model.TextNormalizer
import dev.folio.notes.data.db.FolioDatabase
import dev.folio.notes.data.db.NoteSummaryRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File

class StorageRunner : Instrumentation() {
    private lateinit var args: Bundle

    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        args = arguments
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            measure()
            result.putString("stream", "Storage experiment complete")
            finish(Activity.RESULT_OK, result)
        } catch (failure: Throwable) {
            result.putString("stream", failure.stackTraceToString())
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun asset(filename: String) = context.assets.open(filename).bufferedReader().use { it.readLines() }

    private fun measure() {
        val size = args.getString("size")!!.toInt()
        val mode = args.getString("mode")!!
        require(size in setOf(1000, 10000, 50000, 100000) && mode in setOf("room", "indexed"))
        val name = "rc21-matched-$mode-$size.db"
        val target = targetContext
        val file = target.getDatabasePath(name)
        check(!file.exists()) { "Each measurement needs an unused synthetic database" }
        val output = File(target.filesDir, "$name.tsv")
        val cpuStart = Process.getElapsedCpuTime()
        output.printWriter().use { log ->
            fun sample(op: String, i: Int, digest: Long, since: Long) {
                val duration = System.nanoTime() - since
                log.println("S\t$op\t$i\t$duration\t$digest")
            }
            val started = System.nanoTime()
            val room = FolioDatabase.create(target, name)
            try {
                val db = room.openHelper.writableDatabase
                check(db.isExecPerConnectionSQLSupported)
                for (setting in listOf("synchronous=FULL", "cache_size=-4096", "wal_autocheckpoint=100")) {
                    db.execPerConnectionSQL("PRAGMA $setting", emptyArray())
                }
                if (mode == "indexed") asset("indexes.txt").forEach { db.execSQL(it) }
                sample("open", 0, 0, started)
                fun scalar(sql: String) = db.query(sql).use { check(it.moveToFirst()); it.getString(0) }
                val settings = listOf("SELECT sqlite_source_id()", "PRAGMA journal_mode", "PRAGMA synchronous", "PRAGMA page_size", "PRAGMA cache_size", "PRAGMA wal_autocheckpoint")
                log.println("META\t" + settings.joinToString("\t", transform = ::scalar))
                val seed = asset("seed.txt")
                val start = System.nanoTime()
                db.beginTransaction()
                try {
                    seed.forEach { db.execSQL(it.replace("@SIZE@", size.toString())) }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                sample("import", 0, size.toLong(), start)
                val dao = room.noteDao()
                for (line in asset("queries.tsv")) {
                    val (op, raw, escaped, sql) = line.split('\t')
                    val values = if ("?1" in sql) arrayOf<Any?>(escaped) else emptyArray()
                    db.query("EXPLAIN QUERY PLAN $sql", values).use { cursor ->
                        while (cursor.moveToNext()) log.println("P\t$op\t" + cursor.getString(3))
                    }
                    val query = TextNormalizer.escapeSqlLikeLiteral(TextNormalizer.normalizeForSearch(raw))
                    check(query == escaped)
                    for (round in -2 until 12) {
                        val t = System.nanoTime()
                        val hash = runBlocking {
                            if (op == "counts") {
                                val c = dao.observeLibraryCounts().first()
                                listOf(c.active,c.favorites,c.reminders,c.archived,c.trashed,c.unfiled)
                                    .fold(0L) { a,b -> a*31+b }
                            } else {
                                val rows = when (op) {
                                    "folder_list" -> dao.observeFolderNotes("f009", 0, "").first()
                                    "favorites" -> dao.observeFavoriteNotes(0, "").first()
                                    "archive" -> dao.observeArchivedNotes(0, "").first()
                                    "trash" -> dao.observeTrashedNotes(0, "").first()
                                    else -> dao.observeAllActiveNotes(1,query).first()
                                }
                                rows.fold(0L) { hash: Long,row:NoteSummaryRow -> row.id.fold(hash) { a,b -> a*31+b.code } }
                            }
                        }
                        sample(op, round, hash, t)
                    }
                }
                for (line in asset("writes.tsv")) {
                    val (op, sql) = line.split('\t')
                    val reps = if (op == "rebuild") 3 else 24
                    val batch = sql.removePrefix("BEGIN;").removeSuffix("COMMIT;").split(';').filter {it.isNotBlank()}
                    for (i in -2 until reps) {
                        val t = System.nanoTime()
                        if (op == "edit_burst_20") {
                            db.beginTransaction()
                            try {
                                batch.forEach {db.execSQL(it)}
                                db.setTransactionSuccessful()
                            } finally {
                                db.endTransaction()
                            }
                        } else db.execSQL(sql)
                        sample(op,i,0,t)
                    }
                }
                log.println("CHECK\t" + scalar("PRAGMA quick_check") + "\t" + scalar("SELECT count(*) FROM notes"))
                db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                log.println("SIZE\t" + file.length())
                val peak = File("/proc/self/status").readLines().first { it.startsWith("VmHWM:") }
                log.println("RESOURCE\t" + (Process.getElapsedCpuTime() - cpuStart) + "\t" + peak)
            } finally {
                room.close()
            }
        }
    }
}
