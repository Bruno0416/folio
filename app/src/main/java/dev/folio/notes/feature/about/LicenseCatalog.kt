package dev.folio.notes.feature.about

/** One third-party component listed under Open-source licenses. */
internal data class LicensedComponent(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val spdx: String,
    val licenseName: String,
    val copyright: String,
    val url: String,
    /** Raw resource name of the full licence text, or null when the catalog has none. */
    val licenseResource: String?,
)

/**
 * Parses `res/raw/third_party_licenses.json`. Pure Kotlin, so the JVM tests cover it without the
 * Android `org.json` stubs. Malformed input yields an empty list instead of a crash.
 */
internal object LicenseCatalog {
    fun parse(json: String): List<LicensedComponent> {
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return emptyList()
        val texts = root["licenseTexts"] as? Map<*, *> ?: emptyMap<String, Any>()
        val components = root["components"] as? List<*> ?: return emptyList()
        return components.mapNotNull { item ->
            val c = item as? Map<*, *> ?: return@mapNotNull null
            fun field(name: String) = (c[name] as? String).orEmpty()
            val name = field("name").ifBlank { return@mapNotNull null }
            val textKey = field("licenseText")
            LicensedComponent(
                id = field("id").ifBlank { name },
                name = name,
                version = field("version"),
                author = field("author"),
                spdx = field("spdx"),
                licenseName = field("licenseName").ifBlank { field("spdx") },
                copyright = field("copyright"),
                url = field("url"),
                licenseResource = (texts[textKey] as? String)?.takeIf { it.isNotBlank() },
            )
        }.distinctBy { it.id }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
}

/** Minimal JSON reader: objects, arrays, strings, numbers, booleans and null. */
internal class MiniJson private constructor(private val s: String) {
    private var i = 0

    companion object {
        fun parse(text: String): Any? = MiniJson(text).run {
            val value = value()
            skip()
            require(i == s.length) { "Trailing content at $i" }
            value
        }
    }

    private fun skip() {
        while (i < s.length && s[i].isWhitespace()) i++
    }

    private fun value(): Any? {
        skip()
        require(i < s.length) { "Unexpected end" }
        return when (val c = s[i]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> str()
            't' -> literal("true", true)
            'f' -> literal("false", false)
            'n' -> literal("null", null)
            else -> if (c == '-' || c.isDigit()) num() else error("Unexpected '$c' at $i")
        }
    }

    private fun literal(word: String, result: Any?): Any? {
        require(s.startsWith(word, i)) { "Bad literal at $i" }
        i += word.length
        return result
    }

    private fun num(): Double {
        val start = i
        while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
        return s.substring(start, i).toDouble()
    }

    private fun obj(): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        i++
        skip()
        if (s.getOrNull(i) == '}') return out.also { i++ }
        while (true) {
            skip()
            require(s.getOrNull(i) == '"') { "Expected key at $i" }
            val key = str()
            skip()
            require(s.getOrNull(i) == ':') { "Expected ':' at $i" }
            i++
            out[key] = value()
            skip()
            when (s.getOrNull(i)) {
                ',' -> i++
                '}' -> return out.also { i++ }
                else -> error("Expected ',' or '}' at $i")
            }
        }
    }

    private fun arr(): List<Any?> {
        val out = ArrayList<Any?>()
        i++
        skip()
        if (s.getOrNull(i) == ']') return out.also { i++ }
        while (true) {
            out += value()
            skip()
            when (s.getOrNull(i)) {
                ',' -> i++
                ']' -> return out.also { i++ }
                else -> error("Expected ',' or ']' at $i")
            }
        }
    }

    private fun str(): String {
        val sb = StringBuilder()
        i++
        while (true) {
            require(i < s.length) { "Unterminated string" }
            val c = s[i++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    when (val e = s[i++]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            sb.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> sb.append(e)
                    }
                }
                else -> sb.append(c)
            }
        }
    }
}
