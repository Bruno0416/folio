package dev.folio.notes.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.isReducedMotion
import io.github.bruno0416.motion.rememberMotionSpec
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Container style of a [FolioTextField]. */
internal enum class FolioTextFieldVariant { Filled, Outlined }

/*
 * Geometry follows the Morph Expressive defaults (morph_expressive
 * lib/components/text_fields/styles/morph_text_field_theme.dart:17-40) and the Prism Mobile port
 * (prism-mobile core/ui/components/PrismTextField.kt:125-165).
 */
private val ContainerMinHeight = 56.dp
private val VerticalPadding = 8.dp
private val HorizontalPadding = 16.dp
private val IconSlot = 48.dp // iconSize 24 + iconEdgePadding 12 on each side.
private val IconSize = 24.dp
private val IconTextPadding = 4.dp // iconTextGap 16 minus iconEdgePadding 12.
private val RestingRadius = 18.dp
private val FocusedRadius = 24.dp
private val OutlineWidth = 2.dp
private val NotchPadding = 4.dp
private val SupportingTopPadding = 4.dp
private val SupportingIconSize = 16.dp
private val FocusRingWidth = 3.dp
private val FocusRingGap = 2.dp
private const val DisabledContentAlpha = 0.38f
private const val DisabledOutlineAlpha = 0.12f
private const val DisabledContainerAlpha = 0.04f
private const val FocusedContainerTint = 0.08f
private const val SelectionAlpha = 0.4f

private const val ContainerId = "container"
private const val ContentId = "content"
private const val LabelId = "label"
private const val SupportingId = "supporting"

/**
 * Builds the platform text field for the shared decoration: the caller-facing overloads differ only
 * in their value type, so each passes its own [BasicTextField] call through this hook.
 */
private typealias FieldFactory = @Composable (
    modifier: Modifier,
    textStyle: TextStyle,
    cursorBrush: Brush,
    interactionSource: MutableInteractionSource,
    decorationBox: @Composable (innerTextField: @Composable () -> Unit) -> Unit,
) -> Unit

/**
 * Folio's Morph Expressive text field, built on [BasicTextField] with a custom decoration.
 *
 * The container corners morph from 18 dp at rest to 24 dp while focused with the Folio
 * [MotionPreset.Smooth] spatial spring (1400 / 0.9, the closest preset to Morph's `spatialFast` and
 * Prism's 1400 / 0.86). Colours use the same preset's effects tween. Under reduced motion every
 * geometry change (corners, label position, notch, clear button scale) snaps and colours keep only
 * the short reduced fade.
 *
 * [FolioTextFieldVariant.Outlined] draws a full rounded 2 dp outline whose colour moves from
 * `outline` to `primary` on focus (Morph and Prism keep the width at 2 dp in both states, so the
 * width does not change). The label floats onto the top edge, where the outline opens a notch that
 * grows from the label's centre; the notch is a difference clip, so the outline never deforms at any
 * radius. [FolioTextFieldVariant.Filled] uses a `surfaceContainerHighest` container without a bottom
 * indicator; focus morphs the corners and tints the container with 8 % primary (a Folio addition:
 * Morph has no focus tint). As in Morph, the filled label floats above the container into space
 * reserved from the first frame, so focus never moves neighbouring content.
 *
 * Keyboard focus also shows Morph's 3 dp ring with a 2 dp gap (secondary, or error) outside the
 * container. It is painted outside the layout bounds instead of reserving space, matching Morph's
 * `MorphFocusRing`; keep at least 5 dp between the field and any clipping parent. Touch focus relies
 * on the outline colour and corner morph instead, as in Prism.
 *
 * The label is the field's accessibility label (the visual copies are hidden from semantics), the
 * supporting text stays readable and becomes a polite live region with [isError], and [isError]
 * marks the field with `error(supportingText)`. The field has no container ripple. Give it a bounded
 * width.
 *
 * @param onClear when non-null, reserves a 48 dp end slot and shows an animated clear button there
 * whenever the field is enabled, editable and not empty. The slot stays reserved while the text is
 * empty so typing the first character never reflows the line.
 * @param clearContentDescription localized label for the clear button; pass one whenever [onClear] is set.
 * @param trailingContent end content after the clear slot; each action should measure at least 48 dp.
 */
