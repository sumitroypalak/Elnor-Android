package com.elnor.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import kotlin.math.roundToInt

// Shapes that change with the state (Material 3 Expressive): a button is a pill at rest and
// goes to a rounder square while it is pressed; a chip is a pill and goes to a rounder square
// while it is selected. The change is an animation (a spring, see Motion.spatialFast), so it
// has a small, soft overshoot at the end.

/** The numbers of the shape change, without Android classes (unit tested). */
internal object MorphShape {
    /** Corner size as a percent of the shorter side: 50 is a full pill (or a circle on a square). */
    const val ROUND_PERCENT = 50

    /** Corner size when squared: a rounded square. About 10 dp on a chip, 11 dp on a button. */
    const val SQUARED_PERCENT = 28

    /** The percent the shape goes to. */
    fun targetPercent(squared: Boolean, squaredPercent: Int = SQUARED_PERCENT): Int =
        if (squared) squaredPercent.coerceIn(0, ROUND_PERCENT) else ROUND_PERCENT

    /** A spring may go a little past its end: the corner size must stay between a square and a pill. */
    fun clampPercent(value: Float): Int = value.roundToInt().coerceIn(0, ROUND_PERCENT)
}

/** A rounded shape that animates between a pill (not [squared]) and a rounded square ([squared]). */
@Composable
internal fun morphShape(squared: Boolean, squaredPercent: Int = MorphShape.SQUARED_PERCENT): Shape {
    val percent by animateFloatAsState(
        targetValue = MorphShape.targetPercent(squared, squaredPercent).toFloat(),
        animationSpec = Motion.spatialFast(),
        label = "shapeMorph"
    )
    val rounded = MorphShape.clampPercent(percent)
    return remember(rounded) { RoundedCornerShape(percent = rounded) }
}

/** The shape of a button that goes squared while it is pressed. */
@Composable
internal fun pressedMorphShape(source: InteractionSource): Shape {
    val pressed by source.collectIsPressedAsState()
    return morphShape(pressed)
}

/** A FilterChip that goes from a pill to a rounded square when it is selected. */
@Composable
internal fun MorphFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        shape = morphShape(selected)
    )
}

/** A Button that goes from a pill to a rounded square while it is pressed. */
@Composable
internal fun MorphButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = pressedMorphShape(source),
        interactionSource = source,
        content = content
    )
}

/** A FilledTonalButton that goes from a pill to a rounded square while it is pressed. */
@Composable
internal fun MorphTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = pressedMorphShape(source),
        interactionSource = source,
        content = content
    )
}

/** An OutlinedButton that goes from a pill to a rounded square while it is pressed. */
@Composable
internal fun MorphOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = pressedMorphShape(source),
        interactionSource = source,
        content = content
    )
}
