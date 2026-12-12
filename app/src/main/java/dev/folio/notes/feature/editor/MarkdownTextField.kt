package dev.folio.notes.feature.editor

import dev.folio.notes.design.AppIcons
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.folio.notes.R
import dev.folio.notes.core.contracts.MarkdownEngine
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownDocumentLayout
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.MarkdownSpanKind
import dev.folio.notes.core.model.TextSelectionRange
import dev.folio.notes.feature.editor.domain.MarkdownTransformPlan
import kotlin.math.roundToInt

@Immutable
internal data class EditorTypographyScale(
    val titleSize: TextUnit,
    val titleLineHeight: TextUnit,
    val bodySize: TextUnit,
    val bodyLineHeight: TextUnit,
    val heading1Size: TextUnit,
    val heading2Size: TextUnit,
    val heading3Size: TextUnit,
    val inlineCodeSize: TextUnit,
)

internal fun editorTypographyScaleFor(textSize: EditorTextSize): EditorTypographyScale = when (textSize) {
    EditorTextSize.SMALL -> EditorTypographyScale(
        titleSize = 21.sp,
        titleLineHeight = 27.sp,
        bodySize = 14.sp,
        bodyLineHeight = 22.sp,
        heading1Size = 20.sp,
        heading2Size = 17.sp,
        heading3Size = 15.sp,
        inlineCodeSize = 13.sp,
    )
    EditorTextSize.NORMAL -> EditorTypographyScale(
        titleSize = 24.sp,
        titleLineHeight = 32.sp,
        bodySize = 16.sp,
        bodyLineHeight = 25.sp,
        heading1Size = 23.sp,
        heading2Size = 19.sp,
        heading3Size = 17.sp,
        inlineCodeSize = 14.sp,
    )
    EditorTextSize.LARGE -> EditorTypographyScale(
        titleSize = 28.sp,
        titleLineHeight = 36.sp,
        bodySize = 19.sp,
        bodyLineHeight = 29.sp,
        heading1Size = 27.sp,
        heading2Size = 23.sp,
        heading3Size = 20.sp,
        inlineCodeSize = 17.sp,
    )
}

@Immutable
internal data class MarkdownRenderStyleConfig(
    val heading1Style: SpanStyle,
    val heading2Style: SpanStyle,
    val heading3Style: SpanStyle,
    val boldStyle: SpanStyle,
    val italicStyle: SpanStyle,
    val strikethroughStyle: SpanStyle,
    val inlineCodeStyle: SpanStyle,
    val quoteTextStyle: SpanStyle,
    val checkedTaskStyle: SpanStyle,
    val dimmedSyntaxStyle: SpanStyle,
)

@OptIn(ExperimentalFoundationApi::class)
private class MarkdownInputTransformation(
    private val markdownEngine: MarkdownEngine,
    private val isComposingProvider: () -> Boolean,
    private val onDiscreteStructureEdit: () -> Unit,
) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        if (changes.changeCount != 1) return

        val newRange = changes.getRange(0)
        val oldRange = changes.getOriginalRange(0)
        val insertedLength = newRange.length
        val deletedLength = oldRange.length

        // Multi-char or multi-line paste: preserve pasted text verbatim without Enter continuation
        if (insertedLength > 1) {
            onDiscreteStructureEdit()
            return
        }

        if (insertedLength == 1 && charAt(newRange.start) == '\n') {
            val result = markdownEngine.handleEnter(
                markdown = originalText.toString(),
                selection = TextSelectionRange(oldRange.start, oldRange.end),
            ) ?: return
            replace(0, length, result.text)
            selection = TextRange(result.selection.start, result.selection.end)
            onDiscreteStructureEdit()
            return
        }

        // The provider exposes the composition *before* the edit. A newline
        // commits that word; only destructive prefix deletion needs the guard.
        if (isComposingProvider()) return
        if (insertedLength == 0 && deletedLength == 1 &&
            originalSelection.collapsed && originalSelection.start == oldRange.end
        ) {
            val result = markdownEngine.handleBackspace(
                markdown = originalText.toString(),
                selection = TextSelectionRange(oldRange.end, oldRange.end),
            ) ?: return
            replace(0, length, result.text)
            selection = TextRange(result.selection.start, result.selection.end)
            onDiscreteStructureEdit()
        }
    }
}

