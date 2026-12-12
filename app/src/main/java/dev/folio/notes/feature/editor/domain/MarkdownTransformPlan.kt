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
) {
    fun mapOriginalToTransformed(origOffset: Int): Int {
        val clamped = origOffset.coerceIn(0, originalLength)
        var shift = 0
        for (rep in replacements) {
            when {
                clamped >= rep.origEnd -> shift += rep.replacement.length - (rep.origEnd - rep.origStart)
                clamped > rep.origStart -> {
                    val within = (clamped - rep.origStart).coerceAtMost(rep.replacement.length)
                    return (rep.origStart + shift + within).coerceIn(0, transformedLength)
                }
                else -> break
            }
        }
        return (clamped + shift).coerceIn(0, transformedLength)
    }

    companion object {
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
        ): MarkdownTransformPlan {
            if (markdown.isEmpty()) {
                return MarkdownTransformPlan(
                    originalLength = 0,
                    transformedLength = 0,
                    activeLineIndex = activeLineIndex,
                    replacements = emptyList(),
                )
            }

            val replacements = ArrayList<VisualReplacement>()
            val linesByIndex = layout.lines.associateBy { it.lineIndex }

            for (span in layout.spans) {
                val isLineActive = activeLineIndex != null && span.lineIndex == activeLineIndex
                val line = linesByIndex[span.lineIndex]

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
            )
        }
    }
}
