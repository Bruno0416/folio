package dev.folio.notes.design

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role

/**
 * Makes a shaped surface clickable so that its ripple, pressed state and visual bounds share one
 * geometry. `Surface(shape = ...)` clips only its own content; a `clickable` placed in the modifier
 * passed to it sits outside that clip and draws a rectangular ripple. Apply this modifier instead.
 *
 * Long presses use Compose's built-in long-press haptic, which Folio gates through its preference.
 * Do not use it on surfaces with a shadow: the clip would cut the shadow. Use `Surface(onClick)` there.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.shapedClickable(
    shape: Shape,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = clip(shape).combinedClickable(
    enabled = enabled,
    role = role,
    onClickLabel = onClickLabel,
    onLongClickLabel = onLongClickLabel,
    onLongClick = onLongClick,
    onClick = onClick,
)
