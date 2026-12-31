@file:OptIn(ExperimentalMaterial3Api::class)

package com.elnor.app

import androidx.activity.compose.BackHandler
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ----------------------------- Editor screen -------------------------------
//
// This file holds the state and the logic of the note page. The parts that only draw are in their
// own files: EditorTopBar.kt (top bar), EditorPage.kt (photos, title, text, voice notes),
// EditorBottomArea.kt (link button, bottom bar and its menus) and UnsavedNoteDialog.kt.

@Composable
fun EditorScreen(
    note: Note?,
    viewModel: NoteEditorViewModel,
    onClose: () -> Unit,
    /**
     * Called right after the note was deleted and the page was closed. The screen that is shown
     * next uses it to offer "Undo". It gets the note as it was before the delete (only the id and
     * the pin are filled in for certain).
     */
    onNoteDeleted: (Note) -> Unit = {},
    /**
     * Lets the page follow links to other notes ([[Name]]). null (the Archive) means no link
     * button and no links.
     */
    linkHost: NoteLinkHost? = null,
    /** The title a new note starts with (a note made from a link that pointed to nothing). */
    initialTitle: String = "",
    /** The text a new note starts with (the first empty item of "New checklist"). */
    initialBody: String = "",
    /** "New voice note": the recording starts as soon as the new page is ready. */
    startVoiceRecording: Boolean = false,
    /**
     * Where the progress of the Back gesture goes, so the screen that shows this page can let it
     * follow the finger (predictive back). null = the page just closes.
     */
    backGesture: BackGesture? = null,
    /**
     * The stored form of the note on this page. For a new note [note] stays null, so the screen
     * that owns the list looks the saved one up (by [NoteEditorViewModel.openNoteId]). Pin and
     * Archive work on it.
     */
    storedNote: Note? = note,
    /**
     * The Archive button. The page is already saved and closed when this runs: the screen that
     * owns the list archives (or unarchives) the note and says so. null: no Archive button.
     */
    onToggleArchive: ((Note) -> Unit)? = null
) {
    val bgColor = MaterialTheme.colorScheme.background
    // A phone held sideways has very little height: the bars above and below the text get smaller
    val compactHeight = LocalWindowClass.current.compactHeight
    val noteKey = note?.id ?: -1L

    // A long title or text is not put into the saved state itself (see LargeText.kt)
    val context = LocalContext.current
    var title by rememberSaveable(noteKey, stateSaver = remember { titleSaver(context) }) {
        mutableStateOf(viewModel.draftOf(note)?.title ?: note?.title ?: initialTitle)
    }
    var bodyValue by rememberSaveable(noteKey, stateSaver = remember { bodySaver(context) }) {
        val text = viewModel.draftOf(note)?.body ?: note?.body ?: initialBody
        // cursor starts at the end of the existing text
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    var confirmLeaveUnsaved by rememberSaveable { mutableStateOf(false) }
    // Preview: the note as a reading page, with the formatting marks hidden. It only changes what
    // is shown, never the note. Every note page starts in the editor.
    var previewMode by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val bodyFocus = remember { FocusRequester() }
    // Light vibrations (follow Settings > Haptic feedback)
    val haptic = rememberHaptic()

    // "Find in note": the bar above the title, the word, and which found place is the chosen one.
    // It only looks at the text, it never changes the note.
    var findOpen by rememberSaveable { mutableStateOf(false) }
    var findQuery by rememberSaveable { mutableStateOf("") }
    var findCurrent by rememberSaveable { mutableStateOf(0) }
    val findFocus = remember { FocusRequester() }
    LaunchedEffect(findOpen) {
        if (findOpen) runCatching { findFocus.requestFocus() }
    }

    // Word and character count of the whole note. The first value is calculated at once, then it
    // is updated a moment after the typing stops, off the main thread, so a long note stays smooth.
    var stats by remember { mutableStateOf(noteStats(title, MarkdownFormat.withoutMarks(bodyValue.text))) }
    LaunchedEffect(title, bodyValue.text) {
        val currentTitle = title
        val currentBody = bodyValue.text
        delay(150)
        // The marks of the formatting (** # - 1.) are not words and not characters of the text
        stats = withContext(Dispatchers.Default) {
            noteStats(currentTitle, MarkdownFormat.withoutMarks(currentBody))
        }
    }

    // Links in the text (web, e-mail, phone). They are shown in the link colour. While the cursor is
    // inside one and the text field has the focus, a button above the keyboard opens it.
    // Searched line by line, so that typing in a long note only searches the changed line again
    val linkMemo = remember {
        LineMemo(LinkDetector::find) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
    }
    val formatMemo = remember {
        LineMemo(MarkdownFormat::parse) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
    }
    val tagMemo = remember {
        LineMemo(TagDetector::find) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
    }
    val noteLinkMemo = remember {
        LineMemo(NoteLinks::find) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
    }
    val links = remember(bodyValue.text) { linkMemo.findAll(bodyValue.text) }
    val linkColor = MaterialTheme.colorScheme.primary
    // Formatting (bold, headings, lists) is written as Markdown in the text itself. The editor shows
    // it styled and keeps the marks visible but dimmed.
    val formatSpans = remember(bodyValue.text) { formatMemo.findAll(bodyValue.text) }
    val markerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
    // The places of the searched word in the text (none while Find is closed)
    val findMatches = remember(bodyValue.text, findOpen, findQuery) {
        if (findOpen) FindInNote.find(bodyValue.text, findQuery) else emptyList()
    }
    // The chosen place. Kept inside the list, because the text can get shorter while typing.
    val findIndex = if (findMatches.isEmpty()) -1 else findCurrent.coerceIn(0, findMatches.lastIndex)
    // Tags (#work) in the text are shown in the link colour (see Tags.kt)
    val tags = remember(bodyValue.text) { tagMemo.findAll(bodyValue.text) }
    // Links to other notes ([[Name]], see NoteLinks.kt). Only on a page that can follow them.
    val noteLinks = remember(bodyValue.text, linkHost != null) {
        if (linkHost != null) noteLinkMemo.findAll(bodyValue.text) else emptyList()
    }
    val textStyling = remember(links, formatSpans, tags, linkColor, markerColor, findMatches, findIndex, noteLinks) {
        NoteTextTransformation(
            links, formatSpans, linkColor, markerColor, findMatches, findIndex, tags, noteLinks
        )
    }
    var bodyFocused by remember { mutableStateOf(false) }
    // "Aa": the bottom bar shows the formatting buttons while the text has the focus
    var formatOpen by rememberSaveable { mutableStateOf(false) }
    val cursor = bodyValue.selection
    val activeLink = if (bodyFocused && cursor.collapsed) {
        LinkDetector.linkAtCursor(links, cursor.start)
    } else {
        null
    }
    val activeNoteLink = if (bodyFocused && cursor.collapsed) NoteLinks.linkAt(noteLinks, cursor.start) else null
    // The last link the cursor was in. The link button shows it while it fades out.
    val lastLink = remember { arrayOfNulls<LinkSpan>(1) }

    // Opens the note a link points to. The screen that owns the notes saves this note first and
    // opens the other one (or offers to create it). [linkHost] changes when the notes change, so
    // the newest one is read when the link is used, not the one of the first draw.
    val currentLinkHost by rememberUpdatedState(linkHost)
    val openNoteLink: ((String) -> Unit)? = if (linkHost != null) {
        remember {
            { name: String ->
                haptic(HapticKind.TICK)
                val host = currentLinkHost
                val target = host?.let { NoteLinks.resolve(it.notes, name) }
                val follow: () -> Unit = {
                    host?.open?.invoke(name)
                    Unit
                }
                // A locked note (see NoteLocks) asks to unlock first
                if (target != null) NoteLocks.open(context, target.id, follow) else follow()
            }
        }
    } else {
        null
    }
    var linkPickerOpen by rememberSaveable { mutableStateOf(false) }

    // A formatting button: [change] gets the text and the selection and returns the new text. The
    // page shows it and the ViewModel remembers it (saved after a typing pause, like typing).
    fun applyFormat(change: (String, Int, Int) -> TextEdit) {
        haptic(HapticKind.TICK) // Bold, Heading, Bullet and Numbered all go through here
        val selection = bodyValue.selection
        val result = change(
            bodyValue.text,
            minOf(selection.start, selection.end),
            maxOf(selection.start, selection.end)
        )
        bodyValue = TextFieldValue(result.text, TextRange(result.selStart, result.selEnd))
        viewModel.onBodyChange(result.text, result.selStart, result.selEnd)
    }

    // Puts the cursor at the start of a found place. The text field scrolls to its cursor when it
    // has the focus, so the focus goes to the text (the Find field is tapped again to change the word).
    fun jumpToMatch(index: Int) {
        val match = findMatches.getOrNull(index) ?: return
        findCurrent = index
        val text = bodyValue.text
        bodyValue = TextFieldValue(text, TextRange(match.start.coerceIn(0, text.length)))
        runCatching { bodyFocus.requestFocus() }
    }

    // Next / Previous. The first press shows the chosen place (the first one after typing the word),
    // the next presses move on.
    fun findStep(forward: Boolean) {
        if (findIndex < 0) return
        val atChosen = bodyValue.selection.collapsed && bodyValue.selection.start == findMatches[findIndex].start
        jumpToMatch(if (atChosen) FindInNote.step(findIndex, findMatches.size, forward) else findIndex)
    }

    fun closeFind() {
        findOpen = false
        findQuery = ""
        findCurrent = 0
    }

    // Preview on / off. Going into the preview closes the Find bar and the keyboard first, because
    // the text field is not there any more (and the formatting buttons follow its focus).
    val focusManager = LocalFocusManager.current
    fun togglePreview() {
        haptic(HapticKind.TICK)
        if (!previewMode) {
            closeFind()
            bodyFocused = false
            focusManager.clearFocus(force = true)
        }
        previewMode = !previewMode
    }

    // A tap on a link in the preview. The dialer / browser is not "leaving" Elnor (see AppLock).
    val openPreviewLink = remember(context) {
        { link: LinkSpan ->
            AppLock.expectExternalScreen()
            openLink(context, link)
        }
    }

    // The delete button is only shown when the note exists in storage
    val canDelete by viewModel.hasSavedNote.collectAsState()

    // Undo / Redo. The buttons are on only when there is something to take back / bring back.
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()

    // Shows a snapshot from the Undo memory on the page (title, text and cursor). The ViewModel
    // has already changed the remembered text, so the next save is what is on the screen.
    fun showSnapshot(snapshot: EditSnapshot?) {
        if (snapshot == null) return
        title = snapshot.title
        val length = snapshot.body.length
        bodyValue = TextFieldValue(
            snapshot.body,
            TextRange(snapshot.bodySelStart.coerceIn(0, length), snapshot.bodySelEnd.coerceIn(0, length))
        )
    }

    // "Last edited": the time of the last save. The ViewModel updates it at every save (also for a
    // note that was new when the page opened). Until the editing session has started, the time of
    // the note that was opened is used.
    val lastSavedAt by viewModel.lastSavedAt.collectAsState()
    val openedAt = note?.updatedAt
    // remember: the text is not rebuilt on every key that is typed
    val lastEdited = remember(lastSavedAt, openedAt) {
        lastEditedLabel(lastSavedAt ?: openedAt, ::formatNoteDate)
    }

    // Start the editing session (nothing happens if it is already open, e.g. after rotation),
    // then give the ViewModel the text that is on screen.
    LaunchedEffect(noteKey) {
        viewModel.open(note)
        viewModel.onTitleChange(title)
        viewModel.onBodyChange(bodyValue.text, bodyValue.selection.start, bodyValue.selection.end)
    }

    // Open the keyboard as soon as the page opens, but only for a NEW note, where the user wants
    // to type at once. An existing note is opened to read it, so the keyboard stays closed until
    // the user taps the text (the formatting bar appears then too, because it follows the focus).
    LaunchedEffect(Unit) {
        if (note == null) runCatching { bodyFocus.requestFocus() }
    }

    // The last save did not work (for example the storage is full). The text is still here.
    val saveFailed by viewModel.saveFailed.collectAsState()
    LaunchedEffect(saveFailed) {
        if (saveFailed) {
            haptic(HapticKind.REJECT)
            snackbarHostState.showSnackbar(
                message = "Could not save your note. Your text is still here.",
                duration = SnackbarDuration.Long
            )
        }
    }

    // Back arrow and the phone's Back button / gesture: the ViewModel saves, we close the page.
    // (There is no Save button. The app going to the background is saved by MainActivity.)
    // If the last save failed, the user is asked first: leaving now may lose the latest text.
    fun saveAndClose() {
        if (saveFailed) {
            confirmLeaveUnsaved = true
            return
        }
        viewModel.onBack()
        onClose()
    }

    // The note as it is in storage now (null while a new note is not saved yet)
    val current = note ?: storedNote

    // Delete: no question. The note goes to the Trash, the page closes, and the next screen
    // shows "Note moved to Trash" with Undo.
    fun deleteAndClose() {
        haptic(HapticKind.CONFIRM)
        val deletedId = viewModel.deleteNote()
        onClose()
        if (deletedId != null) {
            onNoteDeleted(
                Note(
                    id = deletedId,
                    title = title.trim(),
                    body = bodyValue.text.trim(),
                    updatedAt = System.currentTimeMillis(),
                    // [current] is kept up to date by the list, so this is the pin of this moment
                    // (also after the Pin button of this page was used)
                    pinnedAt = current?.pinnedAt,
                    archivedAt = current?.archivedAt
                )
            )
        }
    }

    // Pin / Unpin in the top bar. Only for a note that is stored and not for an archived one (it
    // cannot be pinned). The list keeps [current] up to date, so the icon changes by itself.
    val pinned = current?.pinnedAt != null
    val canPin = current != null && current.archivedAt == null
    fun togglePin() {
        val target = current ?: return
        haptic(HapticKind.CONFIRM)
        val repository = RoomNoteRepository.get(context.applicationContext)
        ApplicationScope.scope.launch {
            repository.setPinned(target.id, target.pinnedAt == null)
        }
    }

    // The Back gesture: while the finger moves, [backGesture] gets the progress and the screen that
    // shows this page follows it. Finishing the gesture (or the Back button, which has no
    // progress) saves and closes the page. Order matters: saveAndClose changes what is shown, and
    // only then the gesture is ended, so the closing animation goes on from where the finger was.
    PredictiveBackHandler { progress ->
        try {
            progress.collect { event ->
                backGesture?.update(
                    event.progress, event.swipeEdge == BackEventCompat.EDGE_RIGHT, event.touchY
                )
            }
            saveAndClose()
            backGesture?.end()
        } catch (e: CancellationException) {
            backGesture?.cancel()
            throw e
        }
    }
    // Registered after the one above, so it wins: Back closes the Find bar first
    BackHandler(enabled = findOpen) { closeFind() }

    if (confirmLeaveUnsaved) {
        UnsavedNoteDialog(
            onKeepEditing = {
                confirmLeaveUnsaved = false
                viewModel.retrySave()
            },
            onLeave = {
                confirmLeaveUnsaved = false
                viewModel.onBack() // one last try
                onClose()
            }
        )
    }

    // A locked note (see NoteLocks): the window is secure while it is on this page, and the page is
    // covered while the note is not unlocked (Elnor was away, or it was locked while open).
    val openNoteId by viewModel.openNoteId.collectAsState()
    val pageNoteId = note?.id ?: openNoteId

    // The photos of this note. They live apart from the text (see NoteImages). The ViewModel is told
    // how many there were when the page opened (not a change), and later when one is added or removed.
    val photoIds = rememberNoteImageIds(pageNoteId)
    LaunchedEffect(photoIds != null, openNoteId) {
        // A page that is sliding out must not give its counts to the session of the next one
        if (openNoteId == pageNoteId) photoIds?.let { viewModel.imagesLoaded(it.size) }
    }
    val photoAdder = rememberPhotoAdder(pageNoteId) { id, count ->
        // The import may end after another note was opened: its count is not for that one
        if (viewModel.openNoteId.value == id) viewModel.imagesChanged(count)
    }
    // The voice notes of this note, also kept apart from the text. The number read from the database
    // tells the ViewModel (a first number is the starting count, a later change saves the note).
    val audios = rememberNoteAudios(pageNoteId)
    LaunchedEffect(audios?.size, openNoteId) {
        if (openNoteId == pageNoteId) audios?.let { viewModel.audiosObserved(it.size) }
    }
    val voicePlayer = rememberVoicePlayer()
    val voiceRecording = rememberVoiceRecording(pageNoteId, audios?.size ?: 0)
    // "New voice note": starts once, when the page has the id of the new note. A saved flag, so a
    // turn of the phone does not start a second recording.
    var voiceAutoStarted by rememberSaveable(noteKey) { mutableStateOf(false) }
    LaunchedEffect(pageNoteId, startVoiceRecording) {
        if (startVoiceRecording && note == null && pageNoteId != null && !voiceAutoStarted) {
            voiceAutoStarted = true
            voiceRecording.start()
        }
    }
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val photoScope = rememberCoroutineScope()

    // Archive / Unarchive: save and close first, so the editing session has ended before the note
    // moves between the lists. A note whose save failed stays open (saveAndClose asks), and one
    // that was emptied goes to the Trash like on Back, so neither is archived.
    fun toggleArchive() {
        val target = current ?: return
        val archive = !saveFailed && !viewModel.isOpenNoteBlank()
        saveAndClose()
        if (archive) onToggleArchive?.invoke(target)
    }

    // A tap under the text of a short note: the cursor goes to the end of the text
    val keyboard = LocalSoftwareKeyboardController.current
    val continueWriting: () -> Unit = {
        val end = bodyValue.text.length
        bodyValue = TextFieldValue(bodyValue.text, TextRange(end))
        viewModel.onBodyChange(bodyValue.text, end, end) // Undo remembers where the cursor is
        runCatching { bodyFocus.requestFocus() }
        keyboard?.show()
    }

    if (pageNoteId != null && NoteLocks.isLocked(context, pageNoteId)) {
        SecureWhileShown()
        if (!NoteLocks.isOpen(pageNoteId)) {
            LaunchedEffect(Unit) {
                bodyFocused = false
                focusManager.clearFocus(force = true)
            }
            LockedNoteCover(
                onUnlock = { NoteLocks.open(context, pageNoteId) {} },
                onBack = { saveAndClose() }
            )
            return
        }
    }

    Scaffold(
        containerColor = bgColor,
        // imePadding: the message must stay above the keyboard
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.imePadding()) },
        topBar = {
            EditorTopBar(
                compactHeight = compactHeight,
                bgColor = bgColor,
                previewMode = previewMode,
                canPreview = previewMode || bodyValue.text.isNotEmpty(),
                pinned = pinned,
                canPin = canPin,
                showArchive = onToggleArchive != null,
                archived = current?.archivedAt != null,
                canArchive = current != null,
                onBack = { saveAndClose() },
                onTogglePreview = { togglePreview() },
                onTogglePin = { togglePin() },
                onToggleArchive = { toggleArchive() }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .centeredMaxWidth(ReadingMaxWidth) // a comfortable line length on a tablet
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding() // keeps the text above the keyboard
        ) {
            // Find in note (opened from the three-dot menu)
            // The bar opens downwards from the top and fades in, and closes the same way
            AnimatedVisibility(
                visible = findOpen,
                enter = expandVertically(Motion.sizeFast()) + fadeIn(Motion.effects()),
                exit = shrinkVertically(Motion.sizeFast()) + fadeOut(Motion.effects())
            ) {
                FindBar(
                    query = findQuery,
                    onQueryChange = {
                        findQuery = it
                        findCurrent = 0
                    },
                    counter = FindInNote.counterLabel(findQuery.isBlank(), findIndex, findMatches.size),
                    hasMatches = findMatches.isNotEmpty(),
                    onPrevious = { findStep(forward = false) },
                    onNext = { findStep(forward = true) },
                    onClose = { closeFind() },
                    focusRequester = findFocus
                )
            }

            // Photos, title, text and voice notes, scrolling together
            EditorPage(
                modifier = Modifier.weight(1f),
                title = title,
                onTitleChange = {
                    title = it
                    viewModel.onTitleChange(it) // saved after a typing pause
                },
                bodyValue = bodyValue,
                onBodyChange = onBodyChange@{
                    // A tap on a box ticks or unticks it. The cursor stays where it was, so the
                    // same box can be tapped again.
                    if (it.text == bodyValue.text && it.selection.collapsed) {
                        val line = MarkdownFormat.tappedCheckLine(
                            it.text, bodyValue.selection.start, it.selection.start
                        )
                        val newText = line?.let { n -> MarkdownFormat.toggleCheck(it.text, n) }
                        if (newText != null) {
                            haptic(HapticKind.TICK)
                            val selection = bodyValue.selection
                            bodyValue = TextFieldValue(newText, selection)
                            viewModel.onBodyChange(newText, selection.start, selection.end)
                            return@onBodyChange
                        }
                    }
                    // Enter inside a list starts the next item (or ends the list on an empty item)
                    val listEdit = if (it.selection.collapsed) {
                        MarkdownFormat.afterNewline(bodyValue.text, it.text, it.selection.start)
                    } else {
                        null
                    }
                    val next = if (listEdit != null) {
                        TextFieldValue(listEdit.text, TextRange(listEdit.selStart, listEdit.selEnd))
                    } else {
                        it
                    }
                    bodyValue = next
                    viewModel.onBodyChange(next.text, next.selection.start, next.selection.end) // saved after a typing pause
                },
                bodyFocus = bodyFocus,
                bodyFocused = bodyFocused,
                onBodyFocusChange = { bodyFocused = it },
                textStyling = textStyling,
                previewMode = previewMode,
                metaText = listOfNotNull(lastEdited, formatNoteStats(stats)).joinToString("\n"),
                onOpenLink = openPreviewLink,
                onOpenNoteLink = openNoteLink,
                onToggleCheck = { lineIndex ->
                    // A tap on a box in the preview ticks or unticks that line of the text. Only
                    // one character changes, so the cursor of the editor stays where it was.
                    MarkdownFormat.toggleCheck(bodyValue.text, lineIndex)?.let { newText ->
                        haptic(HapticKind.TICK)
                        val selection = bodyValue.selection
                        bodyValue = TextFieldValue(newText, selection)
                        viewModel.onBodyChange(newText, selection.start, selection.end)
                    }
                },
                onContinueWriting = continueWriting,
                imageIds = photoIds.orEmpty(),
                compactHeight = compactHeight,
                onOpenImage = { viewerIndex = it },
                audios = audios.orEmpty(),
                voicePlayer = voicePlayer,
                onRemoveAudio = { audioId ->
                    voicePlayer.stopIfCurrent(audioId)
                    pageNoteId?.let { id ->
                        ApplicationScope.scope.launch { NoteAudios.remove(context, id, audioId) }
                    }
                }
            )

            // The "not saved" line, the link button and the bottom bar
            EditorBottomArea(
                saveFailed = saveFailed,
                compactHeight = compactHeight,
                title = title,
                bodyText = bodyValue.text,
                previewMode = previewMode,
                canFormat = bodyFocused,
                formatting = formatOpen && bodyFocused && !previewMode,
                onFormattingChange = { formatOpen = it },
                canUndo = canUndo,
                canRedo = canRedo,
                canDelete = canDelete,
                onUndo = {
                    haptic(HapticKind.TICK)
                    showSnapshot(viewModel.undo())
                },
                onRedo = {
                    haptic(HapticKind.TICK)
                    showSnapshot(viewModel.redo())
                },
                onFind = { findOpen = true },
                onDelete = { deleteAndClose() },
                activeLink = activeLink,
                lastLink = lastLink,
                onBold = { applyFormat(MarkdownFormat::toggleBold) },
                onHeading = { applyFormat(MarkdownFormat::cycleHeading) },
                onBullet = { applyFormat(MarkdownFormat::toggleBullet) },
                onNumbered = { applyFormat(MarkdownFormat::toggleNumbered) },
                onChecklist = { applyFormat(MarkdownFormat::toggleChecklist) },
                onNoteLink = if (linkHost != null) ({ linkPickerOpen = true }) else null,
                activeNoteLink = activeNoteLink,
                onGoToNote = { activeNoteLink?.let { openNoteLink?.invoke(it.name) } },
                onAddPhoto = { photoAdder.open() },
                onRecordVoice = { voiceRecording.start() }
            )
        }
    }

    VoiceRecordingDialog(voiceRecording)

    val viewing = viewerIndex
    if (viewing != null && pageNoteId != null) {
        PhotoViewer(
            imageIds = photoIds.orEmpty(),
            startIndex = viewing,
            onRemove = { imageId ->
                photoScope.launch {
                    val left = NoteImages.remove(context, pageNoteId, imageId)
                    viewModel.imagesChanged(left)
                }
            },
            onDismiss = { viewerIndex = null }
        )
    }

    if (linkPickerOpen && linkHost != null) {
        NoteLinkPickerDialog(
            notes = NoteLockRules.linkable(linkHost.notes, NoteLocks.lockedIds(context)),
            excludeId = note?.id,
            onPick = { name ->
                linkPickerOpen = false
                applyFormat { text, selStart, selEnd -> NoteLinks.insertLink(text, selStart, selEnd, name) }
            },
            onDismiss = { linkPickerOpen = false }
        )
    }
}
