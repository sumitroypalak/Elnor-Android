@file:OptIn(ExperimentalTransitionApi::class)

package com.elnor.app

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign

// ---------------------------- Predictive back ------------------------------
//
// Android 14 and newer: while the user swipes Back, the screen that is closing follows the finger
// and the screen behind it is already visible, so the swipe can be stopped half-way. The screen
// changes of Elnor are AnimatedContent transitions (see Motion.kt). Here they are driven by the
// finger: the transition is "seeked" to the progress of the gesture, and when the gesture is
// finished the transition runs on to the end (or back to the start when the user changed their
// mind). The Back button of the phone (no gesture) just plays the transition as before.

/**
 * How far a back gesture has gone. The screen that handles Back ([PredictiveBackHandler]) writes it,
 * the screen change that must follow the finger ([rememberBackTransition]) reads it.
 *  - [active]: a gesture is in progress, [progress] is 0 (its start) to 1 (its end)
 *  - [rightEdge]: the swipe started at the right edge of the screen (the page then moves left)
 *  - [dy]: how far the finger went up (negative) or down (positive), in pixels, since the start
 *  - [end]: the gesture was finished and Back was done. [progress] and [dy] stay, so the closing
 *    animation goes on from where the finger was
 *  - [cancel]: the user let go without going back
 *  - [settle]: the animation is over, ready for the next one
 */
@Stable
class BackGesture {
    var progress by mutableFloatStateOf(0f)
        private set
    var active by mutableStateOf(false)
        private set
    var rightEdge by mutableStateOf(false)
        private set
    var dy by mutableFloatStateOf(0f)
        private set

    private var startY = 0f

    fun update(progress: Float, rightEdge: Boolean = false, touchY: Float = 0f) {
        if (!active) startY = touchY
        this.progress = progress
        this.rightEdge = rightEdge
        dy = touchY - startY
        active = true
    }

    fun end() {
        active = false
    }

    fun cancel() {
        progress = 0f
        dy = 0f
        active = false
    }

    fun settle() {
        progress = 0f
        dy = 0f
    }
}

/**
 * The transition between [target] states for an AnimatedContent (use it as
 * `transition.AnimatedContent { ... }`). It plays the normal animation when [target] changes, and
 * follows the finger while [gesture] is active and [canGoBack] is true: then the screen goes
 * towards [backTarget].
 *
 * The one that handles Back must call [BackGesture.end] AFTER it changed [target] (in the same
 * step), so the transition runs on from where the finger left it and does not jump back first.
 */
@Composable
internal fun <T> rememberBackTransition(
    target: T,
    backTarget: T,
    canGoBack: Boolean,
    gesture: BackGesture,
    label: String
): Transition<T> {
    val seekState = remember { SeekableTransitionState(target) }
    val transition = rememberTransition(seekState, label)
    val currentBackTarget by rememberUpdatedState(backTarget)
    val currentCanGoBack by rememberUpdatedState(canGoBack)

    // A normal change of [target], the end of a gesture (go on to the end) and a cancelled gesture
    // (go back to the start) are all "animate to [target]"
    LaunchedEffect(target, gesture.active) {
        if (!gesture.active && (seekState.currentState != target || seekState.targetState != target)) {
            seekState.animateTo(target)
            gesture.settle()
        }
    }

    // While the finger moves: show the screen at the progress of the gesture
    LaunchedEffect(gesture) {
        snapshotFlow { gesture.active to gesture.progress }.collect { (active, progress) ->
            if (active && currentCanGoBack) seekState.seekTo(progress, currentBackTarget)
        }
    }
    return transition
}

/**
 * The numbers of the Back animation of Google's apps (Material "full screen surfaces", the same
 * as the system animation of Android 14+). Kept apart from the drawing so they can be tested.
 */
internal object BackSpec {
    /** The page that closes gets this much smaller (1 to 0.9) */
    const val EXIT_SCALE = 0.9f

    /** The page behind starts this big and settles to 1 */
    const val ENTER_SCALE = 1.1f

    /** The closing page starts to fade here, and is gone at the end (the "fade through") */
    const val FADE_START = 0.35f

    /** Used when the device does not tell the radius of its screen corners */
    const val FALLBACK_CORNER_DP = 28f

    /** The page keeps this distance from the edge of the screen (dp) */
    const val EDGE_MARGIN_DP = 8f

    /** The most the page may move on an axis of [extent] pixels: extent / 20 minus the margin */
    fun maxShift(extent: Float, marginPx: Float): Float = (extent / 20f - marginPx).coerceAtLeast(0f)

