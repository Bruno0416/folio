package dev.folio.notes.core.contracts

import dev.folio.notes.core.model.ActiveFormattingState
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.MarkdownEditResult
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.MarkdownPreview
import dev.folio.notes.core.model.TextSelectionRange

interface MarkdownEngine {
    fun analyze(markdown: String): MarkdownDocumentLayout
    /** Reuse the layout produced for previousText when updating a document revision. */
    fun analyzeEdit(
        previousText: String,
        previousLayout: MarkdownDocumentLayout,
        text: String,
    ): MarkdownDocumentLayout = analyze(text)

    fun extractPreview(markdown: String): MarkdownPreview
    fun activeFormattingAt(
        markdown: String,
        selection: TextSelectionRange,
        layout: MarkdownDocumentLayout = analyze(markdown),
    ): ActiveFormattingState
    fun toggleInlineStyle(
        markdown: String,
        selection: TextSelectionRange,
        style: MarkdownInlineStyle,
    ): MarkdownEditResult

    fun setBlockType(
        markdown: String,
        selection: TextSelectionRange,
        targetType: MarkdownBlockType,
    ): MarkdownEditResult

    fun toggleTaskCheckbox(
        markdown: String,
        lineIndex: Int,
    ): MarkdownEditResult

    fun handleEnter(
        markdown: String,
        selection: TextSelectionRange,
    ): MarkdownEditResult?

    fun handleBackspace(
        markdown: String,
        selection: TextSelectionRange,
    ): MarkdownEditResult?

    fun removeUnusedEmptyTokens(
        markdown: String,
        emptyTokenRanges: List<IntRange>,
    ): String
}
