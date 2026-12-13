package dev.folio.notes.design

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.bruno0416.motion.MotionNavigation
import io.github.bruno0416.motion.MotionPreset
import io.github.bruno0416.motion.MotionSpec
import io.github.bruno0416.motion.rememberMotionSpec

/** Motion policy resolved from Folio's preference and Android's animator scale. */
@Immutable
enum class MotionMode {
    Expressive,
    Reduced,
    Disabled,
    ;

    /** True when decorative motion must be skipped and state changes applied in place. */
    val reduced: Boolean get() = this != Expressive

    companion object {
        fun resolve(userReduceMotion: Boolean, animatorDurationScale: Float): MotionMode = when {
            animatorDurationScale == 0f -> Disabled
            userReduceMotion -> Reduced
            else -> Expressive
        }
    }
}

val LocalMotionMode = staticCompositionLocalOf { MotionMode.Expressive }

/**
 * Duration of the only fade kept under reduced motion. Material uses the fast effects spec for
 * ripples and state layers; snapping it would hide the press feedback of a quick tap, so it stays a
 * short opacity change without movement or scale.
 */
const val ReducedFeedbackFadeMillis = 100

/**
 * Material motion scheme for the reduced modes. Sheets, the drawer, menus, switches, radio buttons,
 * checkboxes and list items read their animation specs from the theme, so this scheme makes their
 * movement land in its final state on the next frame. Only [fastEffectsSpec] keeps a short fade.
 */
internal object ReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = tween(ReducedFeedbackFadeMillis, easing = LinearEasing)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * Material motion scheme in which every spec, including the feedback fade, lands at once. Material
 * also drives some movement with the fast effects spec: a bottom sheet's hide and the drawer's close.
 * Wrap dropdown menus, bottom sheets and the navigation drawer with [InstantMaterialMotionWhenReduced]
 * and restore the reduced scheme for their content with [ReducedMaterialMotionInside].
 */
internal object InstantMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * Provides [InstantMotionScheme] to [content] when motion is reduced, keeping colours, shapes and
 * typography. In Expressive mode the content is unchanged.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InstantMaterialMotionWhenReduced(content: @Composable () -> Unit) {
    if (!LocalMotionMode.current.reduced) {
        content()
        return
    }
    MaterialExpressiveTheme(
        colorScheme = MaterialTheme.colorScheme,
        motionScheme = InstantMotionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

/**
 * Restores [ReducedMotionScheme] inside a surface wrapped by [InstantMaterialMotionWhenReduced], so
 * that its rows keep the short press fade while the surface itself opens and closes at once.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReducedMaterialMotionInside(content: @Composable () -> Unit) {
    if (!LocalMotionMode.current.reduced) {
        content()
        return
    }
    MaterialExpressiveTheme(
        colorScheme = MaterialTheme.colorScheme,
        motionScheme = ReducedMotionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

/** Material motion scheme for [mode]. */
internal fun materialMotionScheme(mode: MotionMode): MotionScheme =
    if (mode.reduced) ReducedMotionScheme else MotionScheme.expressive()

/** A content transform that shows the target immediately and removes the initial content. */
val InstantContentTransform: ContentTransform = ContentTransform(
    targetContentEnter = EnterTransition.None,
    initialContentExit = ExitTransition.None,
    sizeTransform = SizeTransform(clip = false) { _, _ -> snap() },
)

/**
 * The single motion policy of Folio's own animations. Every animation reads its specs and
 * transitions from here, so Reduced and Disabled modes remove movement, scale and overshoot in one
 * place. Under those modes the state change still happens; it lands in its final value at once.
 */
@Immutable
class FolioMotion internal constructor(
    private val spec: MotionSpec,
    val mode: MotionMode,
) {
    /** True when decorative motion is skipped. */
    val reduced: Boolean get() = mode.reduced

    /** Spec for movement, size and shape; [snap] when reduced. */
    fun <T> spatial(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        if (reduced) snap() else spec.spatial(visibilityThreshold)

    /** Spec for alpha, colour and content scale; [snap] when reduced. */
    fun <T> effects(): FiniteAnimationSpec<T> = if (reduced) snap() else spec.effects()

    /** Spatial spec, or `null` (no animation) when reduced. For APIs such as `animateItem`. */
    fun <T> spatialOrNull(visibilityThreshold: T? = null): FiniteAnimationSpec<T>? =
        if (reduced) null else spec.spatial(visibilityThreshold)

    /** Effects spec, or `null` (no animation) when reduced. */
    fun <T> effectsOrNull(): FiniteAnimationSpec<T>? = if (reduced) null else spec.effects()

    /** [expressive] in Expressive mode; [EnterTransition.None] otherwise. */
    inline fun enter(expressive: () -> EnterTransition): EnterTransition =
        if (reduced) EnterTransition.None else expressive()

    /** [expressive] in Expressive mode; [ExitTransition.None] otherwise. */
    inline fun exit(expressive: () -> ExitTransition): ExitTransition =
        if (reduced) ExitTransition.None else expressive()

    /** [expressive] in Expressive mode; [InstantContentTransform] otherwise. */
    inline fun content(expressive: () -> ContentTransform): ContentTransform =
        if (reduced) InstantContentTransform else expressive()

    /** Fade through with scale in Expressive mode; an instant swap otherwise. */
    fun fadeThrough(): ContentTransform = content { MotionNavigation.fadeThrough(reducedMotion = false) }
}

/** Resolves Folio's motion policy for [preset] (or the ambient default) from [LocalMotionMode]. */
@Composable
fun rememberFolioMotion(preset: MotionPreset? = null): FolioMotion {
    val mode = LocalMotionMode.current
    val spec = rememberMotionSpec(preset)
    return remember(spec, mode) { FolioMotion(spec, mode) }
}
