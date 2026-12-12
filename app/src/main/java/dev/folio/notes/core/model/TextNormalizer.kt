package dev.folio.notes.core.model

import java.text.Normalizer
import java.util.Locale

object TextNormalizer {
    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

    /**
     * Normalizes text for accent-insensitive, case-insensitive literal substring search.
     * Characters like '%' and '_' are preserved literally.
     */
    fun normalizeForSearch(input: String): String {
        if (input.isEmpty()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return combiningMarksRegex.replace(decomposed, "").lowercase(Locale.ROOT)
    }

    /**
     * Normalizes folder names for uniqueness checks: trims outer whitespace and lowercases.
     */
    fun normalizeFolderKey(rawName: String): String =
        rawName.trim().lowercase(Locale.ROOT)

    /**
     * Escapes SQL LIKE wildcards ('%', '_', '\') using '\' as the escape character.
     */
    fun escapeSqlLikeLiteral(query: String): String {
        if (query.isEmpty()) return ""
        val sb = StringBuilder(query.length + 4)
        for (ch in query) {
            when (ch) {
                '\\', '%', '_' -> {
                    sb.append('\\')
                    sb.append(ch)
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
