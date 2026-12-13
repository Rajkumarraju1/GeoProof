package com.rkdevstudios.geoproof.ui.camera

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rkdevstudios.geoproof.data.PhotoStore
import com.rkdevstudios.geoproof.data.StampData
import com.rkdevstudios.geoproof.data.StaticMapRepository
import com.rkdevstudios.geoproof.render.PhotoProcessor
import com.rkdevstudios.geoproof.render.OriginalStore
import com.rkdevstudios.geoproof.render.StampCompositor
import com.rkdevstudios.geoproof.render.appIconBitmap
import com.rkdevstudios.geoproof.ui.theme.MutedSteel
import com.rkdevstudios.geoproof.ui.theme.ObsidianCarbon
import com.rkdevstudios.geoproof.ui.theme.PureFrost
import com.rkdevstudios.geoproof.ui.theme.SignalAmber
import com.rkdevstudios.geoproof.ui.theme.WarningCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full screen over the camera: the stamped JPEGs as they were burned into the photo, not the
 * viewfinder overlay. Swipe sideways for the next or previous one, pinch or double-tap to zoom
 * and drag to pan while zoomed. A single tap does nothing, so a swipe never closes it by
 * accident. The back arrow (or the back gesture) leaves the viewer, back to the camera. Share
 * sends the photo on screen to another app and Delete removes it from the album.
 *
 * The photo keeps its whole frame (`ContentScale.Fit`) on a solid black canvas, so the dark
 * glass controls read as floating panels over black.
 *
 * Edit opens a dark glass sheet over the photo: change the note, switch the clock between
 * 12h and 24h, then save. The capture moment is never touched, and the result is written as
 * a new gallery copy so the photo on screen stays exactly as it was. A photo saved before
 * the stamp data was stored in its EXIF has nothing to redraw, so the sheet says so.
 */
@Composable
fun PhotoPreviewOverlay(
    uris: List<Uri>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    /** Optional host hook. When null the viewer opens its own editor sheet. */
    onEdit: ((Uri) -> Unit)? = null
) {
    if (uris.isEmpty()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // A local copy so a deleted photo leaves the pager at once.
    val items = remember(uris) { mutableStateListOf<Uri>().apply { addAll(uris) } }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, uris.lastIndex)
    ) { items.size }
    // A zoomed photo keeps its own panning, so the pager only swipes at normal size.
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState.currentPage) { zoomed = false }

    // The editor sheet and its save state.
    var editTarget by remember { mutableStateOf<EditTarget?>(null) }
    var editSaving by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf<String?>(null) }

    fun openEditor(uri: Uri) {
        if (onEdit != null) {
            onEdit.invoke(uri)
            return
        }
        scope.launch {
            val stamp = withContext(Dispatchers.IO) { PhotoProcessor.readStamp(context, uri) }
            editError = null
            editTarget = EditTarget(uri, stamp)
        }
    }

    fun saveEdit(target: EditTarget, note: String, use24Hour: Boolean) {
        val previous = target.stamp ?: return
        if (editSaving) return
        editSaving = true
        editError = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    // The capture moment stays frozen; only the note and the clock style change.
                    // rawFile travels on, so the next edit uses the same clean frame.
                    val edited = previous.copy(
                        note = note.trim().takeIf { it.isNotEmpty() },
                        use24Hour = use24Hour
                    )
                    val map = if (previous.hasFix) {
                        runCatching {
                            StaticMapRepository().tile(previous.latitude!!, previous.longitude!!)
                        }.getOrNull()
                    } else {
                        null
                    }
                    val stamped = StampCompositor.restamp(
                        context = context,
                        previous = previous,
                        data = edited,
                        map = map,
                        icon = appIconBitmap(context),
                    ) {
                        PhotoStore.decode(context, target.uri, EDIT_MAX_PX)
                    }
                    try {
                        PhotoProcessor.save(context, stamped, edited)
                    } finally {
                        stamped.recycle()
                    }
                }
            }
            editSaving = false
            result.onSuccess { saved ->
                PhotoStore.remember(context, saved)
                // The new copy is the newest photo, so it sits at the head of the list.
                items.add(0, saved)
                editTarget = null
                pagerState.animateScrollToPage(0)
            }.onFailure {
                editError = "Could not save the edited copy"
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !zoomed,
            key = { items[it].toString() }
        ) { page ->
            ZoomablePhoto(
                uri = items[page],
                onZoomChanged = { zoomed = it }
            )
        }

        // The controls alone clear the status bar, the navigation bar and the cutouts.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            ViewerBackButton(
                onDismiss = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            )

            ViewerActionBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                onShare = { items.getOrNull(pagerState.currentPage)?.let { sharePhoto(context, it) } },
                onDelete = {
                    val index = pagerState.currentPage
                    val target = items.getOrNull(index)
                    if (target != null) {
                        scope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                // Read the clean frame's name before the entry is gone.
                                val cleanName = PhotoProcessor.readStamp(context, target)?.rawFile
                                if (PhotoStore.delete(context, target)) {
                                    OriginalStore.deleteIfUnused(context, cleanName)
                                    true
                                } else {
                                    false
                                }
                            }
                            if (removed) {
                                items.removeAt(index)
                                if (items.isEmpty()) {
                                    onDismiss()
                                } else {
                                    pagerState.animateScrollToPage(index.coerceAtMost(items.lastIndex))
                                }
                            }
                        }
                    }
                },
                onEdit = {
                    items.getOrNull(pagerState.currentPage)?.let(::openEditor)
                }
            )

            val target = editTarget
            if (target != null) {
                EditStampSheet(
                    stamp = target.stamp,
                    saving = editSaving,
                    error = editError,
                    onCancel = {
                        editTarget = null
                        editError = null
                    },
                    onSave = { note, use24Hour -> saveEdit(target, note, use24Hour) }
                )
            }
        }
    }
}

