package dev.folio.notes.feature.editor

import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.toggle
import androidx.compose.foundation.indication
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import io.github.bruno0416.motion.MotionPreset
import dev.folio.notes.design.rememberFolioMotion
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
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
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.requiredSize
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
    val titleStyle: SpanStyle,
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

private class RenderedMarkdown(
    val text: String,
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
        requestedLines: IntRange,
        cursor: Int?,
        published: () -> Pair<String, MarkdownDocumentLayout>,
    ): RenderedMarkdown {
        val cached = previous
        val sameText = cached != null && cached.text == text
        if (cached != null && sameText && cached.requestedLines == requestedLines && cached.cursor == cursor) {
            return cached
        }
        val layout = if (cached != null && sameText) {
            cached.layout
        } else {
            val (source, model) = published()
            when {
                source == text -> model
                cached != null -> engine.analyzeEdit(cached.text, cached.layout, text)
                else -> engine.analyzeEdit(source, model, text)
            }
        }
        val active = cursor?.let { MarkdownTransformPlan.sourceLineAt(layout, it) }
        val plan = MarkdownTransformPlan.build(text, layout, active, cursor, requestedLines)
        return RenderedMarkdown(text, layout, requestedLines, cursor, plan).also { previous = it }
    }
}

private fun RenderedMarkdown.visualText(styleConfig: MarkdownRenderStyleConfig): TransformedText {
    val activeLineIndex = plan.activeLineIndex
    val visual = if (plan.replacements.isEmpty()) text else {
        val buffer = CharArray(plan.transformedLength)
        var from = 0
        var to = 0
        for (edit in plan.replacements) {
            text.toCharArray(buffer, to, from, edit.origStart)
            to += edit.origStart - from
            edit.replacement.toCharArray(buffer, to)
            to += edit.replacement.length
            from = edit.origEnd
        }
        text.toCharArray(buffer, to, from, text.length)
        buffer.concatToString()
    }
    val styles = ArrayList<AnnotatedString.Range<SpanStyle>>()
    val currentLen = visual.length
    fun applySpan(origStart: Int, origEnd: Int, style: SpanStyle) {
        val start = plan.mapOriginalToTransformed(origStart).coerceIn(0, currentLen)
        val end = plan.mapOriginalToTransformed(origEnd).coerceIn(0, currentLen)
        if (start < end) {
            styles.add(AnnotatedString.Range(style, start, end))
        }
    }

    val firstLine = layout.lines.firstOrNull()
    if (firstLine?.blockType == MarkdownBlockType.PARAGRAPH) {
        applySpan(firstLine.start, firstLine.end, styleConfig.titleStyle)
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
    return TransformedText(AnnotatedString(visual, spanStyles = styles), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = plan.mapOriginalToTransformed(offset)
        override fun transformedToOriginal(offset: Int) = plan.mapTransformedToOriginal(offset)
    })
}

/**
 * A window-only visual reflow gives CoreTextField new styled text. Its resulting request to
 * center the unchanged caret would undo the user's scroll. Real caret moves are handled by
 * EditorScreen's requester outside this decoration, including accessibility and keyboard moves.
 */
private data object KeepReadingPosition : ModifierNodeElement<KeepReadingPositionNode>() {
    override fun androidx.compose.ui.platform.InspectorInfo.inspectableProperties() {
        name = "keepReadingPosition"
    }
    override fun create() = KeepReadingPositionNode()
    override fun update(node: KeepReadingPositionNode) = Unit
}

private class KeepReadingPositionNode : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) = Unit
}