private class RenderedMarkdown(
    val text: String,
    val model: MarkdownDocumentLayout,
    val layout: MarkdownDocumentLayout,
    val requestedLines: IntRange,
    val cursor: Int?,
    val plan: MarkdownTransformPlan,
)

/** Both Compose output and the tappable overlays consume this exact projection. */
private class MarkdownProjection(private val engine: MarkdownEngine) {
    private var previous: RenderedMarkdown? = null

    fun render(
        text: String,
        source: String,
        model: MarkdownDocumentLayout,
        requestedLines: IntRange,
        cursor: Int?,
    ): RenderedMarkdown {
        val cached = previous
        val sameText = cached != null && cached.model === model && cached.text == text
        if (cached != null && sameText && cached.requestedLines == requestedLines && cached.cursor == cursor) {
            return cached
        }
        val layout = when {
            cached != null && sameText -> cached.layout
            source == text -> model
            else -> engine.analyzeEdit(source, model, text)
        }
        val active = cursor?.let { MarkdownTransformPlan.sourceLineAt(layout, it) }
        val plan = MarkdownTransformPlan.build(text, layout, active, cursor, requestedLines)
        return RenderedMarkdown(text, model, layout, requestedLines, cursor, plan).also { previous = it }
    }
}

private class MarkdownOutputTransformation(
    private val projectionFor: (String) -> RenderedMarkdown,
    private val styleConfig: MarkdownRenderStyleConfig,
) : OutputTransformation {
    var applied: RenderedMarkdown? = null
        private set

    override fun TextFieldBuffer.transformOutput() {
        val projection = projectionFor(toString())
        applied = projection
        if (length == 0) return
        val layout = projection.layout
        val plan = projection.plan
        val activeLineIndex = plan.activeLineIndex

        // Apply visual replacements from right to left so earlier offsets remain exact
        for (idx in plan.replacements.lastIndex downTo 0) {
            val rep = plan.replacements[idx]
            if (rep.origStart >= 0 && rep.origEnd <= length && rep.origStart <= rep.origEnd) {
                replace(rep.origStart, rep.origEnd, rep.replacement)
            }
        }

        val currentLen = length
        fun applySpan(origStart: Int, origEnd: Int, style: SpanStyle) {
            val start = plan.mapOriginalToTransformed(origStart).coerceIn(0, currentLen)
            val end = plan.mapOriginalToTransformed(origEnd).coerceIn(0, currentLen)
            if (start < end) {
                addStyle(style, start, end)
            }
        }

        for (index in plan.lineIndices) {
            val line = layout.lines[index]
            if (line.blockType == MarkdownBlockType.CHECKLIST_CHECKED) {
                val contentStart = line.start + line.prefixLength
                if (contentStart < line.end) {
                    applySpan(contentStart, line.end, styleConfig.checkedTaskStyle)
                }
            }
        }

        for (index in plan.spanIndices) {
            val span = layout.spans[index]
            val style = when (span.kind) {
                MarkdownSpanKind.HEADING_1 -> styleConfig.heading1Style
                MarkdownSpanKind.HEADING_2 -> styleConfig.heading2Style
                MarkdownSpanKind.HEADING_3 -> styleConfig.heading3Style
                MarkdownSpanKind.BOLD -> styleConfig.boldStyle
                MarkdownSpanKind.ITALIC -> styleConfig.italicStyle
                MarkdownSpanKind.STRIKETHROUGH -> styleConfig.strikethroughStyle
                MarkdownSpanKind.INLINE_CODE -> styleConfig.inlineCodeStyle
                MarkdownSpanKind.QUOTE_TEXT -> styleConfig.quoteTextStyle
                MarkdownSpanKind.BLOCK_PREFIX,
                MarkdownSpanKind.SYNTAX_DELIMITER,
                MarkdownSpanKind.CHECKBOX_TOKEN -> {
                    if (activeLineIndex != null && span.lineIndex == activeLineIndex) {
                        styleConfig.dimmedSyntaxStyle
                    } else {
                        null
                    }
                }
            }
            if (style != null) {
                applySpan(span.start, span.end, style)
            }
        }
    }
}

private class MarkdownMeasurement(val result: TextLayoutResult, val projection: RenderedMarkdown)

