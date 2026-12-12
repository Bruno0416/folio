import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine
import java.io.File
import kotlin.math.ceil
import kotlin.system.measureNanoTime

@Volatile private var observed:Any? = null

private fun procMemory(field:String): Long = runCatching {
    val entry=File("/proc/self/status").useLines { lines -> lines.first { it.startsWith("$field:") } }
    Regex("[0-9]+").find(entry)!!.value.toLong()
}.getOrDefault(-1)

fun main(args:Array<String>) {
    val mode=args.single()
    require(mode in listOf("kotlin","delta","mirror","snapshot"))
    val unit="- [x] Café 🌻\n## Heading\nPlain e\u0301 العربية\n"
    val engine=DefaultMarkdownEngine()
    println("utf16\tmode\tn\tp50_ns\tp95_ns\tp99_ns\tmax_ns\trss_kib\thwm_kib")
    for(size in listOf(1_000,20_000,100_000,500_000,1_000_000)) {
        val original=unit.repeat(size/unit.length).padEnd(size)
        val at=(size/2/unit.length)*unit.length+7
        val times=ArrayList<Long>()
        repeat(3) {
            // Initialization and final snapshot/integrity checks are outside the per-keystroke clock.
            val h=if(mode=="kotlin") 0L else Native.open(original.toCharArray())
            var mirror=original
            var offset=at
            var layout=if(mode=="kotlin") engine.analyze(mirror) else null
            try {
                repeat(45) { i ->
                    val nanos=measureNanoTime {
                        if(mode=="kotlin") {
                            val updated=mirror.replaceRange(offset,offset,"z")
                            layout=engine.analyzeEdit(mirror,requireNotNull(layout),updated)
                            mirror=updated
                            observed=layout
                        } else {
                            check(Native.edit(h,1,offset,offset,"z".toCharArray())==offset+1)
                            val changed=Native.info(h,1,0,0)
                            check(changed.size==3 && changed[0]==10 && changed[2]-changed[1]==6)
                            observed=changed
                            when(mode) {
                                "mirror" -> mirror=mirror.replaceRange(offset,offset,"z")
                                "snapshot" -> mirror=Native.text(h,-1,-1).concatToString()
                            }
                        }
                        offset++
                    }
                    if(i>=10) times.add(nanos)
                }
                val expected=original.replaceRange(at,at,"z".repeat(45))
                if(mode!="delta") check(mirror==expected)
                if(mode!="kotlin") {
                    check(Native.text(h,-1,-1).concatToString()==expected)
                    check(Native.info(h,0,0,0).contentEquals(intArrayOf(offset,offset)))
                } else check(layout==engine.analyze(expected))
            } finally { if(h!=0L) Native.close(h) }
        }
        val sorted=times.sorted()
        fun p(x:Double)=sorted[ceil(sorted.size*x).toInt()-1]
        println(listOf(size,mode,sorted.size,p(.5),p(.95),p(.99),sorted.last(),procMemory("VmRSS"),procMemory("VmHWM")).joinToString("\t"))
    }
}
