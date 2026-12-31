@file:OptIn(ExperimentalFoundationApi::class)

package com.elnor.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// The page of a note: photos, title, text and voice notes, on one surface that scrolls as a whole.

/** The space between the text of the page and the edges of the screen. */
private val PagePadding = 20.dp

/**
 * The tallest the text field gets, in pixels. A layout cannot be of any size (Compose limits it),
 * so a very long note (an imported file) scrolls inside its field instead of crashing.
 */
private const val MAX_BODY_HEIGHT_PX = 100_000

/**
 * The page of one note: the photos on top, then the title, the text, the voice notes and the
 * "last edited" lines. All of it scrolls together.
 *
 * It only draws. The screen ([EditorScreen]) keeps the text and does the work in [onTitleChange]
 * and [onBodyChange]. With [previewMode] the same page is a reading page: the title as a heading and
 * the text without the formatting marks (see [MarkdownPreviewView]). Nothing can be typed there.
 */
@Composable
internal fun EditorPage(
    title: String,
    onTitleChange: (String) -> Unit,
    bodyValue: TextFieldValue,
    onBodyChange: (TextFieldValue) -> Unit,
    bodyFocus: FocusRequester,
    bodyFocused: Boolean,
    onBodyFocusChange: (Boolean) -> Unit,
    textStyling: NoteTextTransformation,
    previewMode: Boolean,
    /** When the note was saved and how much is written in it. */
    metaText: String,
    onOpenLink: (LinkSpan) -> Unit,
    onToggleCheck: (lineIndex: Int) -> Unit,
    /** null: note links are not followed on this page (they are shown as normal text). */
    onOpenNoteLink: ((name: String) -> Unit)?,
    /** A tap on the empty part of the page under a short note. */
    onContinueWriting: () -> Unit,
    imageIds: List<String>,
    compactHeight: Boolean,
    onOpenImage: (Int) -> Unit,
    audios: List<NoteAudioEntity>,
    voicePlayer: VoicePlayer,
    onRemoveAudio: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val photos: @Composable () -> Unit = {
        if (imageIds.isNotEmpty()) {
            NoteImagesGallery(
                imageIds = imageIds,
                compact = compactHeight,
                onOpen = onOpenImage,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
            )
        }
    }
    val voiceNotes: @Composable () -> Unit = {
        if (audios.isNotEmpty()) {
            NoteAudiosList(audios = audios, player = voicePlayer, onRemove = onRemoveAudio)
        }
    }
    val meta: @Composable () -> Unit = {
        Text(
            metaText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PagePadding, vertical = 8.dp)
        )
    }

    if (previewMode) {
        MarkdownPreviewView(
            text = bodyValue.text,
            onOpenLink = onOpenLink,
            onToggleCheck = onToggleCheck,
            onOpenNoteLink = onOpenNoteLink,
            modifier = modifier.fillMaxSize(),
            header = {
                photos()
                // Nothing at all when the note has no title
                if (title.isNotBlank()) {
                    Text(
                        title,
                        style = titleStyle(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PagePadding, vertical = 8.dp)
                    )
                }
            },
            footer = {
                voiceNotes()
                meta()
            }
        )
    } else {
        // fillMaxSize before verticalScroll: the column is at least as tall as the screen, so the
        // weighted space at the end pushes the meta lines to the bottom of a short note
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            photos()
            TitleField(title, onTitleChange, onNext = { bodyFocus.requestFocus() })
            BodyField(
                value = bodyValue,
                onValueChange = onBodyChange,
                focusRequester = bodyFocus,
                focused = bodyFocused,
                onFocusChange = onBodyFocusChange,
                textStyling = textStyling
            )
            voiceNotes()
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(onContinueWriting) { detectTapGestures { onContinueWriting() } }
            )
            meta()
        }
    }
}

@Composable
private fun titleStyle() = MaterialTheme.typography.headlineMedium.copy(
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.onBackground
)

/** The title (optional). A long one wraps; Enter goes on to the text. */
@Composable
private fun TitleField(title: String, onTitleChange: (String) -> Unit, onNext: () -> Unit) {
    BasicTextField(
        value = title,
        onValueChange = { typed ->
            when {
                '\n' !in typed -> onTitleChange(typed)
                // The Enter key of a hardware keyboard: the title stays as it is
                typed.replace("\n", "") == title -> onNext()
                // A pasted text with several lines stays one title
                else -> onTitleChange(typed.replace('\n', ' '))
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PagePadding, vertical = 12.dp),
        textStyle = titleStyle(),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        maxLines = 4,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onNext() }),
        decorationBox = { field ->
            Box {
                if (title.isEmpty()) {
                    Text(
                        "Title",
                        style = titleStyle(),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
                    )
                }
                field()
            }
        }
    )
}

/** The text of the note. It is as tall as its text, and keeps the cursor on the screen. */
@Composable
private fun BodyField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    focused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    textStyling: NoteTextTransformation
) {
    val density = LocalDensity.current
    val bringIntoView = remember { BringIntoViewRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // The end of the selection to keep on the screen: the cursor or end handle, but the start
    // handle while that one is being dragged (not for a new selection, such as "Select all")
    val previousSelection = remember { arrayOf(value.selection) }
    val followed = remember(value.selection) {
        val before = previousSelection[0]
        val selection = value.selection
        previousSelection[0] = selection
        val startDragged =
            !before.collapsed && selection.start != before.start && selection.end == before.end
        if (startDragged) selection.start else selection.end
    }
    // Where that end is inside the text field (null until the text is laid out)
    val cursor = layout?.let {
        // The layout can be one frame behind the text
        it.getCursorRect(followed.coerceIn(0, it.layoutInput.text.length))
    }
    val imeHeight = WindowInsets.ime.getBottom(density)
    // Not state: only remembers if the keyboard is on its way in
    val lastImeHeight = remember { intArrayOf(0) }
    // The cursor moved (typing, Find, Undo): follow it, also without an on-screen keyboard
    LaunchedEffect(focused, cursor) {
        if (focused && cursor != null) bringIntoView.bringIntoView(cursor)
    }
    // The keyboard comes up and takes room from the page: keep the cursor above it. While it
    // goes down the page stays where the user scrolled it.
    LaunchedEffect(imeHeight) {
        val opening = imeHeight > lastImeHeight[0]
        lastImeHeight[0] = imeHeight
        if (opening && focused && cursor != null) bringIntoView.bringIntoView(cursor)
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PagePadding)
            .heightIn(min = 96.dp, max = with(density) { MAX_BODY_HEIGHT_PX.toDp() })
            .bringIntoViewRequester(bringIntoView)
            .focusRequester(focusRequester)
            .onFocusChanged { onFocusChange(it.isFocused) },
        visualTransformation = textStyling,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        onTextLayout = { layout = it },
        decorationBox = { field ->
            Box {
                if (value.text.isEmpty()) {
                    Text(
                        "Start writing...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
                    )
                }
                field()
            }
        }
    )
}
