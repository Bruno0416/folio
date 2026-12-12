package dev.folio.notes.feature.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.folio.notes.feature.editor.domain.MarkdownTransformPlan
import kotlinx.coroutines.delay

/**
 * Draw complete visible paragraphs using the field's measured, styled text. The field remains
 * responsible for the full-document layout, editing, IME, hit testing, handles and semantics.
 */
@Composable
internal fun Modifier.viewportTextDrawing(
    state: TextFieldValue,
    visualText: String,
    measured: () -> TextLayoutResult?,
    plan: MarkdownTransformPlan,
    viewport: () -> IntRange,
    focused: Boolean,
    readOnly: Boolean,
    cursorColor: Color,
): Modifier {
    if ((measured()?.lineCount ?: 0) < 512 || state.composition != null || !state.selection.collapsed) return this
    var touching by remember { mutableStateOf(false) }
    val touchObserver = pointerInput(Unit) {
        try {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touching = true
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
                touching = false
            }
        } finally {
            touching = false
        }
    }
    // The text field draws its native magnifier and drag feedback throughout touch selection.
    if (touching) return touchObserver
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val blinkEnabled = LocalCursorBlinkEnabled.current
    val showCursor = focused && LocalWindowInfo.current.isWindowFocused && !readOnly
    var cursorVisible by remember { mutableStateOf(true) }
    LaunchedEffect(state.text, state.selection, showCursor, blinkEnabled) {
        cursorVisible = true
        if (showCursor && blinkEnabled) {
            while (true) {
                delay(500)
                cursorVisible = !cursorVisible
            }
        }
    }
    return touchObserver.drawWithCache {
        val clip = viewport()
        val layout = measured()
        if (layout == null || clip.isEmpty() || layout.layoutInput.text.text != visualText) {
            return@drawWithCache onDrawWithContent { drawContent() }
        }
        val input = layout.layoutInput
        val text = input.text
        val first = (layout.getLineForVerticalPosition(clip.first.toFloat()) - 2).coerceAtLeast(0)
        val last = (layout.getLineForVerticalPosition(clip.last.toFloat()) + 2).coerceAtMost(layout.lineCount - 1)
        val start = text.text.lastIndexOf('\n', layout.getLineStart(first) - 1) + 1
        val lastOffset = (layout.getLineEnd(last) - 1).coerceAtLeast(start)
        val nextBreak = text.text.indexOf('\n', lastOffset)
        val end = if (nextBreak < 0) text.length else nextBreak
        // Preserve contextual shaping and bidi resolution across wrapped lines. If one unbroken
        // paragraph covers the entire note, the field's existing layout is already the best fit.
        if (end <= start || end - start >= text.length / 2) {
            return@drawWithCache onDrawWithContent { drawContent() }
        }
        val slice = measurer.measure(
            text = text.subSequence(start, end),
            style = input.style,
            constraints = Constraints.fixedWidth(input.constraints.maxWidth),
            layoutDirection = input.layoutDirection,
            density = input.density,
            fontFamilyResolver = input.fontFamilyResolver,
        )
        val origin = layout.getLineBaseline(layout.getLineForOffset(start)) - slice.firstBaseline
        onDrawWithContent {
            drawText(slice, topLeft = Offset(0f, origin))
            if (showCursor && cursorVisible) {
                val offset = plan.mapOriginalToTransformed(state.selection.end)
                val rect = layout.getCursorRect(offset)
                val stroke = 2.dp.toPx()
                val x = rect.left.coerceIn(stroke / 2, (size.width - stroke / 2).coerceAtLeast(stroke / 2))
                drawLine(cursorColor, Offset(x, rect.top), Offset(x, rect.bottom), stroke)
            }
        }
    }
}
