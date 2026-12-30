@file:OptIn(ExperimentalMaterial3Api::class)

package com.elnor.app

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Everything under the page of a note: the "not saved" line, the button of the link the cursor is
// in, and the bottom bar.
//
// The bar: "+" (photo, voice note) and "Aa" on the left, Undo, Redo and the three-dot menu on the
// right. "Aa" turns the bar into the formatting buttons.

/** The most room one link button takes (a long name is cut with "..."). */
private val LinkChipMaxWidth = 220.dp

/**
 * [lastLink] is a one-place memory that the page keeps: the link button shows the last link while
 * it fades out, after the cursor has already left it. [title] and [bodyText] are the text that is
 * on the screen now (also if it is not saved yet), used by Copy, Share and Save as a file.
 */
@Composable
internal fun EditorBottomArea(
    saveFailed: Boolean,
    compactHeight: Boolean,
    title: String,
    bodyText: String,
    previewMode: Boolean,
    /** The text field has the focus: formatting works on it. */
    canFormat: Boolean,
    /** The bar shows the formatting buttons. */
    formatting: Boolean,
    onFormattingChange: (Boolean) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    canDelete: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFind: () -> Unit,
    onDelete: () -> Unit,
    activeLink: LinkSpan?,
    lastLink: Array<LinkSpan?>,
    onBold: () -> Unit,
    onHeading: () -> Unit,
    onBullet: () -> Unit,
    onNumbered: () -> Unit,
    onChecklist: () -> Unit,
    onNoteLink: (() -> Unit)?,
    /** The link to another note the cursor is in, or null. */
    activeNoteLink: NoteLinkSpan?,
    onGoToNote: () -> Unit,
    onAddPhoto: () -> Unit,
    onRecordVoice: () -> Unit
) {
    val context = LocalContext.current
    // Here, not in the menu: it must stay composed while Android's "Save as" screen is open
    val saveAsFile = rememberNoteFileSaver(title, bodyText)

    Column(Modifier.fillMaxWidth()) {
        // Stays on the screen as long as the last save has not worked
        if (saveFailed) {
            Text(
                "Not saved yet. Elnor will try again when you type or leave.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )
        }

        // The buttons of the link the cursor is in (Call / Email / Open, or Go to a note)
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeNoteLink != null) {
                NoteLinkChip(
                    name = activeNoteLink.name,
                    onClick = onGoToNote,
                    modifier = Modifier.widthIn(max = LinkChipMaxWidth)
                )
                Spacer(Modifier.width(8.dp))
            }
            // Fades in and out with a small zoom. While it goes out the last link is still shown
            // (the cursor has already left it).
            if (activeLink != null) lastLink[0] = activeLink
            AnimatedVisibility(
                visible = activeLink != null,
                modifier = Modifier.widthIn(max = LinkChipMaxWidth),
                enter = fadeIn(Motion.effects()) + scaleIn(Motion.spatialFast(), initialScale = 0.85f),
                exit = fadeOut(Motion.effects()) + scaleOut(Motion.spatialFast(), targetScale = 0.85f)
            ) {
                lastLink[0]?.let { shownLink ->
                    LinkActionChip(
                        link = shownLink,
                        onClick = {
                            AppLock.expectExternalScreen() // the dialer / browser is not "leaving" Elnor
                            openLink(context, shownLink)
                        }
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (compactHeight) 2.dp else 8.dp)
        ) {
            AnimatedContent(
                targetState = formatting,
                transitionSpec = { fadeIn(Motion.effects()) togetherWith fadeOut(Motion.effects()) },
                label = "editorBar",
                modifier = Modifier.padding(horizontal = 6.dp, vertical = if (compactHeight) 0.dp else 4.dp)
            ) { showFormat ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showFormat) {
                        IconButton(onClick = { onFormattingChange(false) }) {
                            Icon(Icons.Default.Close, contentDescription = "Close formatting")
                        }
                        FormatButtons(
                            onBold = onBold,
                            onHeading = onHeading,
                            onBullet = onBullet,
                            onNumbered = onNumbered,
                            onChecklist = onChecklist,
                            onNoteLink = onNoteLink,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        AddButton(onAddPhoto = onAddPhoto, onRecordVoice = onRecordVoice)
                        if (!previewMode) {
                            IconButton(
                                onClick = { onFormattingChange(true) },
                                enabled = canFormat,
                                modifier = Modifier.semantics { contentDescription = "Formatting" }
                            ) {
                                Text(
                                    "Aa",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    // Undo and Redo work on the text field, which is not there in the preview
                    if (!previewMode) {
                        IconButton(onClick = onUndo, enabled = canUndo) {
                            Icon(UndoIcon, contentDescription = "Undo")
                        }
                        IconButton(onClick = onRedo, enabled = canRedo) {
                            Icon(RedoIcon, contentDescription = "Redo")
                        }
                    }
                    if (!showFormat) {
                        MoreButton(
                            title = title,
                            bodyText = bodyText,
                            previewMode = previewMode,
                            canDelete = canDelete,
                            onFind = onFind,
                            onDelete = onDelete,
                            onSaveAsFile = saveAsFile
                        )
                    }
                }
            }
        }
    }
}

/** "+": the things that can be added to a note. */
@Composable
private fun AddButton(onAddPhoto: () -> Unit, onRecordVoice: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { open = true },
            shape = morphShape(open),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, contentDescription = "Add to note")
            }
        }
        LockAwareDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Add photo") },
                leadingIcon = { Icon(PhotoIcon, contentDescription = null) },
                onClick = {
                    open = false
                    onAddPhoto()
                }
            )
            DropdownMenuItem(
                text = { Text("Record voice note") },
                leadingIcon = { Icon(MicIcon, contentDescription = null) },
                onClick = {
                    open = false
                    onRecordVoice()
                }
            )
        }
    }
}

