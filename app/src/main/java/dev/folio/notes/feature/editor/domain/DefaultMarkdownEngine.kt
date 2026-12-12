package dev.folio.notes.feature.editor.domain

import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.ActiveFormattingState
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.MarkdownEditResult
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.MarkdownLineInfo
import dev.folio.notes.core.model.MarkdownPreview
import dev.folio.notes.core.model.MarkdownSpan
import dev.folio.notes.core.model.MarkdownSpanKind
import dev.folio.notes.core.model.TaskSummary
import dev.folio.notes.core.model.TextSelectionRange

class DefaultMarkdownEngine : MarkdownEngine {

    override fun analyze(markdown: String): MarkdownDocumentLayout {
        val lines = parseLines(markdown)
        val spans = ArrayList<MarkdownSpan>(lines.size * 2)
        var completedTasks = 0
        var totalTasks = 0

        for (line in lines) {
            when (line.blockType) {
                MarkdownBlockType.CHECKLIST_UNCHECKED -> {
                    totalTasks++
                    spans.add(
                        MarkdownSpan(
                            start = indentEnd(markdown, line.start, line.end),
                            end = line.start + line.prefixLength,
                            kind = MarkdownSpanKind.CHECKBOX_TOKEN,
                            lineIndex = line.lineIndex,
                        ),
                    )
                }
                MarkdownBlockType.CHECKLIST_CHECKED -> {
                    totalTasks++
                    completedTasks++
                    spans.add(
                        MarkdownSpan(
                            start = indentEnd(markdown, line.start, line.end),
                            end = line.start + line.prefixLength,
                            kind = MarkdownSpanKind.CHECKBOX_TOKEN,
                            lineIndex = line.lineIndex,
                        ),
                    )
                }
                MarkdownBlockType.HEADING_1,
                MarkdownBlockType.HEADING_2,
                MarkdownBlockType.HEADING_3,
                MarkdownBlockType.BULLET_LIST,
                MarkdownBlockType.ORDERED_LIST,
                MarkdownBlockType.QUOTE -> {
                    spans.add(
                        MarkdownSpan(
                            start = indentEnd(markdown, line.start, line.end),
                            end = line.start + line.prefixLength,
                            kind = MarkdownSpanKind.BLOCK_PREFIX,
                            lineIndex = line.lineIndex,
                        ),
                    )
                }
                MarkdownBlockType.PARAGRAPH -> Unit
            }

            val contentStart = line.start + line.prefixLength
            val contentEnd = line.end

            if (contentStart < contentEnd) {
                when (line.blockType) {
                    MarkdownBlockType.HEADING_1 -> spans.add(
                        MarkdownSpan(contentStart, contentEnd, MarkdownSpanKind.HEADING_1, line.lineIndex),
                    )
                    MarkdownBlockType.HEADING_2 -> spans.add(
                        MarkdownSpan(contentStart, contentEnd, MarkdownSpanKind.HEADING_2, line.lineIndex),
                    )
                    MarkdownBlockType.HEADING_3 -> spans.add(
                        MarkdownSpan(contentStart, contentEnd, MarkdownSpanKind.HEADING_3, line.lineIndex),
                    )
                    MarkdownBlockType.QUOTE -> spans.add(
                        MarkdownSpan(contentStart, contentEnd, MarkdownSpanKind.QUOTE_TEXT, line.lineIndex),
                    )
                    else -> Unit
                }

                parseInlineSpans(
                    text = markdown,
                    contentStart = contentStart,
                    contentEnd = contentEnd,
                    lineIndex = line.lineIndex,
                    out = spans,
                )
            }
        }

        return MarkdownDocumentLayout(
            lines = lines,
            spans = spans,
            taskSummary = TaskSummary(completed = completedTasks, total = totalTasks),
        )
    }

    override fun analyzeEdit(
        previousText: String,
        previousLayout: MarkdownDocumentLayout,
        text: String,
    ): MarkdownDocumentLayout {
        if (previousText == text) return previousLayout
        if (previousLayout.lines.isEmpty()) return analyze(text)
        val commonLength = minOf(previousText.length, text.length)
        val start = matchingEdge(previousText, text, commonLength, fromEnd = false)
        val suffixLength = matchingEdge(previousText, text, commonLength - start, fromEnd = true)

        // Inline markup and block prefixes are line-local. A newline edit may join
        // two old lines or split one, so parse through the end of the last touched line.
        val oldLines = previousLayout.lines
        val first = findLineAt(oldLines, start)
        val last = findLineAt(oldLines, previousText.length - suffixLength)
        if (first.lineIndex == 0 && last.lineIndex == oldLines.lastIndex) return analyze(text)
        val offsetDelta = text.length - previousText.length
        val replacement = analyze(text.substring(first.start, last.end + offsetDelta))
        val lineDelta = replacement.lines.size - (last.lineIndex - first.lineIndex + 1)

        val lines = spliceLayout(
            oldLines, first.lineIndex, last.lineIndex + 1, replacement.lines,
            first.start, first.lineIndex, offsetDelta, lineDelta,
        ) { line, offset, index -> line.shift(offset, index) }
        val oldSpans = previousLayout.spans
        val spans = spliceLayout(
            oldSpans, firstSpanOnOrAfter(oldSpans, first.lineIndex),
            firstSpanOnOrAfter(oldSpans, last.lineIndex + 1), replacement.spans,
            first.start, first.lineIndex, offsetDelta, lineDelta,
        ) { span, offset, index -> span.shift(offset, index) }
        val removed = oldLines.subList(first.lineIndex, last.lineIndex + 1)
        val counts = TaskSummary(
            completed = previousLayout.taskSummary.completed + replacement.taskSummary.completed -
                removed.count { it.isChecked == true },
            total = previousLayout.taskSummary.total + replacement.taskSummary.total -
                removed.count { it.isChecked != null },
        )
        return MarkdownDocumentLayout(lines, spans, counts)
    }

