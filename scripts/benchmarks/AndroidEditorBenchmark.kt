import android.os.Debug
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlin.math.ceil

private const val Samples = 101

private fun measure(size: Int, scenario: String, edit: () -> Int) {
    var checksum = 0L
    repeat(20) { checksum += edit() }
    val times = LongArray(Samples)
    val allocated = Debug.getRuntimeStat("art.gc.bytes-allocated")?.toLongOrNull()
    val cpuStart = Debug.threadCpuTimeNanos()
    for (i in times.indices) {
        val start = System.nanoTime()
        checksum += edit()
        times[i] = System.nanoTime() - start
    }
    val cpu = Debug.threadCpuTimeNanos() - cpuStart
    val allocatedEnd = Debug.getRuntimeStat("art.gc.bytes-allocated")?.toLongOrNull()
    val bytes = if (allocated == null || allocatedEnd == null) -1 else (allocatedEnd - allocated) / Samples
    times.sort()
    fun percentile(p: Double) = times[ceil(Samples * p).toInt() - 1]
    println("$size\t$scenario\t${percentile(.50)}\t${percentile(.95)}\t${percentile(.99)}\t${cpu / Samples}\t$bytes\t$checksum")
}

fun main() {
    val engine = DefaultMarkdownEngine()
    val line = "- [x] buy **café**!\n"
    val pasted = "- [ ] tomorrow\n> follow up\n".repeat(6)
    println("utf16\tscenario\tp50_ns\tp95_ns\tp99_ns\tmean_cpu_ns\tmean_process_allocated_bytes\tchecksum")
    for (size in listOf(1_000, 20_000, 100_000, 500_000)) {
        val source = line.repeat(size / line.length + 1).take(size)
        val cursor = (size / 2) / line.length * line.length + 9
        val selection = TextSelectionRange(cursor, cursor)
        measure(size, "enter") { engine.handleEnter(source, selection)!!.text.length }
        for (lines in listOf(100, 1_000)) {
            if (lines * line.length <= source.length) {
                val range = TextSelectionRange(0, lines * line.length)
                measure(size, "quote_${lines}_lines") {
                    engine.setBlockType(source, range, MarkdownBlockType.QUOTE).text.length
                }
            }
        }
        val original = engine.analyze(source)
        var text = source
        var layout = original
        var offset = cursor
        measure(size, "continuous_typing_analyze") {
            val next = text.replaceRange(offset, offset, "a")
            layout = engine.analyzeEdit(text, layout, next)
            text = next
            offset++
            layout.lines.size + layout.spans.size
        }
        measure(size, "paste_12_lines_analyze") {
            val next = source.replaceRange(cursor, cursor, pasted)
            val updated = engine.analyzeEdit(source, original, next)
            updated.lines.size + updated.spans.size
        }
    }
}