/** The photo being edited, with the stamp values read back from its EXIF (null when absent). */
private data class EditTarget(val uri: Uri, val stamp: StampData?)

/** The round back arrow over the dark photo, shared with the loading and empty note. */
@Composable
fun ViewerBackButton(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = CircleShape

    Box(
        modifier = modifier
            .size(44.dp)
            .glassPanel(shape = shape)
            .tapOnly(onDismiss)
            .semantics { contentDescription = "Back to camera" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val stroke = 2.dp.toPx()
            drawLine(PureFrost, Offset(w * 0.6f, h * 0.2f), Offset(w * 0.3f, h * 0.5f), stroke, StrokeCap.Round)
            drawLine(PureFrost, Offset(w * 0.3f, h * 0.5f), Offset(w * 0.6f, h * 0.8f), stroke, StrokeCap.Round)
            drawLine(PureFrost, Offset(w * 0.3f, h * 0.5f), Offset(w * 0.8f, h * 0.5f), stroke, StrokeCap.Round)
        }
    }
}

/** Share, Delete and Edit under the photo. */
@Composable
private fun ViewerActionBar(
    modifier: Modifier = Modifier,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(shape = shape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ViewerAction("Share", ActionKind.SHARE, PureFrost, onShare, Modifier.weight(1f))
        ViewerAction("Delete", ActionKind.DELETE, WarningCoral, onDelete, Modifier.weight(1f))
        ViewerAction("Edit", ActionKind.EDIT, PureFrost, onEdit, Modifier.weight(1f))
    }
}

