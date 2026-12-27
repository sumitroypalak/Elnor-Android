package com.elnor.app

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * The motion of the whole app in one place: how things move, how far they slide, and how they
 * fade. Every animation takes its numbers from here, so the app moves in one style. The
 * animations follow the phone's "Remove animations" setting by themselves (Compose reads the
 * animator duration scale of the system), so nothing has to be checked in the code.
 *
 * Material 3 Expressive moves things with springs, not with a fixed time: a spring starts fast,
 * ends softly, and takes up the speed of the finger or of an earlier animation when it is
 * interrupted. It has two numbers: the stiffness (how fast it goes) and the damping ratio (1 is
 * a smooth stop; below 1 it goes a little over the end and settles back, a small "bounce").
 *
 * Three kinds of spring, for three kinds of change (the names say which to pick):
 *  - spatial: where something is or how big it is drawn (slide, scale). A little bounce.
 *  - size: how much room something takes in the layout (expand, shrink). No bounce: a part
 *    that goes below zero height makes no sense, and a bounce would push the content below it.
 *  - effects: opacity and colour. No bounce: an opacity over 1 or a colour past its end looks wrong.
 */
internal object Motion {
    /**
     * The time a back gesture preview takes to go from the start to the end (see [backPreview] and
     * PredictiveBack.kt). Not a spring: the preview must follow the finger one to one.
     */
    const val STANDARD_MS = 250

    /** A slide goes this part of the width (or height) of the screen: 1/10, small and calm. */
    private const val SLIDE_DIVISOR = 10

    // The numbers of the Material 3 Expressive motion scheme ("default" and "fast" speed).
    internal const val SPATIAL_DAMPING = 0.8f
    internal const val SPATIAL_STIFFNESS = 380f
    internal const val SPATIAL_FAST_DAMPING = 0.6f
    internal const val SPATIAL_FAST_STIFFNESS = 800f
    internal const val SIZE_DAMPING = 1f
    internal const val SIZE_STIFFNESS = 380f
    internal const val SIZE_FAST_STIFFNESS = 800f
    internal const val EFFECTS_DAMPING = 1f
    internal const val EFFECTS_STIFFNESS = 1600f

    /** Movement and scaling of a big part (a screen, a page, a sheet). A little bounce. */
    fun <T> spatial(): FiniteAnimationSpec<T> =
        spring(dampingRatio = SPATIAL_DAMPING, stiffness = SPATIAL_STIFFNESS)

    /** Movement and scaling of a small part (a button, a bar, a chip). A bit more bounce, quicker. */
    fun <T> spatialFast(): FiniteAnimationSpec<T> =
        spring(dampingRatio = SPATIAL_FAST_DAMPING, stiffness = SPATIAL_FAST_STIFFNESS)

    /** A slide of a big part: [spatial] for an offset. Stops when it is within a pixel of the end. */
    fun slide(): FiniteAnimationSpec<IntOffset> =
        spring(SPATIAL_DAMPING, SPATIAL_STIFFNESS, IntOffset(1, 1))

    /** A slide of a small part: [spatialFast] for an offset. */
    fun slideFast(): FiniteAnimationSpec<IntOffset> =
        spring(SPATIAL_FAST_DAMPING, SPATIAL_FAST_STIFFNESS, IntOffset(1, 1))

    /** Room in the layout, of a big part (a card that grows). No bounce. */
    fun size(): FiniteAnimationSpec<IntSize> =
        spring(SIZE_DAMPING, SIZE_STIFFNESS, IntSize(1, 1))

    /** Room in the layout, of a small part (a bar or a panel that appears). No bounce. */
    fun sizeFast(): FiniteAnimationSpec<IntSize> =
        spring(SIZE_DAMPING, SIZE_FAST_STIFFNESS, IntSize(1, 1))

    /** Opacity and colour. No bounce. About a seventh of a second. */
    fun <T> effects(): FiniteAnimationSpec<T> =
        spring(dampingRatio = EFFECTS_DAMPING, stiffness = EFFECTS_STIFFNESS)

