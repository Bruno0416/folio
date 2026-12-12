import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.MarkdownEditResult
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import kotlin.math.ceil
import kotlin.system.measureNanoTime

object Native {
    init { System.load(requireNotNull(System.getenv("FOLIO_PROBE_LIB"))) }
    external fun open(text: CharArray): Long
    external fun close(handle: Long)
    external fun edit(handle: Long, op: Int, a: Int, b: Int, fragment: CharArray): Int
    external fun text(handle: Long, a: Int, b: Int): CharArray
    external fun info(handle: Long, op: Int, a: Int, b: Int): IntArray
    external fun pure(handle: Long, op: Int, a: Int, b: Int, fragment: CharArray, repeat: Int, samples: Int): LongArray
}

private data class Case(val name: String, val op: Int, val a: Int, val b: Int = a, val insert: String = "", val count: Int = 1)
private data class State(val source: String, val layout: MarkdownDocumentLayout, val selection: TextSelectionRange)
private val engine = DefaultMarkdownEngine()
@Volatile private var sink: Any? = null

private fun kotlinEdit(state: State, c: Case, index: Int): State {
    val a = c.a + index
    val b = c.b + index
    val edit = when (c.op) {
        1 -> MarkdownEditResult(state.source.replaceRange(a,b,c.insert),TextSelectionRange(a+c.insert.length,a+c.insert.length))
        2 -> requireNotNull(engine.handleEnter(state.source,TextSelectionRange(a,a)))
        3 -> engine.toggleTaskCheckbox(state.source,state.source.substring(0,a).count { it == '\n' })
        4 -> engine.setBlockType(state.source,TextSelectionRange(a,b),MarkdownBlockType.CHECKLIST_UNCHECKED)
        else -> error("Invalid edit")
    }
    return State(edit.text,engine.analyzeEdit(state.source,state.layout,edit.text),edit.selection)
}

// Same source-offset range as the block-style request. A binary search avoids scanning
// offscreen spans. Styles are sorted by line in the production layout.
private fun visibleStyles(state: State, a: Int, b: Int): IntArray {
    val layout = state.layout
    fun line(pos: Int): Int {
        val found = layout.lines.binarySearchBy(pos) { it.end }
        return if (found < 0) -found-1 else found
    }
    val first = line(a)
    val last = line(b)
    var low = 0
    var high = layout.spans.size
    while (low < high) {
        val middle = (low+high)/2
        if (layout.spans[middle].lineIndex < first) low=middle+1 else high=middle
    }
    val result = ArrayList<Int>()
    for (i in low until layout.spans.size) {
        val s = layout.spans[i]
        if (s.lineIndex > last) break
        result.add(s.kind.ordinal); result.add(s.start); result.add(s.end)
    }
    return result.toIntArray()
}

private val unit = "- [x] Café 🌻\n## Heading\nPlain e\u0301 العربية\n"
private fun fixture(size: Int) = unit.repeat(size/unit.length).padEnd(size)
private fun cases(source: String): List<Case> {
    val mid = (source.length/2/unit.length)*unit.length + 7
    val lines = source.lines()
    fun endOf(n: Int) = lines.take(n).sumOf { it.length + 1 }.coerceAtMost(source.length)
    return buildList {
        for ((loc,offset) in listOf("start" to 0,"middle" to mid,"end" to source.length))
            add(Case("insert_$loc",1,offset,insert="s"))
        add(Case("sustained32",1,mid,insert="k",count=32))
        add(Case("delete",1,mid,mid+1))
        add(Case("split_task",2,8))
        add(Case("join_lines",1,source.indexOf('\n'),source.indexOf('\n')+1))
        add(Case("toggle_task",3,0))
        add(Case("paste",1,mid,insert="## Plan\n- [ ] Café 🌻\n".repeat(20)))
        for (n in listOf(100,1000)) if (lines.size >= n) add(Case("checklist_${n}_reversed",4,endOf(n),0))
        add(Case("visible_160",7,0,160))
        add(Case("snapshot",8,0))
        add(Case("visible_block_styles",9,0,160))
    }
}