    private fun firstSpanOnOrAfter(spans: List<MarkdownSpan>, lineIndex: Int): Int {
        var low = 0
        var high = spans.size
        while (low < high) {
            val mid = low + (high - low) / 2
            if (spans[mid].lineIndex < lineIndex) low = mid + 1 else high = mid
        }
        return low
    }

    private fun matchingEdge(before: String, after: String, limit: Int, fromEnd: Boolean): Int {
        var matched = 0
        val chunk = 1024
        while (limit - matched >= chunk) {
            val left = if (fromEnd) before.length - matched - chunk else matched
            val right = if (fromEnd) after.length - matched - chunk else matched
            if (!before.regionMatches(left, after, right, chunk)) break
            matched += chunk
        }
        while (matched < limit) {
            val left = if (fromEnd) before.lastIndex - matched else matched
            val right = if (fromEnd) after.lastIndex - matched else matched
            if (before[left] != after[right]) break
            matched++
        }
        return matched
    }

    private fun MarkdownLineInfo.shift(offset: Int, index: Int): MarkdownLineInfo =
        if (offset == 0 && index == 0) this
        else copy(start = start + offset, end = end + offset, lineIndex = lineIndex + index)

    private fun MarkdownSpan.shift(offset: Int, index: Int): MarkdownSpan =
        if (offset == 0 && index == 0) this
        else copy(start = start + offset, end = end + offset, lineIndex = lineIndex + index)

    override fun extractPreview(markdown: String): MarkdownPreview {
        val layout = analyze(markdown)
        if (markdown.isEmpty()) {
            return MarkdownPreview(
                visibleText = "",
                searchText = "",
                taskSummary = layout.taskSummary,
            )
        }

        val hiddenRanges = layout.spans
            .asSequence()
            .filter {
                it.kind == MarkdownSpanKind.BLOCK_PREFIX ||
                    it.kind == MarkdownSpanKind.CHECKBOX_TOKEN ||
                    it.kind == MarkdownSpanKind.SYNTAX_DELIMITER
            }
            .sortedBy { it.start }
            .toList()

        val sb = StringBuilder(markdown.length)
        var cursor = 0
        for (span in hiddenRanges) {
            if (span.start > cursor) {
                sb.append(markdown, cursor, span.start)
            }
            if (span.end > cursor) {
                cursor = span.end
            }
        }
        if (cursor < markdown.length) {
            sb.append(markdown, cursor, markdown.length)
        }

        val visible = sb.toString()
        return MarkdownPreview(
            visibleText = visible,
            searchText = visible,
            taskSummary = layout.taskSummary,
        )
    }

    override fun activeFormattingAt(
        markdown: String,
        selection: TextSelectionRange,
        layout: MarkdownDocumentLayout,
    ): ActiveFormattingState {
        val coerced = selection.coerceIn(markdown.length)
        val line = findLineAt(layout.lines, coerced.min)

        val spans = layout.spans.subList(
            firstSpanOnOrAfter(layout.spans, line.lineIndex),
            firstSpanOnOrAfter(layout.spans, line.lineIndex + 1),
        )
        val isBold = isInlineStyleActive(markdown, spans, coerced, MarkdownInlineStyle.BOLD)
        val isItalic = isInlineStyleActive(markdown, spans, coerced, MarkdownInlineStyle.ITALIC)
        val isStrike = isInlineStyleActive(markdown, spans, coerced, MarkdownInlineStyle.STRIKETHROUGH)
        val isCode = isInlineStyleActive(markdown, spans, coerced, MarkdownInlineStyle.INLINE_CODE)

        return ActiveFormattingState(
            blockType = line.blockType,
            isBold = isBold,
            isItalic = isItalic,
            isStrikethrough = isStrike,
            isInlineCode = isCode,
        )
    }

