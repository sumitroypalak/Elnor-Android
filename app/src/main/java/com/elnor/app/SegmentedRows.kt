package com.elnor.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Rows in a group (Settings): each row is its own rounded tile. The tiles at the two ends of a group
// have big corners on the outside, the corners between two tiles are small, and a thin gap separates
// them. A group of one row is a fully rounded tile. This is the "segmented list" of Material 3
// Expressive.

/** The corner sizes (in dp) of one tile of a group. See [segmentCorners]. */
internal data class SegmentCorners(val topDp: Int, val bottomDp: Int)

/** The corners of row [index] (from 0) in a group of [count] rows. */
internal fun segmentCorners(index: Int, count: Int): SegmentCorners {
    val first = index <= 0
    val last = index >= count - 1
    return SegmentCorners(
        topDp = if (first) SEGMENT_OUTER_DP else SEGMENT_INNER_DP,
        bottomDp = if (last) SEGMENT_OUTER_DP else SEGMENT_INNER_DP
    )
}

internal const val SEGMENT_OUTER_DP = 28
internal const val SEGMENT_INNER_DP = 6
private val SegmentGap = 2.dp

/** The shape of row [index] in a group of [count] rows. */
internal fun segmentShape(index: Int, count: Int): Shape {
    val corners = segmentCorners(index, count)
    return RoundedCornerShape(
        topStart = corners.topDp.dp,
        topEnd = corners.topDp.dp,
        bottomStart = corners.bottomDp.dp,
        bottomEnd = corners.bottomDp.dp
    )
}

/** Draws one row of a group in the shape it is given. */
internal typealias SegmentRow = @Composable (Shape) -> Unit

/** A group of rows. Each entry draws one row in the shape it is given. */
@Composable
internal fun SegmentedGroup(rows: List<SegmentRow>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SegmentGap)
    ) {
        rows.forEachIndexed { index, row -> row(segmentShape(index, rows.size)) }
    }
}

/**
 * One row of a group: a title, a line under it, and an optional part at the end (a switch).
 * [interaction] makes the whole row a button or a switch (clickable or toggleable).
 */
@Composable
internal fun SegmentedRow(
    shape: Shape,
    title: String,
    interaction: Modifier,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    supporting: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        ListItem(
            headlineContent = {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            supportingContent = supporting,
            trailingContent = trailing,
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = interaction
        )
    }
}

/** The line under a row title: the current choice or a short help text. */
@Composable
internal fun SegmentedSupportingText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    )
}
