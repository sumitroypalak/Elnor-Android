package com.elnor.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AppBarRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The formatting buttons above the keyboard while the text of a note is being edited: Bold,
 * Heading (press again for a smaller heading, again to remove it), Bullet list, Numbered
 * list, Checklist and the link to another note. Each button changes the text in the editor, see
 * [MarkdownFormat].
 *
 * It is the Material 3 floating toolbar. When there is not enough room next to the link buttons
 * of the page (a small phone, a long note name), the buttons that do not fit move into a "more"
 * menu at the end, so the toolbar never fills the whole width.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FormatToolbar(
    onBold: () -> Unit,
    onHeading: () -> Unit,
    onBullet: () -> Unit,
    onNumbered: () -> Unit,
    onChecklist: () -> Unit,
    /** Link to another note. null: the page cannot follow note links (no button). */
    onNoteLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** A phone held sideways: less space above and below the toolbar. */
    compact: Boolean = false
) {
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier.padding(vertical = if (compact) 2.dp else 6.dp)
    ) {
        AppBarRow {
            clickableItem(
                onClick = onBold,
                icon = { FormatGlyph("B", FontWeight.ExtraBold) },
                label = "Bold"
            )
            clickableItem(
                onClick = onHeading,
                icon = { FormatGlyph("H", FontWeight.Bold) },
                label = "Heading"
            )
            clickableItem(
                onClick = onBullet,
                icon = { Icon(BulletListIcon, contentDescription = null) },
                label = "Bullet list"
            )
            clickableItem(
                onClick = onNumbered,
                icon = { Icon(NumberedListIcon, contentDescription = null) },
                label = "Numbered list"
            )
            clickableItem(
                onClick = onChecklist,
                icon = { FormatGlyph("☑", FontWeight.Bold) },
                label = "Checklist"
            )
            if (onNoteLink != null) {
                clickableItem(
                    onClick = onNoteLink,
                    icon = { FormatGlyph("[[", FontWeight.Bold) },
                    label = "Link to a note"
                )
            }
        }
    }
}

/** A letter or sign used as the picture of a button (it takes the colour of the toolbar). */
@Composable
private fun FormatGlyph(label: String, weight: FontWeight) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = weight
    )
}