    override fun toggleInlineStyle(
        markdown: String,
        selection: TextSelectionRange,
        style: MarkdownInlineStyle,
    ): MarkdownEditResult {
        val coerced = selection.coerceIn(markdown.length)
        val selMin = coerced.min
        val selMax = coerced.max
        val delimiter = style.delimiter
        val dLen = delimiter.length

        if (selMin == selMax) {
            if (isInsideEmptyDelimiterPair(markdown, selMin, style)) {
                val updated = markdown.removeRange(selMin - dLen, selMin + dLen)
                val newCursor = selMin - dLen
                return MarkdownEditResult(
                    text = updated,
                    selection = TextSelectionRange(newCursor, newCursor),
                    insertedEmptyTokenRange = null,
                )
            }
            val inserted = delimiter + delimiter
            val updated = buildString(markdown.length + inserted.length) {
                append(markdown, 0, selMin)
                append(inserted)
                append(markdown, selMin, markdown.length)
            }
            val newCursor = selMin + dLen
            return MarkdownEditResult(
                text = updated,
                selection = TextSelectionRange(newCursor, newCursor),
                insertedEmptyTokenRange = selMin until (selMin + inserted.length),
            )
        }

        // 1. Already wrapped immediately outside the selection?
        if (isWrappedOutside(markdown, selMin, selMax, style)) {
            val updated = buildString(markdown.length - 2 * dLen) {
                append(markdown, 0, selMin - dLen)
                append(markdown, selMin, selMax)
                append(markdown, selMax + dLen, markdown.length)
            }
            return MarkdownEditResult(
                text = updated,
                selection = TextSelectionRange(selMin - dLen, selMax - dLen),
            )
        }

        // 2. Already wrapped inside the selection (selection includes delimiters)?
        if (isWrappedInside(markdown, selMin, selMax, style)) {
            val updated = buildString(markdown.length - 2 * dLen) {
                append(markdown, 0, selMin)
                append(markdown, selMin + dLen, selMax - dLen)
                append(markdown, selMax, markdown.length)
            }
            return MarkdownEditResult(
                text = updated,
                selection = TextSelectionRange(selMin, selMax - 2 * dLen),
            )
        }

        // 3. Wrap selection (trim outer spaces when there is non-blank content so formatting renders cleanly)
        var wrapStart = selMin
        var wrapEnd = selMax
        if (style != MarkdownInlineStyle.INLINE_CODE) {
            while (wrapStart < wrapEnd && markdown[wrapStart] == ' ') wrapStart++
            while (wrapEnd > wrapStart && markdown[wrapEnd - 1] == ' ') wrapEnd--
            if (wrapStart == wrapEnd) {
                // Selection was only spaces; fall back to exact selection bounds
                wrapStart = selMin
                wrapEnd = selMax
            } else if (isWrappedOutside(markdown, wrapStart, wrapEnd, style)) {
                val updated = buildString(markdown.length - 2 * dLen) {
                    append(markdown, 0, wrapStart - dLen)
                    append(markdown, wrapStart, wrapEnd)
                    append(markdown, wrapEnd + dLen, markdown.length)
                }
                return MarkdownEditResult(
                    text = updated,
                    selection = TextSelectionRange(wrapStart - dLen, wrapEnd - dLen),
                )
            }
        }

        val updated = buildString(markdown.length + 2 * dLen) {
            append(markdown, 0, wrapStart)
            append(delimiter)
            append(markdown, wrapStart, wrapEnd)
            append(delimiter)
            append(markdown, wrapEnd, markdown.length)
        }
        return MarkdownEditResult(
            text = updated,
            selection = TextSelectionRange(wrapStart + dLen, wrapEnd + dLen),
        )
    }

    override fun setBlockType(
        markdown: String,
        selection: TextSelectionRange,
        targetType: MarkdownBlockType,
    ): MarkdownEditResult {
        val coerced = selection.coerceIn(markdown.length)
        val first = lineAt(markdown, coerced.min)
        val lastOffset = if (coerced.collapsed) coerced.max else coerced.max - 1
        val affected = buildList {
            var line = first
            while (true) {
                if (coerced.collapsed || markdown.substring(line.start, line.end).isNotBlank()) add(line)
                if (line.end >= lastOffset) break
                line = lineAt(markdown, line.end + 1)
            }
        }
        fun matches(line: MarkdownLineInfo): Boolean = line.blockType == targetType ||
            (targetType == MarkdownBlockType.CHECKLIST_UNCHECKED && line.isChecked == true)

        val remove = affected.all(::matches)
        var anchor = coerced.start
        var focus = coerced.end
        val updated = buildString(markdown.length) {
            var copied = 0
            for ((index, line) in affected.withIndex()) {
                val start = indentEnd(markdown, line.start, line.end)
                val end = maxOf(start, line.start + line.prefixLength)
                val prefix = when {
                    remove -> ""
                    targetType == MarkdownBlockType.ORDERED_LIST -> "${index + 1}. "
                    matches(line) -> markdown.substring(start, end)
                    else -> prefixForBlockType(targetType)
                }
                append(markdown, copied, start)
                val outputStart = length
                append(prefix)
                fun adjust(original: Int, mapped: Int): Int = when {
                    original < start -> mapped
                    original < end -> outputStart + prefix.length
                    else -> mapped + prefix.length - (end - start)
                }
                anchor = adjust(coerced.start, anchor)
                focus = adjust(coerced.end, focus)
                copied = end
            }
            append(markdown, copied, markdown.length)
        }
        return MarkdownEditResult(updated, TextSelectionRange(anchor, focus))
    }

    override fun toggleTaskCheckbox(
        markdown: String,
        lineIndex: Int,
    ): MarkdownEditResult {
        val lines = parseLines(markdown)
        val line = lines.getOrNull(lineIndex)
            ?: return MarkdownEditResult(markdown, TextSelectionRange(0, 0))

        val replacementChar = when (line.blockType) {
            MarkdownBlockType.CHECKLIST_UNCHECKED -> 'x'
            MarkdownBlockType.CHECKLIST_CHECKED -> ' '
            else -> return MarkdownEditResult(markdown, TextSelectionRange(line.start, line.start))
        }

        val markerPos = line.start + line.prefixLength - 3 // "- [ ] " -> index 3 is inside brackets
        if (markerPos >= markdown.length) {
            return MarkdownEditResult(markdown, TextSelectionRange(line.start, line.start))
        }

        val updated = buildString(markdown.length) {
            append(markdown, 0, markerPos)
            append(replacementChar)
            append(markdown, markerPos + 1, markdown.length)
        }

        return MarkdownEditResult(
            text = updated,
            selection = TextSelectionRange(line.end, line.end).coerceIn(updated.length),
        )
    }

