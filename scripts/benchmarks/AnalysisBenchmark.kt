import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlin.system.measureNanoTime

/** Simulate an insertion halfway through a document with tasks and inline Markdown. */
fun main() {
    val engine = DefaultMarkdownEngine()
    println("characters method median_ns p95_ns checksum")
    for (target in listOf(1_000, 20_000, 100_000, 500_000)) {
        val line = "- [x] buy **coffee** ☕\n"
        val before = line.repeat(target / line.length)
        val layout = engine.analyze(before)
        val position = before.length / 2
        val after = before.replaceRange(position, position, "a")
        for (incremental in listOf(false, true)) {
            var checksum = 0L
            fun sample() {
                val result = if (incremental) engine.analyzeEdit(before, layout, after) else engine.analyze(after)
                checksum += result.spans.last().end + result.taskSummary.completed
            }
            repeat(30) { sample() }
            val samples = LongArray(101) { measureNanoTime { sample() } }.sorted()
            println("${before.length} ${if (incremental) "edit" else "full"} ${samples[50]} ${samples[95]} $checksum")
        }
    }
}
