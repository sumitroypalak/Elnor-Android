@file:OptIn(ExperimentalMaterial3Api::class)

package com.elnor.app

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Photos in a note: the picture button, the row of small pictures on the note page, and the full
// screen viewer. The photos are kept apart from the text (see NoteImages), so nothing here changes
// the text of the note.

/** The "Add photo" button: a picture frame with a hill and a sun. Drawn here (material-icons-core has no such icon). */
val PhotoIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Photo",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // The frame
            moveTo(6f, 4f)
            lineTo(18f, 4f)
            curveTo(19.1f, 4f, 20f, 4.9f, 20f, 6f)
            lineTo(20f, 18f)
            curveTo(20f, 19.1f, 19.1f, 20f, 18f, 20f)
            lineTo(6f, 20f)
            curveTo(4.9f, 20f, 4f, 19.1f, 4f, 18f)
            lineTo(4f, 6f)
            curveTo(4f, 4.9f, 4.9f, 4f, 6f, 4f)
            close()
            // The hills
            moveTo(4f, 16f)
            lineTo(9f, 11f)
            lineTo(14f, 16f)
            lineTo(16f, 14f)
            lineTo(20f, 18f)
        }
        // The sun
        path(fill = SolidColor(Color.Black)) {
            moveTo(16.5f, 8.5f)
            curveTo(16.5f, 9.33f, 15.83f, 10f, 15f, 10f)
            curveTo(14.17f, 10f, 13.5f, 9.33f, 13.5f, 8.5f)
            curveTo(13.5f, 7.67f, 14.17f, 7f, 15f, 7f)
            curveTo(15.83f, 7f, 16.5f, 7.67f, 16.5f, 8.5f)
            close()
        }
    }.build()
}

/** The image ids of the note, or null until they are read from the database (and always for a null id). */
@Composable
internal fun rememberNoteImageIds(noteId: Long?): List<String>? {
    val context = LocalContext.current.applicationContext
    val flow = remember(noteId) {
        if (noteId == null) flowOf(null) else NoteImages.observe(context, noteId).map<List<String>, List<String>?> { it }
    }
    return flow.collectAsState(initial = null).value
}

/** One photo, decrypted and drawn. A grey box shows while it loads (or when it cannot be read). */
@Composable
internal fun EncryptedImage(
    imageId: String,
    maxEdge: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, imageId, maxEdge) {
        value = withContext(Dispatchers.IO) { ImageStore.load(context, imageId, maxEdge)?.asImageBitmap() }
    }
    val shown = bitmap
    if (shown != null) {
        Image(shown, contentDescription = "Photo", modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)))
    }
}

/** The small pictures of a note, side by side. A tap on one calls [onOpen] with its place in the row. */
@Composable
internal fun NoteImagesRow(
    imageIds: List<String>,
    compact: Boolean,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val size = if (compact) 72.dp else 96.dp
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(imageIds, key = { _, id -> id }) { index, id ->
            EncryptedImage(
                imageId = id,
                maxEdge = 384,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpen(index) }
            )
        }
    }
}

/**
 * The pictures of a note on the whole screen. Swipe sideways for the next one, double tap to zoom in
 * and out (drag to move a zoomed picture). The bin button asks, then calls [onRemove].
 */
