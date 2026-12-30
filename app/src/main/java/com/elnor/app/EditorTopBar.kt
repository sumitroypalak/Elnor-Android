@file:OptIn(ExperimentalMaterial3Api::class)

package com.elnor.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

// The top bar of the note page: Back, and one capsule with the actions that are about the whole
// note (Preview, Pin, Archive). The other actions are in the bottom bar (EditorBottomArea.kt).

/**
 * The bar only draws and reports clicks: the page ([EditorScreen]) does the work. A button that
 * can do nothing yet (Pin and Archive of a note that is not saved) is shown dimmed.
 */
@Composable
internal fun EditorTopBar(
    compactHeight: Boolean,
    bgColor: Color,
    previewMode: Boolean,
    /** There is text to read, or the preview is on. */
    canPreview: Boolean,
    pinned: Boolean,
    canPin: Boolean,
    /** false: this page has no Archive button. */
    showArchive: Boolean,
    archived: Boolean,
    canArchive: Boolean,
    onBack: () -> Unit,
    onTogglePreview: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit
) {
    TopAppBar(
        title = {},
        // Normal height is 64.dp; a phone held sideways gives the text more room
        expandedHeight = if (compactHeight) 48.dp else 64.dp,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Save and go back"
                )
            }
        },
        actions = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Row {
                    if (canPreview) {
                        TopBarAction(
                            icon = if (previewMode) Icons.Default.Edit else PreviewIcon,
                            label = if (previewMode) "Edit note" else "Preview note",
                            selected = previewMode,
                            onClick = onTogglePreview
                        )
                    }
                    TopBarAction(
                        icon = if (pinned) PinIcon else PinOutlineIcon,
                        label = if (pinned) "Unpin note" else "Pin note",
                        selected = pinned,
                        enabled = canPin,
                        onClick = onTogglePin
                    )
                    if (showArchive) {
                        TopBarAction(
                            icon = ArchiveIcon,
                            label = if (archived) "Unarchive note" else "Archive note",
                            selected = archived,
                            enabled = canArchive,
                            onClick = onToggleArchive
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = bgColor)
    )
}

/** One round button of the capsule. It goes to a filled rounded square while it is [selected]. */
@Composable
private fun TopBarAction(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (selected) scheme.onPrimaryContainer else scheme.onSurface
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = morphShape(selected),
        color = if (selected) scheme.primaryContainer else Color.Transparent,
        contentColor = if (enabled) tint else tint.copy(alpha = 0.38f),
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label)
        }
    }
}