@Composable
fun MarkdownTextField(
    state: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    documentSource: String,
    documentLayout: MarkdownDocumentLayout,
    markdownEngine: MarkdownEngine,
    editorTextSize: EditorTextSize,
    isReadOnly: Boolean,
    isFocused: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onToggleCheckbox: (lineIndex: Int) -> Unit,
    onToggleInlineStyle: (MarkdownInlineStyle) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTextLayoutChanged: (TextLayoutResult, MarkdownTransformPlan, String) -> Unit,
    modifier: Modifier = Modifier,
    managesCaretScroll: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typographyScale = remember(editorTextSize) { editorTypographyScaleFor(editorTextSize) }
    val density = LocalDensity.current

    val styleConfig = remember(colorScheme, typographyScale) {
        MarkdownRenderStyleConfig(
            titleStyle = SpanStyle(fontSize = typographyScale.titleSize, fontWeight = FontWeight.SemiBold),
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

    val projection = remember(markdownEngine) { MarkdownProjection(markdownEngine) }
    var window by remember { mutableStateOf(0..23) }
    val windowAtLastEdit = remember(state.text, state.selection, state.composition, isFocused) { window }
    val nativeRelocation = if (window == windowAtLastEdit) Modifier else KeepReadingPosition
    val caret = if (isFocused && !isReadOnly) state.selection.min else null
    val current = projection.render(state.text, window, caret) { documentSource to documentLayout }
    val transformed = remember(current, styleConfig) { current.visualText(styleConfig) }
    val transformation = remember(transformed) {
        VisualTransformation { input ->
            if (input.text == current.text) transformed else {
                projection.render(input.text, window, caret?.coerceIn(0, input.length)) {
                    current.text to current.layout
                }.visualText(styleConfig)
            }
        }
    }
    var measured by remember { mutableStateOf<TextLayoutResult?>(null, referentialEqualityPolicy()) }
    val textLayoutResult = measured?.takeIf { it.layoutInput.text.text == transformed.text.text }
    val rawBody = current.text
    val transformPlan = current.plan
    val sourceLayout = current.layout
    val cursorOffset = current.cursor
    val activeLineIndex = transformPlan.activeLineIndex
    // Edits can produce identical displayed text with different hidden source offsets. In that
    // case Compose can reuse the layout, but the caret and hit targets need the new mapping.
    if (textLayoutResult != null) {
        SideEffect { onTextLayoutChanged(textLayoutResult, transformPlan, rawBody) }
    }

    val quoteBarColor = colorScheme.primary.copy(alpha = 0.55f)
    val bodyContentDescription = stringResource(R.string.editor_body_content_description)
    val placeholderText = stringResource(R.string.editor_body_placeholder)

    // Keep the text field continuous while limiting decoration nodes to visible lines.
    var viewport by remember { mutableStateOf(IntRange.EMPTY) }
    val visibleLines by remember(textLayoutResult, current) {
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

    // Public EditorScreen scrolls to actual caret edits itself. Intercept native
    // relocation from both the focus node and text decoration when restyling a window.
    val scrollBoundary = if (managesCaretScroll) KeepReadingPosition else Modifier
    Box(modifier = modifier.then(scrollBoundary).fillMaxWidth().onGloballyPositioned { coordinates ->
        val clipped = coordinates.boundsInWindow()
        val origin = coordinates.localToWindow(Offset.Zero).y
        viewport = if (clipped.isEmpty) IntRange.EMPTY else {
            (clipped.top - origin).roundToInt()..(clipped.bottom - origin).roundToInt()
        }
    }) {
        BasicTextField(
            value = state,
            onValueChange = onValueChange,
            readOnly = isReadOnly,
            textStyle = bodyTextStyle,
            cursorBrush = SolidColor(colorScheme.primary),
            minLines = 12,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
            ),
            visualTransformation = transformation,
            onTextLayout = { result ->
                if (result != measured) measured = result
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
            decorationBox = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = placeholderText,
                            style = bodyTextStyle.copy(
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            ),
                        )
                    }
                    Box(
                        propagateMinConstraints = true,
                        modifier = Modifier.fillMaxWidth().then(nativeRelocation).viewportTextDrawing(
                            state, transformed.text.text, { measured }, transformPlan, { viewport },
                            isFocused, isReadOnly, colorScheme.primary,
                        ),
                    ) {
                        innerTextField()
                    }
                }
            },
        )

        // Interactive accessible checkboxes overlaid on checklist lines using TextLayoutResult bounds
        val currentLayoutResult = textLayoutResult
        if (currentLayoutResult != null) {
            val layoutTextLen = currentLayoutResult.layoutInput.text.length
            val touchSizePx = with(density) { 48.dp.toPx() }
            val minTouchHeightPx = with(density) { 24.dp.toPx() }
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
                val lineTop = currentLayoutResult.getLineTop(visualLine)
                val lineBottom = currentLayoutResult.getLineBottom(visualLine)
                val lineCenterY = (lineTop + lineBottom) / 2f
                // Targets keep 48 dp of width but never extend into the next or previous line, so a
                // press between two tasks cannot toggle the neighbour.
                // Below 24 dp line heights the band keeps the WCAG minimum and overlaps the
                // neighbouring lines slightly; at normal sizes it stays within its own line.
                val touchHeightPx = (lineBottom - lineTop).coerceIn(minTouchHeightPx, touchSizePx)
                val offsetY = (lineCenterY - touchSizePx / 2f).roundToInt()
                val touchHeight = with(density) { touchHeightPx.toDp() }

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
                    touchHeight = touchHeight,
                    checked = isChecked,
                    enabled = !isReadOnly,
                    contentDescription = checkboxDescription,
                    onToggle = {
                        if (state.text == rawBody) onToggleCheckbox(line.lineIndex)
                    },
                    tag = "$EDITOR_CHECKBOX_TAG_PREFIX${line.lineIndex}",
                    modifier = Modifier.offset { IntOffset(x = horizontalOffsetPx, y = offsetY) },
                )
            }
        }
    }
}

