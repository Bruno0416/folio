package dev.folio.notes.core.model

data class TextSelectionRange(
    val start: Int,
    val end: Int,
) {
    val min: Int get() = minOf(start, end)
    val max: Int get() = maxOf(start, end)
    val collapsed: Boolean get() = start == end
    val length: Int get() = max - min

    fun coerceIn(maxLength: Int): TextSelectionRange =
        TextSelectionRange(
            start = start.coerceIn(0, maxLength),
            end = end.coerceIn(0, maxLength),
        )
}

data class MarkdownEditResult(
    val text: String,
    val selection: TextSelectionRange,
    val insertedEmptyTokenRange: IntRange? = null,
)

data class TaskSummary(
    val completed: Int = 0,
    val total: Int = 0,
) {
    val hasTasks: Boolean get() = total > 0
}

data class MarkdownPreview(
    val visibleText: String,
    val searchText: String,
    val taskSummary: TaskSummary,
)

enum class MarkdownBlockType {
    PARAGRAPH,
    HEADING_1,
    HEADING_2,
    HEADING_3,
    BULLET_LIST,
    ORDERED_LIST,
    CHECKLIST_UNCHECKED,
    CHECKLIST_CHECKED,
    QUOTE,
}

enum class MarkdownInlineStyle {
    BOLD,
    ITALIC,
    STRIKETHROUGH,
    INLINE_CODE,
}

enum class MarkdownSpanKind {
    HEADING_1,
    HEADING_2,
    HEADING_3,
    BOLD,
    ITALIC,
    STRIKETHROUGH,
    INLINE_CODE,
    QUOTE_TEXT,
    BLOCK_PREFIX,
    SYNTAX_DELIMITER,
    CHECKBOX_TOKEN,
}

data class MarkdownSpan(
    val start: Int,
    val end: Int,
    val kind: MarkdownSpanKind,
    val lineIndex: Int,
)

data class MarkdownLineInfo(
    val lineIndex: Int,
    val start: Int,
    val end: Int,
    val blockType: MarkdownBlockType,
    val prefixLength: Int,
    val orderedNumber: Int? = null,
    val isChecked: Boolean? = null,
)

data class MarkdownDocumentLayout(
    val lines: List<MarkdownLineInfo>,
    val spans: List<MarkdownSpan>,
    val taskSummary: TaskSummary,
)

data class ActiveFormattingState(
    val blockType: MarkdownBlockType = MarkdownBlockType.PARAGRAPH,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isStrikethrough: Boolean = false,
    val isInlineCode: Boolean = false,
)