    /** How far the finger went up (-1) or down (+1): its distance as a part of half the height */
    fun fingerRatio(dy: Float, height: Float): Float =
        if (height <= 0f) 0f else (dy / (height / 2f)).coerceIn(-1f, 1f)

    /** Alpha of the closing page at [progress] (0 to 1): solid first, then fades to nothing */
    fun exitAlpha(progress: Float): Float =
        1f - ((progress - FADE_START) / (1f - FADE_START)).coerceIn(0f, 1f)
}

/** The curve of the system animation: quick at first, then it settles */
private val BackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

/** The radius of the screen corners in pixels (Android 12+), or a default */
@Composable
private fun rememberScreenCornerRadius(): Float {
    val view = LocalView.current
    val density = LocalDensity.current
    return remember(view, density) {
        val fallback = with(density) { BackSpec.FALLBACK_CORNER_DP.dp.toPx() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = view.rootWindowInsets
                ?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()
            if (radius != null && radius > 0f) radius else fallback
        } else {
            fallback
        }
    }
}

/**
 * Draws the page that closes because of Back like the apps of Google (Material "full screen
 * surfaces"): while the finger moves, the page gets smaller (to 90%), comes loose from the edge it
 * was pulled from, follows the finger a little (to the side of the edge, and up or down), gets the
 * round corners of the screen, and after a third of the way it fades away. The screen behind it is
 * already there, a little bigger (110%) at first and settling to its full size.
 *
 * Put it around the content of an AnimatedContent whose transition is [Motion.backPreview] when
 * [leavingByBack] or [enteringByBack] is true. For every other change it does nothing.
 * [leavingByBack]: this content is the page that closes. [enteringByBack]: it is the one behind.
 *
 * All numbers come from the progress of the transition (0 to 1), which is the progress of the
 * gesture while the finger moves and plays by itself when Back was a button or the gesture ended.
 * The progress goes through the curve of the system animation, [BackEasing].
 */
@Composable
internal fun AnimatedContentScope.BackPreviewLayer(
    leavingByBack: Boolean,
    enteringByBack: Boolean,
    gesture: BackGesture,
    content: @Composable () -> Unit
) {
    // The @Composable in the type is needed: animateFloat expects a composable lambda. Without it
    // the project still compiles, but the app crashes at every start with a ClassCastException.
    val linear: @Composable Transition.Segment<EnterExitState>.() -> FiniteAnimationSpec<Float> =
        { tween(durationMillis = Motion.STANDARD_MS, easing = LinearEasing) }
    // 0 to 1 while this content leaves, 0 to 1 while it arrives
    val leave by transition.animateFloat(transitionSpec = linear, label = "backLeave") {
        if (it == EnterExitState.PostExit) 1f else 0f
    }
    val arrive by transition.animateFloat(transitionSpec = linear, label = "backArrive") {
        if (it == EnterExitState.PreEnter) 0f else 1f
    }
    val cornerRadius = rememberScreenCornerRadius()
    val edgeMargin = with(LocalDensity.current) { BackSpec.EDGE_MARGIN_DP.dp.toPx() }

    val modifier = when {
        leavingByBack -> Modifier.graphicsLayer {
            val p = leave
            val e = BackEasing.transform(p)
            val scale = 1f - (1f - BackSpec.EXIT_SCALE) * e
            scaleX = scale
            scaleY = scale
            // Away from the edge the swipe started at, and up or down with the finger. Never so far
            // that the page gets closer than the margin to the edge of the screen.
            val side = if (gesture.rightEdge) -1f else 1f
            translationX = side * e * BackSpec.maxShift(size.width, edgeMargin)
            val finger = BackEasing.transform(abs(BackSpec.fingerRatio(gesture.dy, size.height)))
            translationY = sign(gesture.dy) * finger * BackSpec.maxShift(size.height, edgeMargin)
            // The corners of the page are the corners of the screen, they come in at once
            shape = RoundedCornerShape(cornerRadius * (p * 6f).coerceAtMost(1f))
            clip = true
            alpha = BackSpec.exitAlpha(p)
        }
        enteringByBack -> Modifier.graphicsLayer {
            val scale = BackSpec.ENTER_SCALE - (BackSpec.ENTER_SCALE - 1f) * BackEasing.transform(arrive)
            scaleX = scale
            scaleY = scale
        }
        else -> Modifier
    }
    Box(Modifier.fillMaxSize().then(modifier)) { content() }
}