@Composable
private fun ViewerAction(
    label: String,
    kind: ActionKind,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .tapOnly(onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val w = size.width
            val h = size.height
            val stroke = 2.dp.toPx()
            when (kind) {
                ActionKind.SHARE -> {
                    val dot = w * 0.13f
                    drawCircle(tint, radius = dot, center = Offset(w * 0.22f, h * 0.5f))
                    drawCircle(tint, radius = dot, center = Offset(w * 0.78f, h * 0.2f))
                    drawCircle(tint, radius = dot, center = Offset(w * 0.78f, h * 0.8f))
                    drawLine(tint, Offset(w * 0.34f, h * 0.44f), Offset(w * 0.66f, h * 0.27f), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.34f, h * 0.56f), Offset(w * 0.66f, h * 0.73f), stroke, StrokeCap.Round)
                }

                ActionKind.DELETE -> {
                    drawLine(tint, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.84f, h * 0.28f), stroke, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.4f, h * 0.18f), Offset(w * 0.6f, h * 0.18f), stroke, StrokeCap.Round)
                    val body = Path().apply {
                        moveTo(w * 0.27f, h * 0.34f)
                        lineTo(w * 0.33f, h * 0.84f)
                        lineTo(w * 0.67f, h * 0.84f)
                        lineTo(w * 0.73f, h * 0.34f)
                    }
                    drawPath(
                        path = body,
                        color = tint,
                        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                ActionKind.EDIT -> {
                    val pencil = Path().apply {
                        moveTo(w * 0.22f, h * 0.8f)
                        lineTo(w * 0.28f, h * 0.6f)
                        lineTo(w * 0.64f, h * 0.22f)
                        lineTo(w * 0.78f, h * 0.36f)
                        lineTo(w * 0.42f, h * 0.74f)
                        close()
                    }
                    drawPath(
                        path = pencil,
                        color = tint,
                        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * The edit sheet: a dark glass panel over a dimmed photo. Only the note and the clock style
 * can change; the capture moment and the fix stay as they were. The result is a new copy.
 */
@Composable
private fun EditStampSheet(
    stamp: StampData?,
    saving: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onSave: (note: String, use24Hour: Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    var note by remember(stamp) { mutableStateOf(stamp?.note.orEmpty()) }
    var use24Hour by remember(stamp) { mutableStateOf(stamp?.use24Hour ?: false) }
    val preview = stamp?.copy(note = note, use24Hour = use24Hour)?.captureTimestamp.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .swallowGestures()
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(16.dp)
                .glassPanel(shape)
                .padding(20.dp)
        ) {
            Text(
                text = "EDIT PHOTO",
                style = MaterialTheme.typography.labelSmall,
                color = SignalAmber
            )
            Spacer(Modifier.height(8.dp))

            if (stamp == null) {
                Text(
                    text = "This photo has no stamp data to edit. Edit works on photos taken after this update.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel
                )
                Spacer(Modifier.height(20.dp))
                EditPill("CLOSE", onClick = onCancel)
                return@Column
            }

            Text(
                text = "A new copy is saved. The original photo stays in the gallery.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSteel
            )
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(MAX_NOTE_CHARS) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("NOTE", style = MaterialTheme.typography.labelSmall) },
                textStyle = MaterialTheme.typography.bodyMedium,
                minLines = 2,
                maxLines = 3,
                enabled = !saving,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = PureFrost,
                    unfocusedTextColor = PureFrost,
                    disabledTextColor = PureFrost.copy(alpha = 0.6f),
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    cursorColor = SignalAmber,
                    focusedBorderColor = SignalAmber.copy(alpha = 0.7f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    focusedLabelColor = MutedSteel,
                    unfocusedLabelColor = MutedSteel
                )
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = "CLOCK FORMAT",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditPill(
                    label = "12 HOUR",
                    selected = !use24Hour,
                    enabled = !saving,
                    onClick = { use24Hour = false }
                )
                EditPill(
                    label = "24 HOUR",
                    selected = use24Hour,
                    enabled = !saving,
                    onClick = { use24Hour = true }
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = preview,
                style = MaterialTheme.typography.labelSmall,
                color = PureFrost
            )

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningCoral
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
            ) {
                EditPill(
                    label = "CANCEL",
                    enabled = !saving,
                    onClick = onCancel
                )
                EditPill(
                    label = if (saving) "SAVING…" else "SAVE COPY",
                    selected = true,
                    enabled = !saving,
                    onClick = { onSave(note, use24Hour) }
                )
            }
        }
    }
}

/** One dark glass pill in the edit sheet; [selected] is the amber state. */
@Composable
private fun EditPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) SignalAmber.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f)
            )
            .border(
                1.dp,
                if (selected) SignalAmber.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.18f),
                shape
            )
            .tapOnly { if (enabled) onClick() }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = when {
                selected -> SignalAmber
                enabled -> PureFrost
                else -> MutedSteel
            }
        )
    }
}

/**
 * Keeps the pager under the sheet from swiping. A child still gets its press first, so the
 * field and the pills above this layer keep working.
 */
private fun Modifier.swallowGestures(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { if (it.pressed) it.consume() }
            if (event.changes.none { it.pressed }) break
        }
    }
}

private enum class ActionKind { SHARE, DELETE, EDIT }

/**
 * Sculpted dark glass for a control: a translucent slate base, a soft top-down sheen and a
 * vertical specular rim that catches the light on the top edge. It sits on a solid black
 * canvas, so nothing from the photo shows through. Icons and labels are drawn on top, sharp.
 */
