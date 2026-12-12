import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import java.lang.management.ManagementFactory
import kotlin.system.measureNanoTime

/** Host-only incremental parsing across document shapes. The Android pixel probe measures UI latency. */
fun main() {
    val shapes = mapOf(
        "paragraph" to "A long plain paragraph with spaces. ",
        "short_lines" to "Small paragraph.\n\n",
        "long_lines" to ("Long sentence. ".repeat(256) + "\n"),
        "mixed" to "## Agenda\nReview **today** and `tomorrow`.\n> Follow up\n",
        "list" to "1. First item\n2. Second item\n",
        "tasks" to "- [ ] Pending item\n- [x] Done\n",
        "headings" to "# Morning\n## Afternoon\n### Evening\n",
        "unicode" to "Café e\u0301 🌻 👨‍👩‍👧‍👦 العربية\n",
    )
    val engine = DefaultMarkdownEngine()
    val thread = ManagementFactory.getThreadMXBean()
    println("utf16\tshape\tposition\tsamples\tp50_us\tp95_us\tp99_us\tmax_us\tmean_cpu_us")
    for (size in listOf(1_000, 20_000, 100_000, 500_000)) {
        for ((shape, unit) in shapes) {
            val repeated = unit.repeat(size / unit.length)
            val original = repeated.padEnd(size)
            for (position in listOf("start", "middle", "end")) {
                val initialOffset = when (position) {
                    "start" -> 0
                    "middle" -> (size / 2 / unit.length) * unit.length
                    else -> size
                }
                var offset = if (position == "middle" && initialOffset == 0) size / 2 else initialOffset
                val editStart = offset
                var text = original
                var layout = engine.analyze(text)
                fun insert() {
                    val next = text.replaceRange(offset, offset, "a")
                    layout = engine.analyzeEdit(text, layout, next)
                    text = next
                    offset++
                }
                repeat(10) { insert() }
                val samples = LongArray(100)
                val cpuStart = thread.currentThreadCpuTime
                for (index in samples.indices) samples[index] = measureNanoTime { insert() }
                val cpu = (thread.currentThreadCpuTime - cpuStart) / samples.size
                check(text == original.replaceRange(editStart, editStart, "a".repeat(110)))
                check(layout == engine.analyze(text)) { "Layout mismatch at $size/$shape/$position" }
                samples.sort()
                println(listOf(size, shape, position, samples.size, samples[49] / 1000,
                    samples[94] / 1000, samples[98] / 1000, samples.last() / 1000, cpu / 1000).joinToString("\t"))
            }
        }
    }
}