@Composable
internal fun FolioTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    variant: FolioTextFieldVariant = FolioTextFieldVariant.Outlined,
    label: String? = null,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    clearContentDescription: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: MutableInteractionSource? = null,
) {
    FolioTextFieldScaffold(
        isEmpty = value.isEmpty(),
        modifier = modifier,
        variant = variant,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingContent = trailingContent,
        onClear = onClear,
        clearContentDescription = clearContentDescription,
        supportingText = supportingText,
        isError = isError,
        enabled = enabled,
        readOnly = readOnly,
        singleLine = singleLine,
        textStyle = textStyle,
        interactionSource = interactionSource,
    ) { fieldModifier, style, cursorBrush, source, decorationBox ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = fieldModifier,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            visualTransformation = visualTransformation,
            interactionSource = source,
            cursorBrush = cursorBrush,
            decorationBox = decorationBox,
        )
    }
}

/**
 * [TextFieldValue] variant of [FolioTextField] for callers that control selection or composition.
 * It shares the decoration, tokens and behaviour of the [String] overload.
 */
@Composable
internal fun FolioTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    variant: FolioTextFieldVariant = FolioTextFieldVariant.Outlined,
    label: String? = null,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    clearContentDescription: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: MutableInteractionSource? = null,
) {
    FolioTextFieldScaffold(
        isEmpty = value.text.isEmpty(),
        modifier = modifier,
        variant = variant,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingContent = trailingContent,
        onClear = onClear,
        clearContentDescription = clearContentDescription,
        supportingText = supportingText,
        isError = isError,
        enabled = enabled,
        readOnly = readOnly,
        singleLine = singleLine,
        textStyle = textStyle,
        interactionSource = interactionSource,
    ) { fieldModifier, style, cursorBrush, source, decorationBox ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = fieldModifier,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            visualTransformation = visualTransformation,
            interactionSource = source,
            cursorBrush = cursorBrush,
            decorationBox = decorationBox,
        )
    }
}