@Composable
fun MarkdownTextField(
    state: TextFieldState,
    documentSource: String,
    documentLayout: MarkdownDocumentLayout,
    markdownEngine: MarkdownEngine,
    editorTextSize: EditorTextSize,
    isReadOnly: Boolean,
    isFocused: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onDiscreteStructureEdit: () -> Unit,
    onToggleCheckbox: (lineIndex: Int) -> Unit,
    onToggleInlineStyle: (MarkdownInlineStyle) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTextLayoutChanged: (TextLayoutResult?, MarkdownTransformPlan) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typographyScale = remember(editorTextSize) { editorTypographyScaleFor(editorTextSize) }
    val density = LocalDensity.current

    val styleConfig = remember(colorScheme, typographyScale) {
        MarkdownRenderStyleConfig(
            heading1Style = SpanStyle(
                fontSize = typographyScale.heading1Size,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
            ),
            heading2Style = SpanStyle(
                fontSize = typographyScale.heading2Size,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
            ),
            heading3Style = SpanStyle(
                fontSize = typographyScale.heading3Size,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
            ),
            boldStyle = SpanStyle(fontWeight = FontWeight.Bold),
            italicStyle = SpanStyle(fontStyle = FontStyle.Italic),
            strikethroughStyle = SpanStyle(textDecoration = TextDecoration.LineThrough),
            inlineCodeStyle = SpanStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = typographyScale.inlineCodeSize,
                background = colorScheme.surfaceContainerHighest,
                color = colorScheme.onSurfaceVariant,
            ),
            quoteTextStyle = SpanStyle(
                fontStyle = FontStyle.Italic,
                color = colorScheme.onSurfaceVariant,
            ),
            checkedTaskStyle = SpanStyle(
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                textDecoration = TextDecoration.LineThrough,
            ),
            dimmedSyntaxStyle = SpanStyle(
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                fontWeight = FontWeight.Normal,
                fontStyle = FontStyle.Normal,
            ),
        )
    }

    val bodyTextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = typographyScale.bodySize,
        lineHeight = typographyScale.bodyLineHeight,
        color = colorScheme.onSurface,
    )

    val inputTransformation = remember(markdownEngine, state, onDiscreteStructureEdit) {
        MarkdownInputTransformation(
            markdownEngine = markdownEngine,
            isComposingProvider = { state.composition != null },
            onDiscreteStructureEdit = onDiscreteStructureEdit,
        )
    }

    // Keep the input session stable as the ViewModel publishes each new revision.
    val latestSource by rememberUpdatedState(documentSource)
    var latestLayout by remember { mutableStateOf(documentLayout, referentialEqualityPolicy()) }
    latestLayout = documentLayout
    val projection = remember(markdownEngine) { MarkdownProjection(markdownEngine) }
    // Start with one screen of styling before the first layout knows its clip.
    var window by remember(state) { mutableStateOf(0..23) }
    val render: (String) -> RenderedMarkdown = remember(state, projection, isFocused, isReadOnly) {
        { raw ->
            val caret = if (isFocused && !isReadOnly) state.selection.min.coerceIn(0, raw.length) else null
            projection.render(raw, latestSource, latestLayout, window, caret)
        }
    }
    val outputTransformation = remember(render, styleConfig) { MarkdownOutputTransformation(render, styleConfig) }
    var measurement by remember(state) { mutableStateOf<MarkdownMeasurement?>(null, referentialEqualityPolicy()) }
    val textLayoutResult = measurement?.result
    val rendered = measurement?.projection ?: render(state.text.toString())
    val rawBody = rendered.text
    val transformPlan = rendered.plan
    val sourceLayout = rendered.layout
    val cursorOffset = rendered.cursor
    val activeLineIndex = transformPlan.activeLineIndex

    val quoteBarColor = colorScheme.primary.copy(alpha = 0.55f)
    val bodyContentDescription = stringResource(R.string.editor_body_content_description)
    val placeholderText = stringResource(R.string.editor_body_placeholder)

    // Keep the text field continuous while limiting decoration nodes to visible lines.
    var viewport by remember { mutableStateOf(IntRange.EMPTY) }
    val visibleLines by remember(measurement, rendered) {
        derivedStateOf {
            val layout = textLayoutResult
            val lines = sourceLayout.lines
            if (layout == null || viewport.isEmpty() || lines.isEmpty()) {
                IntRange.EMPTY
            } else {
                fun sourceLineAt(y: Int): Int {
                    val visualLine = layout.getLineForVerticalPosition(y.toFloat())
                    val offset = layout.getLineStart(visualLine)
                    return MarkdownTransformPlan.sourceLineAt(sourceLayout, transformPlan.mapTransformedToOriginal(offset))
                }
                val first = (sourceLineAt(viewport.first) - 1).coerceAtLeast(0)
                val last = (sourceLineAt(viewport.last) + 1).coerceAtMost(lines.lastIndex)
                first..last
            }
        }
    }

    if (!visibleLines.isEmpty()) {
        val desired = (visibleLines.first / 8 * 8 - 8).coerceAtLeast(0)..(visibleLines.last / 8 * 8 + 15)
        SideEffect { if (window != desired) window = desired }
    }

    val decoratedLines = maxOf(visibleLines.first, transformPlan.lineIndices.first)..
        minOf(visibleLines.last, transformPlan.lineIndices.last)

    Box(modifier = modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
        val clipped = coordinates.boundsInWindow()
        val origin = coordinates.localToWindow(Offset.Zero).y
        viewport = if (clipped.isEmpty) IntRange.EMPTY else {
            (clipped.top - origin).roundToInt()..(clipped.bottom - origin).roundToInt()
        }
    }) {
        BasicTextField(
            state = state,
            readOnly = isReadOnly,
            textStyle = bodyTextStyle,
            cursorBrush = SolidColor(colorScheme.primary),
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 12),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
            ),
            inputTransformation = if (isReadOnly) null else inputTransformation,
            outputTransformation = outputTransformation,
            onTextLayout = { getResult ->
                val result = getResult()
                val applied = outputTransformation.applied ?: rendered
                if (result == null) {
                    measurement = null
                    onTextLayoutChanged(null, applied.plan)
                } else if (result.layoutInput.text.length == applied.plan.transformedLength) {
                    val previous = measurement
                    // Compose can return a fresh, equal layout when only draw attributes change.
                    // Republishing it would trigger this callback again on the next recomposition.
                    if (previous?.result != result || previous.projection !== applied) {
                        measurement = MarkdownMeasurement(result, applied)
                        onTextLayoutChanged(result, applied.plan)
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState -> onFocusChanged(focusState.isFocused) }
                .semantics { contentDescription = bodyContentDescription }
                .testTag(EDITOR_BODY_FIELD_TAG)
                .onPreviewKeyEvent { event ->
                    if (isReadOnly || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (!event.isCtrlPressed || event.isAltPressed) return@onPreviewKeyEvent false
                    when {
                        event.key == Key.B && !event.isShiftPressed -> {
                            onToggleInlineStyle(MarkdownInlineStyle.BOLD)
                            true
                        }
                        event.key == Key.I && !event.isShiftPressed -> {
                            onToggleInlineStyle(MarkdownInlineStyle.ITALIC)
                            true
                        }
                        event.key == Key.Z && !event.isShiftPressed -> {
                            onUndo()
                            true
                        }
                        event.key == Key.Z && event.isShiftPressed -> {
                            onRedo()
                            true
                        }
                        else -> false
                    }
                }
                .drawBehind {
                    val layout = textLayoutResult ?: return@drawBehind
                    val textLen = layout.layoutInput.text.length
                    if (textLen == 0) return@drawBehind

                    val barWidthPx = 3.dp.toPx()
                    val insetPx = 3.dp.toPx()
                    val cornerPx = 2.dp.toPx()

                    for (index in decoratedLines) {
                        val line = sourceLayout.lines[index]
                        if (line.blockType != MarkdownBlockType.QUOTE) continue
                        val startOffset = transformPlan.mapOriginalToTransformed(line.start).coerceIn(0, textLen)
                        val endOffset = transformPlan.mapOriginalToTransformed(line.end).coerceIn(0, textLen)
                        val startVisualLine = layout.getLineForOffset(startOffset)
                        val endVisualLine = layout.getLineForOffset(endOffset)
                        val top = layout.getLineTop(startVisualLine) + insetPx
                        val bottom = layout.getLineBottom(endVisualLine) - insetPx
                        if (bottom > top) {
                            val barX = if (transformPlan.activeLineIndex == line.lineIndex) {
                                -8.dp.toPx()
                            } else {
                                1.dp.toPx()
                            }
                            drawRoundRect(
                                color = quoteBarColor,
                                topLeft = Offset(x = barX, y = top),
                                size = Size(width = barWidthPx, height = bottom - top),
                                cornerRadius = CornerRadius(cornerPx, cornerPx),
                            )
                        }
                    }
                },
            decorator = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = placeholderText,
                            style = bodyTextStyle.copy(
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            ),
                        )
                    }
                    innerTextField()
                }
            },
        )

        // Interactive accessible checkboxes overlaid on checklist lines using TextLayoutResult bounds
        val currentLayoutResult = textLayoutResult
        if (currentLayoutResult != null) {
            val layoutTextLen = currentLayoutResult.layoutInput.text.length
            val touchSizePx = with(density) { 48.dp.toPx() }
            val horizontalOffsetPx = with(density) { (-14).dp.toPx().roundToInt() }

            for (index in decoratedLines) {
                val line = sourceLayout.lines[index]
                val isChecklist = line.blockType == MarkdownBlockType.CHECKLIST_UNCHECKED ||
                    line.blockType == MarkdownBlockType.CHECKLIST_CHECKED
                if (!isChecklist) continue

                val cursorInsidePrefix = activeLineIndex == line.lineIndex &&
                    cursorOffset != null &&
                    cursorOffset >= line.start &&
                    cursorOffset < line.start + line.prefixLength
                if (cursorInsidePrefix) continue

                val mappedOffset = transformPlan.mapOriginalToTransformed(line.start + line.prefixLength - 6)
                    .coerceIn(0, layoutTextLen)
                val visualLine = currentLayoutResult.getLineForOffset(mappedOffset)
                val lineCenterY = (
                    currentLayoutResult.getLineTop(visualLine) +
                        currentLayoutResult.getLineBottom(visualLine)
                    ) / 2f
                val offsetY = (lineCenterY - touchSizePx / 2f).roundToInt()

                val isChecked = line.isChecked == true
                val rawTaskContent = if (line.start + line.prefixLength <= rawBody.length && line.end <= rawBody.length) {
                    markdownEngine.extractPreview(
                        rawBody.substring(line.start + line.prefixLength, line.end),
                    ).visibleText.trim()
                } else {
                    ""
                }

                val checkboxDescription = when {
                    isChecked && rawTaskContent.isNotEmpty() ->
                        stringResource(R.string.editor_checkbox_checked_with_text, rawTaskContent)
                    !isChecked && rawTaskContent.isNotEmpty() ->
                        stringResource(R.string.editor_checkbox_unchecked_with_text, rawTaskContent)
                    isChecked -> stringResource(R.string.editor_checkbox_checked_empty)
                    else -> stringResource(R.string.editor_checkbox_unchecked_empty)
                }

                InteractiveMarkdownCheckbox(
                    checked = isChecked,
                    enabled = !isReadOnly,
                    contentDescription = checkboxDescription,
                    onToggle = {
                        if (state.text.toString() == rawBody) onToggleCheckbox(line.lineIndex)
                    },
                    modifier = Modifier
                        .offset { IntOffset(x = horizontalOffsetPx, y = offsetY) }
                        .testTag("$EDITOR_CHECKBOX_TAG_PREFIX${line.lineIndex}"),
                )
            }
        }
    }
}

@Composable
private fun InteractiveMarkdownCheckbox(
    checked: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val boxBackground = if (checked) colorScheme.primary else Color.Transparent
    val boxBorder = if (checked) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.7f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .focusProperties { canFocus = false }
            .semantics { this.contentDescription = contentDescription }
            .triStateToggleable(
                state = if (checked) ToggleableState.On else ToggleableState.Off,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onToggle,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .clip(shape)
                .background(boxBackground)
                .border(width = 1.75.dp, color = boxBorder, shape = shape),
        ) {
            if (checked) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

const val EDITOR_TITLE_FIELD_TAG = "editor_title_field"
const val EDITOR_BODY_FIELD_TAG = "editor_body_field"
const val EDITOR_CHECKBOX_TAG_PREFIX = "editor_checkbox_"
