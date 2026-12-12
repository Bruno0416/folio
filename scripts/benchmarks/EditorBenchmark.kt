import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlin.system.measureNanoTime

/** Host JVM microbenchmark. Values are nanoseconds per complete source edit. */
fun main() {
    val engine = DefaultMarkdownEngine()
    println("chars lines p50_ns p95_ns p99_ns consumed_chars")
    for (size in listOf(1_000, 20_000, 100_000, 500_000)) {
        val document = "- [x] sample1234567\n".repeat(size / 20)
        for (lines in listOf(0, 100, 1_000)) {
            if (lines * 20 > document.length) continue
            var consumed = 0L
            fun sample() {
                val edit = if (lines == 0) {
                    engine.handleEnter(document, TextSelectionRange(12, 12))!!
                } else {
                    engine.setBlockType(document, TextSelectionRange(0, lines * 20), MarkdownBlockType.QUOTE)
                }
                consumed += edit.text.length
            }
            repeat(50) { sample() }
            val elapsed = LongArray(201) { measureNanoTime { sample() } }.sorted()
            println("$size $lines ${elapsed[100]} ${elapsed[190]} ${elapsed[198]} $consumed")
        }
    }
}