    override fun handleEnter(
        markdown: String,
        selection: TextSelectionRange,
    ): MarkdownEditResult? {
        val coerced = selection.coerceIn(markdown.length)
        if (!coerced.collapsed) {
            val remaining = markdown.removeRange(coerced.min, coerced.max)
            return handleEnter(remaining, TextSelectionRange(coerced.min, coerced.min))
        }

        val cursor = coerced.start
        val line = lineAt(markdown, cursor)
        val indent = markdown.substring(line.start, indentEnd(markdown, line.start, line.end))
        val contentStart = line.start + line.prefixLength
        if (line.prefixLength == 0 || cursor < contentStart) return null

        val lineContent = markdown.substring(contentStart, line.end)
        val isEmptyItem = lineContent.isBlank()

        val isExitOnEmptyType = line.blockType == MarkdownBlockType.BULLET_LIST ||
            line.blockType == MarkdownBlockType.ORDERED_LIST ||
            line.blockType == MarkdownBlockType.CHECKLIST_UNCHECKED ||
            line.blockType == MarkdownBlockType.CHECKLIST_CHECKED ||
            line.blockType == MarkdownBlockType.QUOTE

        if (isEmptyItem && isExitOnEmptyType) {
            val updated = markdown.removeRange(line.start, line.end)
            return MarkdownEditResult(
                text = updated,
                selection = TextSelectionRange(line.start, line.start),
            )
        }

        val continuationPrefix = when (line.blockType) {
            MarkdownBlockType.BULLET_LIST -> markdown.substring(line.start, contentStart)
            MarkdownBlockType.ORDERED_LIST -> {
                val nextNumber = (line.orderedNumber ?: 1).toLong() + 1
                "$indent$nextNumber. "
            }
            MarkdownBlockType.CHECKLIST_UNCHECKED,
            MarkdownBlockType.CHECKLIST_CHECKED -> "$indent- [ ] "
            MarkdownBlockType.QUOTE -> "$indent> "
            else -> return null
        }

        val insertion = "\n$continuationPrefix"
        val updated = buildString(markdown.length + insertion.length) {
            append(markdown, 0, cursor)
            append(insertion)
            append(markdown, cursor, markdown.length)
        }
        val newCursor = cursor + insertion.length
        return MarkdownEditResult(
            text = updated,
            selection = TextSelectionRange(newCursor, newCursor),
        )
    }

    override fun handleBackspace(
        markdown: String,
        selection: TextSelectionRange,
    ): MarkdownEditResult? {
        val coerced = selection.coerceIn(markdown.length)
        if (!coerced.collapsed) return null

        val cursor = coerced.start
        val line = lineAt(markdown, cursor)

        if (line.prefixLength > 0 && cursor == line.start + line.prefixLength) {
            val updated = markdown.removeRange(line.start, cursor)
            return MarkdownEditResult(
                text = updated,
                selection = TextSelectionRange(line.start, line.start),
            )
        }
        return null
    }

    override fun removeUnusedEmptyTokens(
        markdown: String,
        emptyTokenRanges: List<IntRange>,
    ): String {
        if (markdown.isEmpty() || emptyTokenRanges.isEmpty()) return markdown

        val validSorted = emptyTokenRanges
            .asSequence()
            .filter { !it.isEmpty() && it.first >= 0 && it.last < markdown.length }
            .distinct()
            .sortedByDescending { it.first }
            .toList()

        if (validSorted.isEmpty()) return markdown

        val sb = StringBuilder(markdown)
        var lastRemovedStart = Int.MAX_VALUE
        for (range in validSorted) {
            if (range.last >= lastRemovedStart) continue
            if (range.last >= sb.length) continue
            val slice = sb.substring(range.first, range.last + 1)
            if (slice in EMPTY_TOKEN_PAIRS) {
                sb.delete(range.first, range.last + 1)
                lastRemovedStart = range.first
            }
        }
        return sb.toString()
    }

    private fun parseLines(markdown: String): List<MarkdownLineInfo> {
        val result = ArrayList<MarkdownLineInfo>()
        var lineIndex = 0
        var lineStart = 0
        val length = markdown.length

        while (true) {
            val newlineIdx = markdown.indexOf('\n', lineStart)
            val lineEnd = if (newlineIdx == -1) length else newlineIdx
            result.add(parseLineInfo(markdown, lineIndex, lineStart, lineEnd))
            if (newlineIdx == -1) break
            lineIndex++
            lineStart = newlineIdx + 1
        }
        return result
    }

    private fun lineAt(markdown: String, offset: Int): MarkdownLineInfo {
        val start = markdown.lastIndexOf('\n', offset - 1) + 1
        val newline = markdown.indexOf('\n', offset)
        return parseLineInfo(markdown, 0, start, if (newline < 0) markdown.length else newline)
    }

    private fun indentEnd(markdown: String, start: Int, end: Int): Int {
        var index = start
        while (index < end && (markdown[index] == ' ' || markdown[index] == '\t')) index++
        return index
    }