@Composable
private fun InteractiveMarkdownCheckbox(
    touchHeight: Dp,
    tag: String,
    checked: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    // Reduced motion: fill, border and check mark land in their final state at once.
    val motion = rememberFolioMotion(MotionPreset.Snappy)
    val boxBackground by animateColorAsState(
        if (checked) colorScheme.primary else colorScheme.primary.copy(alpha = 0f), motion.effects(), label = "Checkbox fill",
    )
    val boxBorder by animateColorAsState(
        if (checked) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.7f), motion.effects(), label = "Checkbox border",
    )

    val haptics = LocalFolioHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    // The 48 dp box positions the control; its toggleable area is the line-high band inside it.
    // Feedback is a rounded halo concentric with the 20 dp box (radius 6 dp + gap = halo radius),
    // limited to the line height plus a small margin so it never covers task text or neighbours.
    val halo = minOf(36.dp, touchHeight + 6.dp).coerceAtLeast(24.dp)
    val haloRadius = 6.dp + (halo - 20.dp) / 2
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(48.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = 48.dp, height = touchHeight)
                .testTag(tag)
                .focusProperties { canFocus = false }
                .semantics { this.contentDescription = contentDescription }
                .triStateToggleable(
                    state = if (checked) ToggleableState.On else ToggleableState.Off,
                    enabled = enabled,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        haptics.toggle(!checked)
                        onToggle()
                    },
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .requiredSize(halo)
                    .clip(RoundedCornerShape(haloRadius))
                    .indication(interactionSource, ripple()),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(shape)
                        .background(boxBackground)
                        .border(width = 1.75.dp, color = boxBorder, shape = shape),
                ) {
                    AnimatedVisibility(
                        visible = checked,
                        enter = motion.enter { fadeIn(motion.effects()) + scaleIn(motion.spatial(), initialScale = 0.6f) },
                        exit = motion.exit { fadeOut(motion.effects()) },
                    ) {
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
    }
}

const val EDITOR_BODY_FIELD_TAG = "editor_body_field"
const val EDITOR_CHECKBOX_TAG_PREFIX = "editor_checkbox_"
