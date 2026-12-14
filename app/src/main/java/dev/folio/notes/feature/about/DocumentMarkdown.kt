package dev.folio.notes.feature.about

/** A block of the small Markdown subset used by bundled documents. */
internal sealed interface DocumentBlock {
    data class Heading(val level: Int, val text: String) : DocumentBlock
    data class Paragraph(val text: String) : DocumentBlock
    data class Bullet(val text: String) : DocumentBlock
}

/** A run of inline text; [bold] marks `**strong**` spans. */
internal data class InlineSpan(val text: String, val bold: Boolean)

/**
 * Parses headings (`#` to `###`), `-`/`*` bullets and paragraphs. Consecutive text lines join into
 * one paragraph; blank lines separate blocks. Everything else is kept as plain text.
 */
internal object DocumentMarkdown {
    private val heading = Regex("^(#{1,6})\\s+(.*)$")
    private val bullet = Regex("^\\s*[-*]\\s+(.*)$")

    fun parse(source: String): List<DocumentBlock> {
        val blocks = mutableListOf<DocumentBlock>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) blocks += DocumentBlock.Paragraph(paragraph.toString().trim())
            paragraph.clear()
        }
        for (raw in source.lineSequence()) {
            // Block quotes render as plain paragraphs; only the marker is dropped.
            val line = raw.trimEnd().replaceFirst(Regex("^\\s*>\\s?"), "")
            val h = heading.matchEntire(line)
            val b = bullet.matchEntire(line)
            when {
                line.isBlank() -> flush()
                h != null -> {
                    flush()
                    blocks += DocumentBlock.Heading(h.groupValues[1].length.coerceAtMost(3), h.groupValues[2].trim())
                }
                b != null -> {
                    flush()
                    blocks += DocumentBlock.Bullet(b.groupValues[1].trim())
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(line.trim())
                }
            }
        }
        flush()
        return blocks
    }

    /** Splits `**bold**` spans. An unmatched marker stays literal. */
    fun inline(text: String): List<InlineSpan> {
        val spans = mutableListOf<InlineSpan>()
        var rest = text
        while (rest.isNotEmpty()) {
            val open = rest.indexOf("**")
            val close = if (open >= 0) rest.indexOf("**", open + 2) else -1
            if (open < 0 || close < 0) {
                spans += InlineSpan(rest, false)
                break
            }
            if (open > 0) spans += InlineSpan(rest.substring(0, open), false)
            spans += InlineSpan(rest.substring(open + 2, close), true)
            rest = rest.substring(close + 2)
        }
        return spans
    }
}