    private fun parseLineInfo(
        markdown: String,
        lineIndex: Int,
        start: Int,
        end: Int,
    ): MarkdownLineInfo {
        val content = indentEnd(markdown, start, end)
        if (content > start) {
            val parsed = parseLineInfo(markdown, lineIndex, content, end)
            val prefix = if (parsed.prefixLength == 0) 0 else content - start + parsed.prefixLength
            return parsed.copy(start = start, prefixLength = prefix)
        }
        val len = end - start

        // Headings: "# ", "## ", "### "
        if (len >= 4 && markdown.regionMatches(start, "### ", 0, 4)) {
            return MarkdownLineInfo(lineIndex, start, end, MarkdownBlockType.HEADING_3, prefixLength = 4)
        }
        if (len >= 3 && markdown.regionMatches(start, "## ", 0, 3)) {
            return MarkdownLineInfo(lineIndex, start, end, MarkdownBlockType.HEADING_2, prefixLength = 3)
        }
        if (len >= 2 && markdown.regionMatches(start, "# ", 0, 2)) {
            return MarkdownLineInfo(lineIndex, start, end, MarkdownBlockType.HEADING_1, prefixLength = 2)
        }

        // Checklists take priority over bullets: "- [ ] ", "- [x] ", "- [X] "
        if (len >= 6 &&
            markdown[start] == '-' &&
            markdown[start + 1] == ' ' &&
            markdown[start + 2] == '[' &&
            markdown[start + 4] == ']' &&
            markdown[start + 5] == ' '
        ) {
            when (markdown[start + 3]) {
                ' ' -> return MarkdownLineInfo(
                    lineIndex = lineIndex,
                    start = start,
                    end = end,
                    blockType = MarkdownBlockType.CHECKLIST_UNCHECKED,
                    prefixLength = 6,
                    isChecked = false,
                )
                'x', 'X' -> return MarkdownLineInfo(
                    lineIndex = lineIndex,
                    start = start,
                    end = end,
                    blockType = MarkdownBlockType.CHECKLIST_CHECKED,
                    prefixLength = 6,
                    isChecked = true,
                )
            }
        }

        // Bullets: "- " or "* "
        if (len >= 2 && (markdown[start] == '-' || markdown[start] == '*') && markdown[start + 1] == ' ') {
            return MarkdownLineInfo(lineIndex, start, end, MarkdownBlockType.BULLET_LIST, prefixLength = 2)
        }

        // Ordered list: "\d+\. "
        if (len >= 3 && markdown[start] in '0'..'9') {
            var digitEnd = start
            while (digitEnd < end && markdown[digitEnd] in '0'..'9') {
                digitEnd++
            }
            if (digitEnd + 1 < end && markdown[digitEnd] == '.' && markdown[digitEnd + 1] == ' ') {
                val number = markdown.substring(start, digitEnd).toIntOrNull()
                if (number != null) {
                    return MarkdownLineInfo(
                        lineIndex = lineIndex,
                        start = start,
                        end = end,
                        blockType = MarkdownBlockType.ORDERED_LIST,
                        prefixLength = (digitEnd - start) + 2,
                        orderedNumber = number,
                    )
                }
            }
        }

        // Quote: "> "
        if (len >= 2 && markdown[start] == '>' && markdown[start + 1] == ' ') {
            return MarkdownLineInfo(lineIndex, start, end, MarkdownBlockType.QUOTE, prefixLength = 2)
        }

        return MarkdownLineInfo(lineIndex, start, end, MarkdownBlockType.PARAGRAPH, prefixLength = 0)
    }