@Composable
private fun FolioTextFieldScaffold(
    isEmpty: Boolean,
    modifier: Modifier,
    variant: FolioTextFieldVariant,
    label: String?,
    placeholder: String?,
    leadingIcon: ImageVector?,
    trailingContent: (@Composable () -> Unit)?,
    onClear: (() -> Unit)?,
    clearContentDescription: String?,
    supportingText: String?,
    isError: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    singleLine: Boolean,
    textStyle: TextStyle,
    interactionSource: MutableInteractionSource?,
    field: FieldFactory,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val keyboardFocus = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val outlined = variant == FolioTextFieldVariant.Outlined
    val colors = rememberFieldColors(outlined, focused, keyboardFocus, isError, enabled)

    val reduced = isReducedMotion()
    val motion = rememberMotionSpec(MotionPreset.Smooth)
    val geometrySpec: FiniteAnimationSpec<Float> = if (reduced) snap() else motion.spatial()
    val focusProgress = animateFloatAsState(
        targetValue = if (focused && enabled) 1f else 0f,
        animationSpec = geometrySpec,
        label = "Text field corners",
    )
    val labelProgress = animateFloatAsState(
        targetValue = if (focused || !isEmpty) 1f else 0f,
        animationSpec = geometrySpec,
        label = "Text field label",
    )
    val placeholderAlpha by animateFloatAsState(
        targetValue = if (isEmpty && (label == null || focused)) 1f else 0f,
        animationSpec = motion.effects(),
        label = "Text field placeholder",
    )

    val scheme = MaterialTheme.colorScheme
    val disabledContent = scheme.onSurface.copy(alpha = DisabledContentAlpha)
    val inputColor = textStyle.color.takeOrElse { if (enabled) scheme.onSurface else disabledContent }
    val fieldStyle = remember(textStyle, inputColor) { textStyle.copy(color = inputColor) }
    val accent = if (isError) scheme.error else scheme.primary
    val cursorBrush = remember(accent) { SolidColor(accent) }
    val selectionColors = remember(accent) {
        TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = SelectionAlpha))
    }
    val semanticsLabel = label ?: placeholder
    val errorMessage = supportingText ?: label.orEmpty()
    val fieldModifier = modifier.semantics {
        if (semanticsLabel != null) contentDescription = semanticsLabel
        if (isError) error(errorMessage)
    }

    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        field(fieldModifier, fieldStyle, cursorBrush, source) { innerTextField ->
            FieldDecoration(
                outlined = outlined,
                label = label,
                placeholder = placeholder,
                placeholderAlpha = { placeholderAlpha },
                leadingIcon = leadingIcon,
                trailingContent = trailingContent,
                showClear = onClear != null && enabled && !readOnly && !isEmpty,
                reserveClear = onClear != null && enabled && !readOnly,
                onClear = onClear ?: {},
                clearContentDescription = clearContentDescription,
                supportingText = supportingText,
                isError = isError,
                singleLine = singleLine,
                textStyle = fieldStyle,
                colors = colors,
                focusProgress = focusProgress,
                labelProgress = labelProgress,
                reduced = reduced,
                innerTextField = innerTextField,
            )
        }
    }
}

/** Animated colours of one field; [State] values are read during draw where possible. */
private class FieldColors(
    val container: State<Color>,
    val stroke: State<Color>,
    val label: State<Color>,
    val icon: Color,
    val trailing: Color,
    val supporting: State<Color>,
    val placeholder: Color,
    val ring: Color,
    val ringAlpha: State<Float>,
)

/**
 * Resolves colours as Morph does (morph_text_field_color_theme.dart:95-230): disabled content at 38 %,
 * disabled outline at 12 %, disabled filled container at 4 %, focus accent primary, error accent error,
 * keyboard focus ring secondary or error.
 */
@Composable
private fun rememberFieldColors(
    outlined: Boolean,
    focused: Boolean,
    keyboardFocus: Boolean,
    isError: Boolean,
    enabled: Boolean,
): FieldColors {
    val scheme = MaterialTheme.colorScheme
    val effects = rememberMotionSpec(MotionPreset.Smooth)
    val disabled = scheme.onSurface.copy(alpha = DisabledContentAlpha)
    val containerTarget = when {
        outlined -> Color.Transparent
        !enabled -> scheme.onSurface.copy(alpha = DisabledContainerAlpha)
        focused -> scheme.primary.copy(alpha = FocusedContainerTint).compositeOver(scheme.surfaceContainerHighest)
        else -> scheme.surfaceContainerHighest
    }
    val strokeTarget = when {
        !outlined -> Color.Transparent
        !enabled -> scheme.onSurface.copy(alpha = DisabledOutlineAlpha)
        isError -> scheme.error
        focused -> scheme.primary
        else -> scheme.outline
    }
    val labelTarget = when {
        !enabled -> disabled
        isError -> scheme.error
        focused -> if (outlined) scheme.primary else scheme.onSurface
        else -> scheme.onSurfaceVariant
    }
    val supportingTarget = when {
        !enabled -> disabled
        isError -> scheme.error
        else -> scheme.onSurfaceVariant
    }
    return FieldColors(
        container = animateColorAsState(containerTarget, effects.effects(), label = "Text field container"),
        stroke = animateColorAsState(strokeTarget, effects.effects(), label = "Text field outline"),
        label = animateColorAsState(labelTarget, effects.effects(), label = "Text field label colour"),
        icon = if (enabled) scheme.onSurfaceVariant else disabled,
        trailing = when {
            !enabled -> disabled
            isError -> scheme.error
            else -> scheme.onSurfaceVariant
        },
        supporting = animateColorAsState(supportingTarget, effects.effects(), label = "Text field support"),
        placeholder = if (enabled) scheme.onSurfaceVariant else disabled,
        ring = if (isError) scheme.error else scheme.secondary,
        ringAlpha = animateFloatAsState(
            targetValue = if (keyboardFocus && enabled) 1f else 0f,
            animationSpec = effects.effects(),
            label = "Text field focus ring",
        ),
    )
}