private fun measuredKotlin(state: State, c: Case): State {
    var next = state
    when(c.op) {
        7 -> sink = state.source.substring(c.a,c.b)
        8 -> sink = state.source
        9 -> sink = visibleStyles(state,c.a,c.b)
        else -> repeat(c.count) { next=kotlinEdit(next,c,it) }
    }
    sink=if(c.op<7) next else sink
    return next
}

private fun nativeOperation(handle: Long,c: Case) {
    when(c.op) {
        7 -> sink = Native.text(handle,c.a,c.b).concatToString()
        8 -> sink = Native.text(handle,-1,-1).concatToString()
        9 -> sink = Native.info(handle,2,c.a,c.b)
        else -> repeat(c.count) { i ->
            sink = Native.edit(handle,c.op,c.a+i,c.b+i,c.insert.toCharArray())
        }
    }
}
private val empty = CharArray(0)
private fun restore(handle: Long,c:Case) { if (c.op<7) repeat(c.count) {Native.edit(handle,5,0,0,empty)} }

private fun verify(initial: State, c:Case, handle:Long) {
    val expected = measuredKotlin(initial,c)
    val kotlinValue = sink
    nativeOperation(handle,c)
    if (c.op<7) {
        check(expected.source == Native.text(handle,-1,-1).concatToString()) { "source ${c.name}" }
        check(Native.info(handle,0,0,0).contentEquals(intArrayOf(expected.selection.start,expected.selection.end))) { "selection ${c.name}" }
        // Compare all supported block spans, their ordering and their UTF-16 offsets.
        check(visibleStyles(expected,0,expected.source.length).contentEquals(Native.info(handle,2,0,expected.source.length))) { "layout ${c.name}" }
    } else if (c.op==9) {
        check((kotlinValue as IntArray).contentEquals(sink as IntArray))
    } else check(kotlinValue==sink)
    restore(handle,c)
    check(initial.source == Native.text(handle,-1,-1).concatToString())
}

private fun bridgeChecks() {
    val h=Native.open("a🌻b".toCharArray())
    try {
        check(runCatching { Native.edit(h,1,2,2,empty) }.exceptionOrNull()?.message == "ScalarBoundary")
        check(runCatching { Native.edit(h,1,0,0,charArrayOf('\uDFFF')) }.exceptionOrNull()?.message == "InvalidText")
        Native.edit(h,1,1,3,"é".toCharArray())
        Native.edit(h,5,0,0,empty)
        Native.edit(h,6,0,0,empty)
        check(Native.text(h,-1,-1).concatToString()=="aéb")
    } finally { Native.close(h) }
    check(runCatching { Native.text(h,-1,-1) }.exceptionOrNull()?.message=="InvalidHandle")
}

fun main(args:Array<String>) {
    bridgeChecks()
    val device=args.firstOrNull()=="device"
    val rounds=if (device) 2 else 3
    val samples=if (device) 5 else 35
    val warm=if (device) 3 else 12
    println("size\toperation\tengine\tsamples\tp50_ns\tp95_ns\tp99_ns\tmax_ns")
    for (size in listOf(1_000,20_000,100_000,500_000,1_000_000)) {
        val source=fixture(size)
        val initial=State(source,engine.analyze(source),TextSelectionRange(0,0))
        val h=Native.open(source.toCharArray())
        try {
            for (c in cases(source)) {
                verify(initial,c,h)
                for (mode in listOf("kotlin","rust","jni")) {
                    val times=ArrayList<Long>()
                    repeat(rounds) {
                        if (mode=="rust") {
                            times.addAll(Native.pure(h,c.op,c.a,c.b,c.insert.toCharArray(),c.count,warm+samples).drop(warm))
                        } else repeat(warm+samples) { iteration ->
                            val elapsed=measureNanoTime {
                                if(mode=="jni") nativeOperation(h,c) else measuredKotlin(initial,c)
                            }
                            if(mode=="jni") restore(h,c)
                            if(iteration>=warm) times.add(elapsed)
                        }
                    }
                    val sorted=times.sorted()
                    fun p(n:Double)=sorted[ceil(sorted.size*n).toInt()-1]
                    println(listOf(size,c.name,mode,sorted.size,p(.5),p(.95),if(sorted.size>=100) p(.99) else "-",sorted.last()).joinToString("\t"))
                }
            }
        } finally { Native.close(h) }
    }
}