/** The three-dot menu: Find in note, Copy, Share, Print / Save as PDF, Save as a file, and Delete. */
@Composable
private fun MoreButton(
    title: String,
    bodyText: String,
    previewMode: Boolean,
    canDelete: Boolean,
    onFind: () -> Unit,
    onDelete: () -> Unit,
    onSaveAsFile: (NoteExportFormat) -> Unit
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val hasText = title.isNotBlank() || bodyText.isNotBlank()
    // Find works on the text field: only while editing, and with text to look in
    val canFind = !previewMode && bodyText.isNotEmpty()
    Box {
        IconButton(onClick = { open = true }, enabled = hasText || canFind || canDelete) {
            Icon(Icons.Default.MoreVert, contentDescription = "More options")
        }
        LockAwareDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (canFind) {
                DropdownMenuItem(
                    text = { Text("Find in note") },
                    onClick = {
                        open = false
                        onFind()
                    }
                )
            }
            if (hasText) {
                DropdownMenuItem(
                    text = { Text("Copy text") },
                    onClick = {
                        open = false
                        copyTextToClipboard(context, noteTextForCopy(title, bodyText))
                    }
                )
                DropdownMenuItem(
                    text = { Text("Share") },
                    onClick = {
                        open = false
                        AppLock.expectExternalScreen() // the Share sheet is not "leaving" Elnor
                        shareNote(context, title, bodyText)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Print / Save as PDF") },
                    onClick = {
                        open = false
                        AppLock.expectExternalScreen() // the print screen is not "leaving" Elnor
                        printNote(context, title, bodyText)
                    }
                )
                for (format in NoteExportFormat.entries) {
                    DropdownMenuItem(
                        text = { Text(format.label) },
                        onClick = {
                            open = false
                            onSaveAsFile(format)
                        }
                    )
                }
            }
            if (canDelete) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        open = false
                        onDelete()
                    }
                )
            }
        }
    }
}

/**
 * Save the note as a file: Android's "Save as" screen asks where. The text is taken when the user
 * has chosen the place, so the file has what is on the screen at that moment.
 */
@Composable
private fun rememberNoteFileSaver(title: String, bodyText: String): (NoteExportFormat) -> Unit {
    val context = LocalContext.current
    val saveTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(NoteExportFormat.TXT.mimeType)
    ) { uri ->
        if (uri != null) saveNoteToUri(context, uri, title, bodyText, NoteExportFormat.TXT)
    }
    val saveMdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(NoteExportFormat.MD.mimeType)
    ) { uri ->
        if (uri != null) saveNoteToUri(context, uri, title, bodyText, NoteExportFormat.MD)
    }
    return { format ->
        AppLock.expectExternalScreen() // the "Save as" screen is not "leaving" Elnor
        val name = NoteExport.fileName(title, bodyText, format)
        val launched = runCatching {
            when (format) {
                NoteExportFormat.TXT -> saveTxtLauncher.launch(name)
                NoteExportFormat.MD -> saveMdLauncher.launch(name)
            }
        }.isSuccess
        if (!launched) {
            Toast.makeText(context.applicationContext, "Could not open the Save screen", Toast.LENGTH_SHORT).show()
        }
    }
}
