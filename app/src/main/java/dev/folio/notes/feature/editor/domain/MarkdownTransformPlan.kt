package dev.folio.notes.feature.editor.domain

import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.MarkdownSpanKind

/**
 * Pure Kotlin description of visual replacements applied by [OutputTransformation]
 * so transformed offsets stay deterministically aligned with [TextLayoutResult]
 * for interactive checkboxes and quote accent bars.
 */
data class VisualReplacement(
    val origStart: Int,
    val origEnd: Int,
    val replacement: String,
)

data class MarkdownTransformPlan(
    val originalLength: Int,
    val transformedLength: Int,
    val activeLineIndex: Int?,
    val replacements: List<VisualReplacement>,
    val lineIndices: IntRange,
    val spanIndices: IntRange,
) {
    private val shifts = IntArray(replacements.size + 1).also { result ->
        for ((index, edit) in replacements.withIndex()) {
            result[index + 1] = result[index] + edit.replacement.length - (edit.origEnd - edit.origStart)
        }
    }

    fun mapOriginalToTransformed(origOffset: Int): Int {
        val position = origOffset.coerceIn(0, originalLength)
        var low = 0
        var high = replacements.size
        while (low < high) {
            val middle = low + (high - low) / 2
            if (replacements[middle].origEnd <= position) low = middle + 1 else high = middle
        }
        val next = replacements.getOrNull(low)
        if (next != null && position > next.origStart) {
            val within = minOf(position - next.origStart, next.replacement.length)
            return next.origStart + shifts[low] + within
        }
        return position + shifts[low]
    }

    /** Right-biased inverse at a hidden delimiter. Off-window source stays intact. */
    fun mapTransformedToOriginal(transformedOffset: Int): Int {
        val position = transformedOffset.coerceIn(0, transformedLength)
        var low = 0
        var high = replacements.size
        while (low < high) {
            val middle = (low + high) ushr 1
            val edit = replacements[middle]
            val transformedEnd = edit.origEnd + shifts[middle + 1]
            if (transformedEnd <= position) low = middle + 1 else high = middle
        }
        val next = replacements.getOrNull(low)
        if (next != null && position > next.origStart + shifts[low]) {
            return minOf(position - shifts[low], next.origEnd)
        }
        return position - shifts[low]
    }

    companion object {
        fun sourceLineAt(layout: MarkdownDocumentLayout, offset: Int): Int {
            val found = layout.lines.binarySearchBy(offset) { it.end }
            return (if (found >= 0) found else -found - 1).coerceIn(0, layout.lines.lastIndex.coerceAtLeast(0))
        }

        private fun firstSpanAt(layout: MarkdownDocumentLayout, line: Int): Int {
            var low = 0
            var high = layout.spans.size
            while (low < high) {
                val middle = (low + high) ushr 1
                if (layout.spans[middle].lineIndex < line) low = middle + 1 else high = middle
            }
            return low
        }

        /**
         * Non-breaking gutter spaces that reserve horizontal room for the overlaid interactive checkbox
         * while avoiding overlap with task text.
         */
        const val CHECKBOX_GUTTER_TEXT: String = "\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0"
        const val QUOTE_GUTTER_TEXT: String = "\u00A0\u00A0\u00A0"
        const val BULLET_DISPLAY_PREFIX: String = "• "

        fun build(
            markdown: String,
            layout: MarkdownDocumentLayout,
            activeLineIndex: Int?,
            cursorOffset: Int?,
            lineWindow: IntRange = layout.lines.indices,
        ): MarkdownTransformPlan {
            if (markdown.isEmpty()) {
                return MarkdownTransformPlan(
                    originalLength = 0,
                    transformedLength = 0,
                    activeLineIndex = activeLineIndex,
                    replacements = emptyList(),
                    lineIndices = IntRange.EMPTY,
                    spanIndices = IntRange.EMPTY,
                )
            }

            val replacements = ArrayList<VisualReplacement>()

            val lines = lineWindow.first.coerceAtLeast(0)..minOf(lineWindow.last, layout.lines.lastIndex)
            val spans = if (lines.isEmpty()) IntRange.EMPTY else {
                firstSpanAt(layout, lines.first) until firstSpanAt(layout, lines.last + 1)
            }
            for (index in spans) {
                val span = layout.spans[index]
                val isLineActive = activeLineIndex != null && span.lineIndex == activeLineIndex
                val line = layout.lines.getOrNull(span.lineIndex)

                when (span.kind) {
                    MarkdownSpanKind.CHECKBOX_TOKEN -> {
                        // Show interactive checkbox gutter unless cursor is strictly inside the raw "- [ ] " prefix
                        val cursorInsidePrefix = isLineActive &&
                            cursorOffset != null &&
                            line != null &&
                            cursorOffset >= line.start &&
                            cursorOffset < line.start + line.prefixLength
                        if (!cursorInsidePrefix) {
                            replacements.add(
                                VisualReplacement(
                                    origStart = span.start,
                                    origEnd = span.end,
                                    replacement = CHECKBOX_GUTTER_TEXT,
                                ),
                            )
                        }
                    }
                    MarkdownSpanKind.BLOCK_PREFIX -> {
                        if (!isLineActive && line != null) {
                            when (line.blockType) {
                                MarkdownBlockType.HEADING_1,
                                MarkdownBlockType.HEADING_2,
                                MarkdownBlockType.HEADING_3 -> replacements.add(
                                    VisualReplacement(span.start, span.end, ""),
                                )
                                MarkdownBlockType.BULLET_LIST -> replacements.add(
                                    VisualReplacement(span.start, span.end, BULLET_DISPLAY_PREFIX),
                                )
                                MarkdownBlockType.QUOTE -> replacements.add(
                                    VisualReplacement(span.start, span.end, QUOTE_GUTTER_TEXT),
                                )
                                MarkdownBlockType.ORDERED_LIST,
                                MarkdownBlockType.PARAGRAPH,
                                MarkdownBlockType.CHECKLIST_UNCHECKED,
                                MarkdownBlockType.CHECKLIST_CHECKED -> Unit
                            }
                        }
                    }
                    MarkdownSpanKind.SYNTAX_DELIMITER -> {
                        if (!isLineActive) {
                            replacements.add(
                                VisualReplacement(span.start, span.end, ""),
                            )
                        }
                    }
                    else -> Unit
                }
            }

            replacements.sortBy { it.origStart }

            // Guard against any accidental overlap
            val clean = ArrayList<VisualReplacement>(replacements.size)
            var lastEnd = 0
            var totalDelta = 0
            for (rep in replacements) {
                if (rep.origStart >= lastEnd && rep.origEnd <= markdown.length) {
                    clean.add(rep)
                    lastEnd = rep.origEnd
                    totalDelta += rep.replacement.length - (rep.origEnd - rep.origStart)
                }
            }

            return MarkdownTransformPlan(
                originalLength = markdown.length,
                transformedLength = (markdown.length + totalDelta).coerceAtLeast(0),
                activeLineIndex = activeLineIndex,
                replacements = clean,
                lineIndices = lines,
                spanIndices = spans,
            )
        }
    }
}