    private fun parseInlineSpans(
        text: String,
        contentStart: Int,
        contentEnd: Int,
        lineIndex: Int,
        out: MutableList<MarkdownSpan>,
    ) {
        val len = contentEnd - contentStart
        if (len < 3) return // Minimum valid inline span is 3 chars, e.g. `a` or *a*

        val protectedCode = BooleanArray(len)
        val usedDelimiter = BooleanArray(len)

        fun isProtected(absIndex: Int): Boolean = protectedCode[absIndex - contentStart]
        fun isUsed(absIndex: Int): Boolean = usedDelimiter[absIndex - contentStart]
        fun markUsed(absStart: Int, absEnd: Int) {
            for (k in absStart until absEnd) {
                usedDelimiter[k - contentStart] = true
            }
        }

        // Pass 1: Inline code (`...`) - highest priority; content stays completely literal
        var i = contentStart
        while (i < contentEnd) {
            if (text[i] == '`' && !isEscaped(text, i, contentStart)) {
                val close = text.indexOf('`', i + 1)
                if (close != -1 && close < contentEnd && close > i + 1) {
                    for (k in i..close) {
                        protectedCode[k - contentStart] = true
                    }
                    markUsed(i, i + 1)
                    markUsed(close, close + 1)
                    out.add(MarkdownSpan(i, i + 1, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    out.add(MarkdownSpan(i + 1, close, MarkdownSpanKind.INLINE_CODE, lineIndex))
                    out.add(MarkdownSpan(close, close + 1, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    i = close + 1
                    continue
                }
            }
            i++
        }

        // Track enclosing formatting spans so lower-priority spans do not cross boundaries
        val enclosingRanges = ArrayList<IntRange>()

        fun crossesEnclosing(open: Int, close: Int): Boolean {
            for (range in enclosingRanges) {
                val openInside = open in range
                val closeInside = close in range
                if (openInside != closeInside) return true
            }
            return false
        }

        // Pass 2: Bold (**...**)
        i = contentStart
        while (i + 1 < contentEnd) {
            if (!isProtected(i) && !isUsed(i) &&
                !isProtected(i + 1) && !isUsed(i + 1) &&
                text[i] == '*' && text[i + 1] == '*' &&
                !isEscaped(text, i, contentStart) &&
                i + 2 < contentEnd && !text[i + 2].isWhitespace()
            ) {
                val close = findBoldCloser(text, i + 2, contentStart, contentEnd, protectedCode, usedDelimiter)
                if (close != -1 && close > i + 2) {
                    markUsed(i, i + 2)
                    markUsed(close, close + 2)
                    out.add(MarkdownSpan(i, i + 2, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    out.add(MarkdownSpan(i + 2, close, MarkdownSpanKind.BOLD, lineIndex))
                    out.add(MarkdownSpan(close, close + 2, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    enclosingRanges.add((i + 2) until close)
                    i = close + 2
                    continue
                }
            }
            i++
        }

        // Pass 3: Strikethrough (~~...~~)
        i = contentStart
        while (i + 1 < contentEnd) {
            if (!isProtected(i) && !isUsed(i) &&
                !isProtected(i + 1) && !isUsed(i + 1) &&
                text[i] == '~' && text[i + 1] == '~' &&
                !isEscaped(text, i, contentStart) &&
                i + 2 < contentEnd && !text[i + 2].isWhitespace()
            ) {
                var j = i + 3
                var close = -1
                while (j + 1 < contentEnd) {
                    if (!isProtected(j) && !isUsed(j) &&
                        !isProtected(j + 1) && !isUsed(j + 1) &&
                        text[j] == '~' && text[j + 1] == '~' &&
                        !isEscaped(text, j, contentStart) &&
                        !text[j - 1].isWhitespace() &&
                        !crossesEnclosing(i, j + 1)
                    ) {
                        close = j
                        break
                    }
                    j++
                }
                if (close != -1) {
                    markUsed(i, i + 2)
                    markUsed(close, close + 2)
                    out.add(MarkdownSpan(i, i + 2, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    out.add(MarkdownSpan(i + 2, close, MarkdownSpanKind.STRIKETHROUGH, lineIndex))
                    out.add(MarkdownSpan(close, close + 2, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    enclosingRanges.add((i + 2) until close)
                    i = close + 2
                    continue
                }
            }
            i++
        }

        // Pass 4: Italic (*...*)
        fun isSingleUnconsumedStar(idx: Int): Boolean {
            if (idx < contentStart || idx >= contentEnd) return false
            if (isProtected(idx) || isUsed(idx)) return false
            if (text[idx] != '*' || isEscaped(text, idx, contentStart)) return false
            val prevIsUnconsumedStar = idx - 1 >= contentStart &&
                !isProtected(idx - 1) && !isUsed(idx - 1) &&
                text[idx - 1] == '*' && !isEscaped(text, idx - 1, contentStart)
            val nextIsUnconsumedStar = idx + 1 < contentEnd &&
                !isProtected(idx + 1) && !isUsed(idx + 1) &&
                text[idx + 1] == '*'
            return !prevIsUnconsumedStar && !nextIsUnconsumedStar
        }

        i = contentStart
        while (i < contentEnd) {
            if (isSingleUnconsumedStar(i) &&
                i + 1 < contentEnd && !text[i + 1].isWhitespace()
            ) {
                var j = i + 2
                var close = -1
                while (j < contentEnd) {
                    if (isSingleUnconsumedStar(j) &&
                        !text[j - 1].isWhitespace() &&
                        !crossesEnclosing(i, j)
                    ) {
                        close = j
                        break
                    }
                    j++
                }
                if (close != -1) {
                    markUsed(i, i + 1)
                    markUsed(close, close + 1)
                    out.add(MarkdownSpan(i, i + 1, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    out.add(MarkdownSpan(i + 1, close, MarkdownSpanKind.ITALIC, lineIndex))
                    out.add(MarkdownSpan(close, close + 1, MarkdownSpanKind.SYNTAX_DELIMITER, lineIndex))
                    i = close + 1
                    continue
                }
            }
            i++
        }
    }

    private fun findBoldCloser(
        text: String,
        bodyStart: Int,
        contentStart: Int,
        contentEnd: Int,
        protectedCode: BooleanArray,
        usedDelimiter: BooleanArray,
    ): Int {
        var j = bodyStart + 1
        while (j + 1 < contentEnd) {
            val jRel = j - contentStart
            if (!protectedCode[jRel] && !usedDelimiter[jRel] &&
                !protectedCode[jRel + 1] && !usedDelimiter[jRel + 1] &&
                text[j] == '*' && text[j + 1] == '*' &&
                !isEscaped(text, j, contentStart) &&
                !text[j - 1].isWhitespace()
            ) {
                // Handle ***bold+italic*** or **bold *and italic*** cleanly:
                // if closing run has 3 stars and there is an unclosed single '*' inside, shift close by +1
                if (j + 2 < contentEnd &&
                    !protectedCode[jRel + 2] && !usedDelimiter[jRel + 2] &&
                    text[j + 2] == '*'
                ) {
                    val hasUnmatchedInnerStar = countSingleStars(text, bodyStart, j, contentStart, protectedCode) % 2 == 1
                    if (hasUnmatchedInnerStar && !text[j].isWhitespace()) {
                        return j + 1
                    }
                }
                return j
            }
            j++
        }
        return -1
    }

    private fun countSingleStars(
        text: String,
        start: Int,
        end: Int,
        contentStart: Int,
        protectedCode: BooleanArray,
    ): Int {
        var count = 0
        for (idx in start until end) {
            if (!protectedCode[idx - contentStart] && text[idx] == '*' && !isEscaped(text, idx, contentStart)) {
                count++
            }
        }
        return count
    }

    private fun isEscaped(text: String, index: Int, lineStart: Int): Boolean {
        var backslashes = 0
        var i = index - 1
        while (i >= lineStart && text[i] == '\\') {
            backslashes++
            i--
        }
        return backslashes % 2 == 1
    }

    private fun findLineAt(lines: List<MarkdownLineInfo>, offset: Int): MarkdownLineInfo {
        var low = 0
        var high = lines.lastIndex
        while (low < high) {
            val middle = low + (high - low) / 2
            if (lines[middle].end < offset) low = middle + 1 else high = middle
        }
        return lines[low]
    }

    private fun isInlineStyleActive(
        markdown: String,
        spans: List<MarkdownSpan>,
        selection: TextSelectionRange,
        style: MarkdownInlineStyle,
    ): Boolean {
        val kind = style.spanKind
        if (selection.collapsed) {
            val cursor = selection.start
            if (isInsideEmptyDelimiterPair(markdown, cursor, style)) return true
            return spans.any { it.kind == kind && cursor in it.start..it.end }
        }
        val min = selection.min
        val max = selection.max
        if (isWrappedOutside(markdown, min, max, style) || isWrappedInside(markdown, min, max, style)) {
            return true
        }
        return spans.any { it.kind == kind && it.start <= min && max <= it.end }
    }

    private fun isInsideEmptyDelimiterPair(
        markdown: String,
        cursor: Int,
        style: MarkdownInlineStyle,
    ): Boolean {
        val d = style.delimiter
        val dLen = d.length
        if (cursor < dLen || cursor + dLen > markdown.length) return false
        if (!markdown.regionMatches(cursor - dLen, d, 0, dLen)) return false
        if (!markdown.regionMatches(cursor, d, 0, dLen)) return false

        if (style == MarkdownInlineStyle.ITALIC) {
            val leftStars = countConsecutiveCharLeft(markdown, cursor, '*')
            val rightStars = countConsecutiveCharRight(markdown, cursor, '*')
            // Avoid mistaking empty bold (**|**) for empty italic (*|*)
            if (leftStars % 2 == 0 && rightStars % 2 == 0) return false
        }
        return true
    }

    private fun isWrappedOutside(
        markdown: String,
        selMin: Int,
        selMax: Int,
        style: MarkdownInlineStyle,
    ): Boolean {
        val d = style.delimiter
        val dLen = d.length
        if (selMin < dLen || selMax + dLen > markdown.length) return false
        if (!markdown.regionMatches(selMin - dLen, d, 0, dLen)) return false
        if (!markdown.regionMatches(selMax, d, 0, dLen)) return false

        return when (style) {
            MarkdownInlineStyle.ITALIC -> {
                val leftStars = countConsecutiveCharLeft(markdown, selMin, '*')
                val rightStars = countConsecutiveCharRight(markdown, selMax, '*')
                leftStars % 2 == 1 && rightStars % 2 == 1
            }
            MarkdownInlineStyle.BOLD -> {
                val leftStars = countConsecutiveCharLeft(markdown, selMin, '*')
                val rightStars = countConsecutiveCharRight(markdown, selMax, '*')
                leftStars >= 2 && rightStars >= 2
            }
            else -> true
        }
    }

    private fun isWrappedInside(
        markdown: String,
        selMin: Int,
        selMax: Int,
        style: MarkdownInlineStyle,
    ): Boolean {
        val d = style.delimiter
        val dLen = d.length
        if (selMax - selMin <= 2 * dLen) return false
        if (!markdown.regionMatches(selMin, d, 0, dLen)) return false
        if (!markdown.regionMatches(selMax - dLen, d, 0, dLen)) return false

        var maxStartBound = dLen
        var minEndBound = (selMax - selMin) - dLen
        when (style) {
            MarkdownInlineStyle.ITALIC -> {
                val leadingStars = countConsecutiveCharRight(markdown, selMin, '*')
                val trailingStars = countConsecutiveCharLeft(markdown, selMax, '*')
                if (leadingStars % 2 != 1 || trailingStars % 2 != 1) return false
                maxStartBound = leadingStars
                minEndBound = (selMax - selMin) - trailingStars
            }
            MarkdownInlineStyle.BOLD -> {
                val leadingStars = countConsecutiveCharRight(markdown, selMin, '*')
                val trailingStars = countConsecutiveCharLeft(markdown, selMax, '*')
                if (leadingStars < 2 || trailingStars < 2) return false
                maxStartBound = leadingStars
                minEndBound = (selMax - selMin) - trailingStars
            }
            else -> Unit
        }

        // Verify the selected slice actually parses as a single wrapping span of this style
        val slice = markdown.substring(selMin, selMax)
        val sliceLayout = analyze(slice)
        val expectedKind = style.spanKind
        return sliceLayout.spans.any { span ->
            span.kind == expectedKind &&
                span.start <= maxStartBound &&
                span.end >= minEndBound
        }
    }

    private fun countConsecutiveCharLeft(text: String, exclusiveEnd: Int, ch: Char): Int {
        var count = 0
        var i = exclusiveEnd - 1
        while (i >= 0 && text[i] == ch) {
            count++
            i--
        }
        return count
    }

    private fun countConsecutiveCharRight(text: String, inclusiveStart: Int, ch: Char): Int {
        var count = 0
        var i = inclusiveStart
        while (i < text.length && text[i] == ch) {
            count++
            i++
        }
        return count
    }

    private fun prefixForBlockType(type: MarkdownBlockType): String = when (type) {
        MarkdownBlockType.PARAGRAPH -> ""
        MarkdownBlockType.HEADING_1 -> "# "
        MarkdownBlockType.HEADING_2 -> "## "
        MarkdownBlockType.HEADING_3 -> "### "
        MarkdownBlockType.BULLET_LIST -> "- "
        MarkdownBlockType.ORDERED_LIST -> "1. "
        MarkdownBlockType.CHECKLIST_UNCHECKED -> "- [ ] "
        MarkdownBlockType.CHECKLIST_CHECKED -> "- [x] "
        MarkdownBlockType.QUOTE -> "> "
    }

    private val MarkdownInlineStyle.delimiter: String
        get() = when (this) {
            MarkdownInlineStyle.BOLD -> "**"
            MarkdownInlineStyle.ITALIC -> "*"
            MarkdownInlineStyle.STRIKETHROUGH -> "~~"
            MarkdownInlineStyle.INLINE_CODE -> "`"
        }

    private val MarkdownInlineStyle.spanKind: MarkdownSpanKind
        get() = when (this) {
            MarkdownInlineStyle.BOLD -> MarkdownSpanKind.BOLD
            MarkdownInlineStyle.ITALIC -> MarkdownSpanKind.ITALIC
            MarkdownInlineStyle.STRIKETHROUGH -> MarkdownSpanKind.STRIKETHROUGH
            MarkdownInlineStyle.INLINE_CODE -> MarkdownSpanKind.INLINE_CODE
        }

    companion object {
        private val EMPTY_TOKEN_PAIRS = setOf("****", "**", "~~~~", "``")
    }
}

// Line and span consumers see ordinary read-only lists with absolute offsets.
// Runs point directly to parsed arrays, never to a previous revision's run list.
private data class LayoutRun<T>(
    val source: List<T>,
    val start: Int,
    val end: Int,
    val offset: Int,
    val lineDelta: Int,
)

private class LayoutRuns<T>(
    val runs: List<LayoutRun<T>>,
    private val shift: (T, Int, Int) -> T,
) : AbstractList<T>(), RandomAccess {
    private val ends = IntArray(runs.size)
    override val size: Int

    init {
        var length = 0
        for ((index, run) in runs.withIndex()) {
            length += run.end - run.start
            ends[index] = length
        }
        size = length
    }

    override fun get(index: Int): T {
        if (index !in indices) throw IndexOutOfBoundsException(index.toString())
        val position = ends.binarySearch(index + 1)
        val runIndex = if (position >= 0) position else -position - 1
        val run = runs[runIndex]
        val value = run.source[run.end - (ends[runIndex] - index)]
        return if (run.offset == 0 && run.lineDelta == 0) value else shift(value, run.offset, run.lineDelta)
    }
}

private fun <T> spliceLayout(
    original: List<T>,
    from: Int,
    to: Int,
    replacement: List<T>,
    replacementOffset: Int,
    replacementLine: Int,
    suffixOffset: Int,
    suffixLineDelta: Int,
    shift: (T, Int, Int) -> T,
): List<T> {
    val result = ArrayList<LayoutRun<T>>()
    val oldRuns = if (original is LayoutRuns<T>) original.runs
        else listOf(LayoutRun(original, 0, original.size, 0, 0))

    fun appendSlice(start: Int, end: Int, offset: Int, lineDelta: Int) {
        if (start == end) return
        var position = 0
        for (run in oldRuns) {
            val next = position + run.end - run.start
            if (next > start && position < end) {
                result += LayoutRun(
                    run.source,
                    run.start + maxOf(0, start - position),
                    run.start + minOf(end, next) - position,
                    run.offset + offset,
                    run.lineDelta + lineDelta,
                )
            }
            position = next
            if (position >= end) break
        }
    }

    appendSlice(0, from, 0, 0)
    if (replacement.isNotEmpty()) {
        result += LayoutRun(replacement, 0, replacement.size, replacementOffset, replacementLine)
    }
    appendSlice(to, original.size, suffixOffset, suffixLineDelta)
    val view = LayoutRuns(result, shift)
    // Widely scattered edits may add two runs each. Repack occasionally to bound
    // lookup overhead and avoid retaining fragmented backing arrays indefinitely.
    if (result.size > 64) return view.toList()
    // A large deletion may leave a tiny slice retaining a whole old parser
    // array. Bound that retention even when there are only a few runs.
    val retained = java.util.IdentityHashMap<List<T>, Boolean>()
    var backingSize = 0L
    for (run in result) {
        if (retained.put(run.source, true) == null) backingSize += run.source.size
    }
    return if (backingSize > 4L * view.size + 256L) view.toList() else view
}
