// The JNI symbols of the isolated native probe refer to the default-package Native class.
object Native {
    init { System.loadLibrary("folio_editor_probe") }
    external fun open(text: CharArray): Long
    external fun close(handle: Long)
    external fun edit(handle: Long, op: Int, a: Int, b: Int, fragment: CharArray): Int
    external fun text(handle: Long, a: Int, b: Int): CharArray
    external fun info(handle: Long, op: Int, a: Int, b: Int): IntArray
}