@Composable
private fun Modifier.glassPanel(shape: Shape): Modifier {
    val sheen = remember {
        Brush.verticalGradient(listOf(GlassSheenTop, GlassSheenBottom))
    }
    val rim = remember {
        Brush.verticalGradient(listOf(GlassRimTop, GlassRimBottom))
    }

    return this
        .clip(shape)
        .background(GlassBase)
        .drawBehind { drawRect(sheen) }
        .border(BorderStroke(1.dp, rim), shape)
}

private val GlassBase = Color(0xFF141820).copy(alpha = 0.78f)
private val GlassSheenTop = Color.White.copy(alpha = 0.16f)
private val GlassSheenBottom = Color.White.copy(alpha = 0.03f)
private val GlassRimTop = Color.White.copy(alpha = 0.34f)
private val GlassRimBottom = Color.White.copy(alpha = 0.08f)

/**
 * A plain tap detector. The pager sits under these controls and would swallow a `clickable`, so
 * the tap is read from the raw pointer stream: press and release inside the box, no drag.
 */
private fun Modifier.tapOnly(onTap: () -> Unit): Modifier = pointerInput(onTap) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var isTap = true
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.none { it.pressed }) break
            if ((event.changes[0].position - down.position).getDistance() >
                viewConfiguration.touchSlop
            ) {
                isTap = false
            }
        }
        if (isTap) onTap()
    }
}

/** Hands the photo on screen to another app, with read access for that app only. */
private fun sharePhoto(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** One page: the decoded photo with pinch, double-tap and drag-when-zoomed. */
@Composable
private fun ZoomablePhoto(
    uri: Uri,
    onZoomChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val photo by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { PhotoStore.decode(context, uri, PREVIEW_MAX_PX) }
    }

    var scale by remember(uri) { mutableFloatStateOf(NORMAL_SCALE) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var viewport by remember(uri) { mutableStateOf(Size.Zero) }
    var lastTapAt by remember(uri) { mutableLongStateOf(0L) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewport = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(uri) {
                // One handler for every touch so the pager's swipe, the pinch, the pan and the
                // double-tap can never fight over the same gesture. A drag is never a tap.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var pinched = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break

                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        if (pressed > 1) pinched = true
                        moved = moved || pan.getDistance() > viewConfiguration.touchSlop

                        // Single finger at normal size belongs to the pager's swipe.
                        if (pressed < 2 && scale <= NORMAL_SCALE) continue

                        val next = (scale * zoom).coerceIn(NORMAL_SCALE, MAX_SCALE)
                        scale = next
                        val maxX = viewport.width * (next - 1f) / 2f
                        val maxY = viewport.height * (next - 1f) / 2f
                        offset = if (next <= NORMAL_SCALE) {
                            Offset.Zero
                        } else {
                            Offset(
                                (offset.x + pan.x).coerceIn(-maxX, maxX),
                                (offset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        }
                        onZoomChanged(next > NORMAL_SCALE)
                        event.changes.forEach { it.consume() }
                    }

                    if (moved || pinched) {
                        lastTapAt = 0L
                    } else {
                        val now = SystemClock.uptimeMillis()
                        val doubleTap = now - lastTapAt <= DOUBLE_TAP_TIMEOUT_MS
                        lastTapAt = if (doubleTap) 0L else now
                        if (doubleTap) {
                            val zoomIn = scale <= NORMAL_SCALE
                            scale = if (zoomIn) DOUBLE_TAP_SCALE else NORMAL_SCALE
                            offset = Offset.Zero
                            onZoomChanged(zoomIn)
                        }
                    }
                }
            }
    ) {
        val bitmap = photo
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Stamped photo preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        } else {
            Text(
                text = "LOADING PHOTO",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

/** Big enough to read the burned card, small enough to decode on any phone. */
private const val PREVIEW_MAX_PX = 2048

/** The edit re-stamps from a full-size decode, so the new copy keeps the detail. */
private const val EDIT_MAX_PX = 4096

/** The same note limit the camera screen uses. */
private const val MAX_NOTE_CHARS = 120

private const val NORMAL_SCALE = 1f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val MAX_SCALE = 4f
private const val DOUBLE_TAP_TIMEOUT_MS = 300L