    // ---- Screen changes (slide + fade) ----

    /**
     * A screen opens ([forward]) or closes (not [forward]) sideways. Going in, the new screen comes
     * a little from the right while the old one moves a little to the left. Going back, it is the
     * other way round.
     */
    fun sideways(forward: Boolean): ContentTransform {
        val sign = if (forward) 1 else -1
        return (slideInHorizontally(slide()) { sign * it / SLIDE_DIVISOR } + fadeIn(effects()))
            .togetherWith(
                slideOutHorizontally(slide()) { -sign * it / SLIDE_DIVISOR } + fadeOut(effects())
            )
    }

    /**
     * The editor page opens ([opening]) or closes. It rises a little from the bottom and fades in;
     * when it closes it fades out while the page below shows through.
     */
    fun page(opening: Boolean): ContentTransform =
        if (opening) {
            (slideInVertically(slide()) { it / SLIDE_DIVISOR } + fadeIn(effects()))
                .togetherWith(fadeOut(effects()))
        } else {
            fadeIn(effects()).togetherWith(
                slideOutVertically(slide()) { it / SLIDE_DIVISOR } + fadeOut(effects())
            ).apply {
                // The page that closes stays on top while it goes, the page below shows through it
                targetContentZIndex = -1f
            }
        }

    /**
     * A screen or page closes because of Back (the arrow, the button, or the Back gesture). The
     * screen behind it is already there and does not move; the page that closes is drawn by
     * BackPreviewLayer (it shrinks, follows the finger, gets round corners and fades away). The
     * page that closes stays on top while it goes.
     *
     * The exit has to be a real animation: it is what keeps the closing page on the screen until
     * the animation is over. It is almost invisible (alpha 1 to 0.99), BackPreviewLayer does the
     * drawing. It is linear, so the page follows the finger one to one.
     */
    fun backPreview(): ContentTransform =
        EnterTransition.None
            .togetherWith(
                fadeOut(tween(durationMillis = STANDARD_MS, easing = LinearEasing), targetAlpha = 0.99f)
            )
            .apply { targetContentZIndex = -1f }

    /**
     * One layout is replaced by another of the same size but a different arrangement (the list and
     * the grid of notes). This one stays a timed animation, not a spring: the new layout has to
     * wait until the old one has faded out, and a spring cannot wait. A plain cross-fade shows both half see-through on top of each other,
     * which looks like a flash. This is the Material "fade through": the old one fades out first
     * and quickly, then the new one fades in while it grows a little from [FADE_THROUGH_SCALE]
     * to its full size. [FADE_THROUGH_MS] in all.
     */
    fun fadeThrough(): ContentTransform {
        val out = FADE_THROUGH_OUT_MS
        val into = FADE_THROUGH_MS - out
        return (
            fadeIn(tween(durationMillis = into, delayMillis = out, easing = LinearOutSlowInEasing)) +
                scaleIn(
                    animationSpec = tween(durationMillis = into, delayMillis = out, easing = LinearOutSlowInEasing),
                    initialScale = FADE_THROUGH_SCALE
                )
            ).togetherWith(fadeOut(tween(durationMillis = out, easing = FastOutLinearInEasing)))
    }

    /** The whole "fade through": the old one goes in [FADE_THROUGH_OUT_MS], then the new one comes. */
    const val FADE_THROUGH_MS = 300
    private const val FADE_THROUGH_OUT_MS = 90
    private const val FADE_THROUGH_SCALE = 0.92f

    // ---- Small parts that come and go ----

    /** Only fades in. For parts that appear in place. */
    val fadeInShort: EnterTransition get() = fadeIn(effects())

    val fadeOutShort: ExitTransition get() = fadeOut(effects())
}

/**
 * Fades the content in when it first appears, so an empty-state message does not pop in. It uses
 * the same fade as the rest of the app ([Motion.effects]) and follows the phone's "Remove
 * animations" setting.
 */
@Composable
internal fun Modifier.fadeInOnAppear(): Modifier {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, Motion.effects()) }
    return graphicsLayer { this.alpha = alpha.value }
}