@Composable
internal fun PhotoViewer(
    imageIds: List<String>,
    startIndex: Int,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (imageIds.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, imageIds.lastIndex)) { imageIds.size }
    var zoomed by remember { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = !zoomed,
                modifier = Modifier.fillMaxSize(),
                key = { imageIds.getOrElse(it) { "gone$it" } }
            ) { page ->
                ZoomablePhoto(
                    imageId = imageIds.getOrElse(page) { return@HorizontalPager },
                    onZoomChange = { zoomed = it }
                )
            }
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp)
            ) {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Text(
                        "${pager.currentPage + 1} / ${imageIds.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    IconButton(onClick = { confirmRemove = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove photo", tint = Color.White)
                    }
                }
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove this photo?") },
            text = { Text("It is taken out of this note and cannot be brought back.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    imageIds.getOrNull(pager.currentPage)?.let(onRemove)
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ZoomablePhoto(imageId: String, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val zoomChanged by rememberUpdatedState(onZoomChange)
    LaunchedEffect(scale) { zoomChanged(scale > 1f) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                })
            }
            .pointerInput(scale) {
                if (scale > 1f) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val maxX = box.width * (scale - 1f) / 2f
                        val maxY = box.height * (scale - 1f) / 2f
                        offset = Offset(
                            (offset.x + drag.x).coerceIn(-maxX, maxX),
                            (offset.y + drag.y).coerceIn(-maxY, maxY)
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        EncryptedImage(
            imageId = imageId,
            maxEdge = ImageStore.MAX_EDGE,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

/** What the page needs to add photos: [open] asks "Take photo or choose from the gallery?". */
internal class PhotoAdder(val open: () -> Unit)

/**
 * The way to add photos to the note [noteId]: [PhotoAdder.open] shows the question, the camera or the
 * photo picker of the phone does the rest, and [onChanged] gets the new number of photos. Neither
 * needs a permission: the camera app takes the picture, the photo picker only hands over what the
 * user chose. The picture is made smaller and encrypted at once ([ImageStore]).
 */
@Composable
internal fun rememberPhotoAdder(noteId: Long?, onChanged: (Int) -> Unit): PhotoAdder {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentNoteId by rememberUpdatedState(noteId)
    val currentOnChanged by rememberUpdatedState(onChanged)
    var chooserOpen by rememberSaveable { mutableStateOf(false) }
    // The file the camera app writes to. Kept across a restart of the app process: a phone that is
    // short of memory may close Elnor while the camera app is open.
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun toast(message: String) =
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()

    fun importPhoto(uri: Uri, thenDelete: File?) {
        val id = currentNoteId
        scope.launch {
            try {
                if (id == null) {
                    toast("Could not add the photo")
                    return@launch
                }
                when (val result = NoteImages.add(context, id, uri)) {
                    is AddPhotoResult.Added -> currentOnChanged(result.count)
                    AddPhotoResult.TooMany ->
                        toast("A note can have up to ${NoteImages.MAX_PER_NOTE} photos")
                    AddPhotoResult.Failed -> toast("Could not add the photo")
                }
            } finally {
                thenDelete?.delete() // the camera's plain copy must not stay behind
            }
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importPhoto(uri, null)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val path = cameraPath
        cameraPath = null
        if (path != null) {
            val file = File(path)
            if (taken && file.isFile) importPhoto(Uri.fromFile(file), file) else file.delete()
        }
    }

    fun takePhoto() {
        val folder = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(folder, "photo_${System.currentTimeMillis()}.jpg")
        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: IllegalArgumentException) {
            toast("Could not start the camera")
            return
        }
        cameraPath = file.absolutePath
        AppLock.expectExternalScreen() // the camera is not "leaving" Elnor
        try {
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            cameraPath = null
            toast("No camera app found")
        }
    }

    fun choosePhoto() {
        AppLock.expectExternalScreen() // the photo picker is not "leaving" Elnor
        try {
            pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: Exception) {
            toast("No photo picker found")
        }
    }

    if (chooserOpen) {
        AlertDialog(
            onDismissRequest = { chooserOpen = false },
            title = { Text("Add photo") },
            text = {
                Column {
                    Text(
                        "Take photo",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                chooserOpen = false
                                takePhoto()
                            }
                            .padding(vertical = 14.dp)
                    )
                    Text(
                        "Choose from gallery",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                chooserOpen = false
                                choosePhoto()
                            }
                            .padding(vertical = 14.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooserOpen = false }) { Text("Cancel") } }
        )
    }
    return remember { PhotoAdder(open = { chooserOpen = true }) }
}