@Composable
private fun FieldDecoration(
    outlined: Boolean,
    label: String?,
    placeholder: String?,
    placeholderAlpha: () -> Float,
    leadingIcon: ImageVector?,
    trailingContent: (@Composable () -> Unit)?,
    showClear: Boolean,
    reserveClear: Boolean,
    onClear: () -> Unit,
    clearContentDescription: String?,
    supportingText: String?,
    isError: Boolean,
    singleLine: Boolean,
    textStyle: TextStyle,
    colors: FieldColors,
    focusProgress: State<Float>,
    labelProgress: State<Float>,
    reduced: Boolean,
    innerTextField: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val restingLabelStyle = MaterialTheme.typography.bodyLarge
    // Morph floats outlined labels in bodySmall and filled labels in bodyMedium + 1 sp
    // (morph_text_field_build.dart:7-20); the label is scaled rather than re-laid out each frame.
    val floatingFontSize = if (outlined) {
        MaterialTheme.typography.bodySmall.fontSize
    } else {
        MaterialTheme.typography.bodyMedium.fontSize.plusOne()
    }
    val floatScale = labelScale(floatingFontSize, restingLabelStyle.fontSize)
    val labelWidth = remember { mutableIntStateOf(0) }
    val restStart = if (leadingIcon != null) IconSlot + IconTextPadding else HorizontalPadding
    val hasTrailing = reserveClear || trailingContent != null

    val px = remember(density) {
        with(density) {
            DecorationPx(
                restingRadius = RestingRadius.toPx(),
                focusedRadius = FocusedRadius.toPx(),
                notchPadding = NotchPadding.toPx(),
                ringGap = FocusRingGap.toPx(),
                ringWidth = FocusRingWidth.toPx(),
                minHeight = ContainerMinHeight.toPx(),
                floatGap = SupportingTopPadding.toPx(),
                outline = Stroke(OutlineWidth.toPx()),
                ring = Stroke(FocusRingWidth.toPx()),
            )
        }
    }
    val restStartPx = with(density) { restStart.toPx() }

    Layout(
        content = {
            Spacer(
                Modifier
                    .layoutId(ContainerId)
                    .drawBehind {
                        val radius = lerp(px.restingRadius, px.focusedRadius, focusProgress.value.coerceIn(0f, 1f))
                        drawRoundRect(colors.container.value, cornerRadius = CornerRadius(radius))
                        val ringAlpha = colors.ringAlpha.value
                        if (ringAlpha > 0f) {
                            // Painted outside the bounds; nothing in the decoration clips it.
                            val inset = px.ringGap + px.ringWidth / 2f
                            drawRoundRect(
                                color = colors.ring,
                                topLeft = Offset(-inset, -inset),
                                size = Size(size.width + inset * 2f, size.height + inset * 2f),
                                cornerRadius = CornerRadius(radius + inset),
                                alpha = ringAlpha,
                                style = px.ring,
                            )
                        }
                        if (!outlined) return@drawBehind
                        val stroke = px.outline.width
                        val half = stroke / 2f
                        val progress = labelProgress.value.coerceIn(0f, 1f)
                        val notchFull = labelWidth.intValue * floatScale + px.notchPadding * 2f
                        val notchWidth = if (label == null) 0f else notchFull * progress
                        val strokeColor = colors.stroke.value
                        if (notchWidth <= 0.5f) {
                            drawOutline(strokeColor, radius, px.outline)
                        } else {
                            val floatStart = max(restStartPx, radius + px.notchPadding + half)
                            val labelStart = lerp(restStartPx, floatStart, progress)
                            val start = labelStart - px.notchPadding + (notchFull - notchWidth) / 2f
                            val left = if (rtl) size.width - start - notchWidth else start
                            clipRect(
                                left = left,
                                top = -stroke - 2f,
                                right = left + notchWidth,
                                bottom = stroke + 2f,
                                clipOp = ClipOp.Difference,
                            ) { drawOutline(strokeColor, radius, px.outline) }
                        }
                    },
            )
            FieldContent(
                modifier = Modifier.layoutId(ContentId),
                placeholder = placeholder,
                placeholderAlpha = placeholderAlpha,
                leadingIcon = leadingIcon,
                trailingContent = trailingContent,
                showClear = showClear,
                reserveClear = reserveClear,
                onClear = onClear,
                clearContentDescription = clearContentDescription,
                hasTrailing = hasTrailing,
                singleLine = singleLine,
                textStyle = textStyle,
                colors = colors,
                reduced = reduced,
                innerTextField = innerTextField,
            )
            if (label != null) {
                Text(
                    text = label,
                    modifier = Modifier.layoutId(LabelId).clearAndSetSemantics { },
                    color = colors.label.value,
                    style = restingLabelStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (supportingText != null) {
                SupportingRow(supportingText, isError, colors, Modifier.layoutId(SupportingId))
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val content = measurables.first { it.layoutId == ContentId }.measure(loose)
        val width = content.width
        val labelPlaceable = measurables.firstOrNull { it.layoutId == LabelId }?.measure(
            Constraints(maxWidth = (width - restStartPx - HorizontalPadding.roundToPx()).roundToInt().coerceAtLeast(0)),
        )
        if (labelPlaceable != null) labelWidth.intValue = labelPlaceable.width
        val floatHeight = (labelPlaceable?.height ?: 0) * floatScale
        // Space for the floating label is reserved from the first frame (Morph build.dart:46-75).
        val inset = when {
            labelPlaceable == null -> 0
            outlined -> ceil(floatHeight / 2f).toInt()
            else -> ceil(floatHeight + px.floatGap).toInt()
        }
        val container = measurables.first { it.layoutId == ContainerId }
            .measure(Constraints.fixed(width, content.height))
        val supporting = measurables.firstOrNull { it.layoutId == SupportingId }
            ?.measure(Constraints(minWidth = width, maxWidth = width))
        val height = constraints.constrainHeight(inset + content.height + (supporting?.height ?: 0))
        layout(width, height) {
            container.placeRelative(0, inset)
            content.placeRelative(0, inset)
            supporting?.placeRelative(0, inset + content.height)
            if (labelPlaceable != null) {
                val progress = labelProgress.value.coerceIn(0f, 1f)
                val radius = lerp(px.restingRadius, px.focusedRadius, focusProgress.value.coerceIn(0f, 1f))
                val floatStart = if (outlined) max(restStartPx, radius + px.notchPadding + px.outline.width / 2f) else 0f
                val restTop = inset + (px.minHeight - labelPlaceable.height) / 2f
                val x = lerp(restStartPx, floatStart, progress).roundToInt()
                // Both variants float to the top of the reserved band: centred on the outline, or above the container.
                val y = lerp(restTop, 0f, progress).roundToInt()
                val scale = lerp(1f, floatScale, progress)
                labelPlaceable.placeRelativeWithLayer(x, y) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
                }
            }
        }
    }
}

/** Pixel values and stroke objects resolved once per density, so drawing does not allocate. */
private class DecorationPx(
    val restingRadius: Float,
    val focusedRadius: Float,
    val notchPadding: Float,
    val ringGap: Float,
    val ringWidth: Float,
    val minHeight: Float,
    val floatGap: Float,
    val outline: Stroke,
    val ring: Stroke,
)

@Composable
private fun FieldContent(
    modifier: Modifier,
    placeholder: String?,
    placeholderAlpha: () -> Float,
    leadingIcon: ImageVector?,
    trailingContent: (@Composable () -> Unit)?,
    showClear: Boolean,
    reserveClear: Boolean,
    onClear: () -> Unit,
    clearContentDescription: String?,
    hasTrailing: Boolean,
    singleLine: Boolean,
    textStyle: TextStyle,
    colors: FieldColors,
    reduced: Boolean,
    innerTextField: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = ContainerMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(Modifier.size(IconSlot), contentAlignment = Alignment.Center) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(IconSize), tint = colors.icon)
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = if (leadingIcon != null) IconTextPadding else HorizontalPadding,
                    end = if (hasTrailing) IconTextPadding else HorizontalPadding,
                    top = VerticalPadding,
                    bottom = VerticalPadding,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (placeholder != null) {
                Text(
                    text = placeholder,
                    modifier = Modifier
                        .graphicsLayer { alpha = placeholderAlpha() }
                        .clearAndSetSemantics { },
                    style = textStyle,
                    color = colors.placeholder,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            innerTextField()
        }
        if (reserveClear) {
            Box(Modifier.size(IconSlot), contentAlignment = Alignment.Center) {
                ClearButton(showClear, onClear, clearContentDescription, colors.trailing, reduced)
            }
        }
        if (trailingContent != null) {
            CompositionLocalProvider(LocalContentColor provides colors.trailing, content = trailingContent)
        }
    }
}

@Composable
private fun ClearButton(
    visible: Boolean,
    onClear: () -> Unit,
    contentDescription: String?,
    tint: Color,
    reduced: Boolean,
) {
    val motion = rememberMotionSpec(MotionPreset.Smooth)
    val enter = if (reduced) {
        fadeIn(motion.effects())
    } else {
        fadeIn(motion.effects()) + scaleIn(motion.spatial(), initialScale = 0.6f)
    }
    val exit = if (reduced) {
        fadeOut(motion.effects())
    } else {
        fadeOut(motion.effects()) + scaleOut(motion.spatial(), targetScale = 0.6f)
    }
    AnimatedVisibility(visible = visible, enter = enter, exit = exit) {
        // IconButton clips its ripple to the circle and keeps a 48 dp touch target.
        IconButton(onClick = onClear, shape = CircleShape) {
            Icon(AppIcons.Close, contentDescription = contentDescription, tint = tint)
        }
    }
}

@Composable
private fun SupportingRow(text: String, isError: Boolean, colors: FieldColors, modifier: Modifier) {
    val color = colors.supporting.value
    Row(
        modifier = modifier
            .padding(start = HorizontalPadding, end = HorizontalPadding, top = SupportingTopPadding)
            .semantics { if (isError) liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // The error is never signalled by colour alone (Prism PrismTextField.kt:275).
        if (isError) {
            Icon(AppIcons.Warning, contentDescription = null, modifier = Modifier.size(SupportingIconSize), tint = color)
        }
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** Draws the outline inside the bounds so the stroke never changes layout (Morph container painter). */
private fun DrawScope.drawOutline(color: Color, radius: Float, stroke: Stroke) {
    val half = stroke.width / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(half, half),
        size = Size(size.width - stroke.width, size.height - stroke.width),
        cornerRadius = CornerRadius((radius - half).coerceAtLeast(0f)),
        style = stroke,
    )
}

private fun TextUnit.plusOne(): TextUnit = if (isSpecified) (value + 1f).sp else 15.sp

private fun labelScale(floating: TextUnit, resting: TextUnit): Float =
    if (floating.isSpecified && resting.isSpecified && resting.value > 0f) floating.value / resting.value else 0.75f
