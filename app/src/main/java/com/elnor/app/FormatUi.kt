package com.elnor.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The formatting buttons, shown in the bottom bar of the note page after "Aa": Bold, Heading
 * (press again for a smaller heading, again to remove it), Bullet list, Numbered list, Checklist
 * and the link to another note. Each button changes the text in the editor, see [MarkdownFormat].
 *
 * On a narrow phone the buttons scroll sideways.
 */
@Composable
fun FormatButtons(
    onBold: () -> Unit,
    onHeading: () -> Unit,
    onBullet: () -> Unit,
    onNumbered: () -> Unit,
    onChecklist: () -> Unit,
    /** Link to another note. null: the page cannot follow note links (no button). */
    onNoteLink: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FormatButton("Bold", onBold) { FormatGlyph("B", FontWeight.ExtraBold) }
        FormatButton("Heading", onHeading) { FormatGlyph("H", FontWeight.Bold) }
        FormatButton("Bullet list", onBullet) { Icon(BulletListIcon, contentDescription = null) }
        FormatButton("Numbered list", onNumbered) { Icon(NumberedListIcon, contentDescription = null) }
        FormatButton("Checklist", onChecklist) { FormatGlyph("☑", FontWeight.Bold) }
        if (onNoteLink != null) {
            FormatButton("Link to a note", onNoteLink) { FormatGlyph("[[", FontWeight.Bold) }
        }
    }
}

@Composable
private fun FormatButton(label: String, onClick: () -> Unit, picture: @Composable () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = label },
        content = picture
    )
}

/** A letter or sign used as the picture of a button (it takes the colour of the bar). */
@Composable
private fun FormatGlyph(label: String, weight: FontWeight) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = weight
    )
}
