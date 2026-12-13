package com.rkdevstudios.geoproof.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rkdevstudios.geoproof.data.LocationStatus
import com.rkdevstudios.geoproof.data.PhotoStore
import com.rkdevstudios.geoproof.data.StampData
import com.rkdevstudios.geoproof.data.hasLocationPermission
import com.rkdevstudios.geoproof.data.hasPreciseLocationPermission
import com.rkdevstudios.geoproof.openPrivacyPolicy
import com.rkdevstudios.geoproof.render.StampCard
import com.rkdevstudios.geoproof.render.appIconBitmap
import com.rkdevstudios.geoproof.ui.components.GeoProofMark
import com.rkdevstudios.geoproof.ui.theme.EmeraldLock
import com.rkdevstudios.geoproof.ui.theme.GraphiteHairline
import com.rkdevstudios.geoproof.ui.theme.MutedSteel
import com.rkdevstudios.geoproof.ui.theme.ObsidianCarbon
import com.rkdevstudios.geoproof.ui.theme.ObsidianRaised
import com.rkdevstudios.geoproof.ui.theme.PureFrost
import com.rkdevstudios.geoproof.ui.theme.SignalAmber
import com.rkdevstudios.geoproof.ui.theme.SlateGlass
import com.rkdevstudios.geoproof.ui.theme.StampPalette
import com.rkdevstudios.geoproof.ui.theme.WarningCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CameraScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permissions = remember { cameraPermissions() }
    var granted by remember { mutableStateOf(context.hasPermissions(permissions)) }
    var prompted by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = context.hasPermissions(permissions)
        prompted = true
    }

    // Re-check on return from the system settings screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = context.hasPermissions(permissions)
    }

    LaunchedEffect(Unit) {
        if (!context.hasPermissions(permissions)) {
            launcher.launch(permissions.toTypedArray())
        }
    }

    if (granted) {
        CameraContent(modifier)
    } else {
        PermissionGate(
            prompted = prompted,
            onRequest = { launcher.launch(permissions.toTypedArray()) },
            modifier = modifier
        )
    }
}

@Composable
private fun CameraContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val viewModel: CameraViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var locationGranted by remember { mutableStateOf(context.hasLocationPermission()) }
    var locationPrecise by remember { mutableStateOf(context.hasPreciseLocationPermission()) }
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        locationGranted = context.hasLocationPermission()
        locationPrecise = context.hasPreciseLocationPermission()
    }

    LaunchedEffect(Unit) {
        if (!context.hasLocationPermission()) {
            locationLauncher.launch(locationPermissions().toTypedArray())
        }
    }

    LaunchedEffect(locationGranted, locationPrecise) {
        viewModel.onLocationPermissionChanged(locationGranted, locationPrecise)
    }

    // Coming back from settings or the quick-settings tile can change the grant,
    // the precision (Precise/Approximate) and the system switch.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        locationGranted = context.hasLocationPermission()
        locationPrecise = context.hasPreciseLocationPermission()
        viewModel.refreshLocation()
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val controller = remember { CameraController(context) }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var isCapturing by remember { mutableStateOf(false) }
    var thumbnail by remember { mutableStateOf<Bitmap?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedTicks by remember { mutableIntStateOf(0) }
    var noteDialog by remember { mutableStateOf(false) }

    // The left slot shows the last stamped JPEG, found again from disk after a restart.
    var lastPhoto by remember { mutableStateOf<Uri?>(null) }
    // Tapping that slot opens the newest stamped photo full screen, never the camera roll.
    var viewerOpen by remember { mutableStateOf(false) }

    // The live card carries a running clock, so the viewfinder always reads as live.
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    LaunchedEffect(lensFacing) {
        runCatching { controller.bind(lifecycleOwner, previewView, lensFacing) }
            .onFailure { errorMessage = it.message ?: "Camera unavailable" }
    }

    LaunchedEffect(flashMode) {
        controller.applyFlashMode(flashMode)
    }

    LaunchedEffect(Unit) {
        val latest = withContext(Dispatchers.IO) { PhotoStore.latest(context) } ?: return@LaunchedEffect
        // A capture that finished first wins; this only fills an empty slot.
        if (lastPhoto != null) return@LaunchedEffect
        lastPhoto = latest
        thumbnail = withContext(Dispatchers.IO) {
            PhotoStore.decode(context, latest, THUMBNAIL_PX)
        }
    }

    DisposableEffect(Unit) {
        onDispose { controller.unbind() }
    }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            delay(4000)
            errorMessage = null
        }
    }

    LaunchedEffect(savedTicks) {
        if (savedTicks > 0) {
            delay(1800)
            savedTicks = 0
        }
    }

    fun capture() {
        if (isCapturing) return
        isCapturing = true
        scope.launch {
            val uri = runCatching {
                controller.capture(viewModel.stampForCapture(), viewModel.mapForCapture())
            }.getOrNull()
            if (uri != null) {
                PhotoStore.remember(context, uri)
                lastPhoto = uri
                thumbnail = withContext(Dispatchers.IO) {
                    PhotoStore.decode(context, uri, THUMBNAIL_PX)
                }
                savedTicks += 1
            } else {
                errorMessage = "Could not save the photo"
            }
            isCapturing = false
        }
    }

    // The viewer can delete the newest photo, so the slot is read again when it closes.
    fun refreshSlot() {
        scope.launch {
            val latest = withContext(Dispatchers.IO) { PhotoStore.latest(context) }
            lastPhoto = latest
            thumbnail = latest?.let {
                withContext(Dispatchers.IO) { PhotoStore.decode(context, it, THUMBNAIL_PX) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(text = gpsLabel(uiState), color = gpsColor(uiState))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrivacyButton(onClick = { context.openPrivacyPolicy() })
                FlashButton(
                    mode = flashMode,
                    onClick = { flashMode = nextFlashMode(flashMode) }
                )
            }
        }

        // Fixed orientations are ignored on Android 16 large screens, so the column also
        // clears side insets and tightens up when the window is short.
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(bottom = if (landscape) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (uiState.fix != null) {
                MapStampCard(
                    state = uiState,
                    nowMillis = nowMillis,
                    onEditNote = { noteDialog = true }
                )
            } else {
                LiveLocationCard(
                    state = uiState,
                    nowMillis = nowMillis,
                    modifier = Modifier.padding(
                        horizontal = 24.dp,
                        vertical = if (landscape) 12.dp else 24.dp
                    )
                )
            }
            Spacer(Modifier.height(if (landscape) 10.dp else 14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThumbnailSlot(
                    bitmap = thumbnail,
                    onClick = { viewerOpen = true }
                )

                ShutterButton(isCapturing = isCapturing, onClick = { capture() })

                FlipCameraButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                            CameraSelector.LENS_FACING_FRONT
                        } else {
                            CameraSelector.LENS_FACING_BACK
                        }
                    }
                )
            }
        }

        if (savedTicks > 0) {
            Pill(
                modifier = Modifier.align(Alignment.Center),
                background = SlateGlass
            ) {
                Text(
                    text = "STAMPED · SAVED",
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalAmber
                )
            }
        }

        errorMessage?.let { message ->
            Pill(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 96.dp, start = 24.dp, end = 24.dp),
                background = SlateGlass
            ) {
                Text(
                    text = message.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningCoral,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (viewerOpen) {
            PhotoViewerDialog(
                onDismiss = {
                    viewerOpen = false
                    refreshSlot()
                }
            )
        }

        if (noteDialog) {
            NoteDialog(
                note = uiState.note,
                onDismiss = { noteDialog = false },
                onConfirm = {
                    viewModel.onNoteChanged(it)
                    noteDialog = false
                }
            )
        }
    }
}

@Composable
private fun PermissionGate(
    prompted: Boolean,
    onRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Surface(modifier = modifier.fillMaxSize(), color = ObsidianCarbon) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GeoProofMark(Modifier.size(88.dp))
            Spacer(Modifier.height(28.dp))
            Text(
                text = "Camera access required",
                style = MaterialTheme.typography.headlineSmall,
                color = PureFrost,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "GeoProof stamps every photo with the place and time it was taken. " +
                    "Without the camera there is nothing to stamp.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSteel,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))
            PrimaryAction(text = "GRANT ACCESS", onClick = onRequest)
            if (prompted) {
                Spacer(Modifier.height(16.dp))
                TextLink(text = "OPEN SETTINGS") {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            TextLink(text = "PRIVACY POLICY") { context.openPrivacyPolicy() }
        }
    }
}

@Composable
private fun ShutterButton(isCapturing: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .border(2.dp, if (isCapturing) MutedSteel else PureFrost, CircleShape)
            .clickable(enabled = !isCapturing, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(if (isCapturing) GraphiteHairline else SignalAmber)
        )
    }
}

/** The last stamped photo; tapping it opens the stamped-photo gallery. */
@Composable
private fun ThumbnailSlot(bitmap: Bitmap?, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SlateGlass)
            .border(1.dp, GraphiteHairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Last captured photo" },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Last captured photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = "—",
                style = MaterialTheme.typography.labelMedium,
                color = MutedSteel
            )
        }
    }
}

/**
 * The live readout over the viewfinder: where the phone is right now, in the same shape
 * the stamp will engrave. Without a fix it says why, instead of showing stale numbers.
 */
@Composable
private fun LiveLocationCard(
    state: CameraUiState,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val fix = state.fix
    val stamp = StampData(
        latitude = fix?.latitude,
        longitude = fix?.longitude,
        accuracyMeters = fix?.accuracyMeters,
        altitudeMeters = fix?.altitudeMeters,
        headingDegrees = state.headingDegrees,
        address = state.address,
        capturedAtMillis = nowMillis
    )

    val live = fix != null
    val precise = state.locationPrecise
    val accent = when {
        live && !precise -> SignalAmber
        live -> EmeraldLock
        state.locationStatus == LocationStatus.Searching ||
            state.locationStatus == LocationStatus.Idle -> SignalAmber
        else -> WarningCoral
    }
    val status = when {
        live && !precise -> "APPROXIMATE FIX"
        live -> "LIVE FIX"
        state.locationStatus == LocationStatus.Denied -> "LOCATION DENIED"
        state.locationStatus == LocationStatus.Disabled -> "LOCATION OFF"
        state.locationStatus == LocationStatus.Unavailable -> "LOCATION UNAVAILABLE"
        else -> "ACQUIRING GPS"
    }

    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SlateGlass)
            .border(1.dp, GraphiteHairline, shape)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
            if (live && state.headingDegrees != null) {
                Text(
                    text = stamp.headingLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (live) {
            Text(
                text = state.address?.primary ?: stamp.coordinateLine,
                style = MaterialTheme.typography.titleMedium,
                color = PureFrost,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            state.address?.secondary?.let { secondary ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            state.address?.detail?.let { detail ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (state.address != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stamp.coordinateLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedSteel
                )
            }
        } else {
            Text(
                text = noFixNote(state.locationStatus),
                style = MaterialTheme.typography.bodySmall,
                color = MutedSteel
            )
            noFixAction(state.locationStatus)?.let { action ->
                Spacer(Modifier.height(2.dp))
                TextLink(text = action) {
                    context.startActivity(locationSettings(context, state.locationStatus))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Two ends, never a wrapped token: the clock left, the readings right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.US)
                    .format(Date(nowMillis))
                    .uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                maxLines = 1
            )
            if (live) {
                liveReadings(stamp)?.let { readings ->
                    Text(
                        text = readings,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * The live viewfinder card. It mirrors [StampCard] one-to-one — same outer margin,
 * 100.dp map square, 4.dp accent bar and type scale — so the preview matches the JPEG.
 */
@Composable
private fun MapStampCard(
    state: CameraUiState,
    nowMillis: Long,
    onEditNote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fix = state.fix
    val stamp = StampData(
        latitude = fix?.latitude,
        longitude = fix?.longitude,
        accuracyMeters = fix?.accuracyMeters,
        altitudeMeters = fix?.altitudeMeters,
        headingDegrees = state.headingDegrees,
        address = state.address,
        capturedAtMillis = nowMillis,
        note = state.note.takeIf { it.isNotBlank() }
    )

    val address = state.address
    val cityLine = address?.cityOnly ?: "CURRENT POSITION"
    val cityFlag = address?.flag
    val streetLine = listOfNotNull(address?.primary, address?.secondary, address?.detail)
        .filter { it.isNotBlank() }
        .joinToString(", ")
    val accuracyColor = Color(StampPalette.accuracyArgb(fix?.accuracyMeters))
    val context = LocalContext.current
    val appIcon = remember { appIconBitmap(context) }
    val shape = RoundedCornerShape(StampCard.CARD_RADIUS_DP.dp)
    val mapShape = RoundedCornerShape(StampCard.MAP_RADIUS_DP.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = StampCard.OUTER_MARGIN_DP.dp)
            .clip(shape)
            .background(SlateGlass)
            .border(1.dp, GraphiteHairline, shape)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(StampCard.COLUMN_GAP_DP.dp)
    ) {
        Box(
            modifier = Modifier
                .width(StampCard.ACCENT_BAR_DP.dp)
                .fillMaxHeight()
                .background(SignalAmber)
        )

        Box(
            modifier = Modifier
                .padding(top = StampCard.CARD_PAD_DP.dp)
                .size(StampCard.MAP_SIZE_DP.dp)
                .clip(mapShape)
                .background(ObsidianRaised)
                .border(1.dp, GraphiteHairline, mapShape)
        ) {
            val tile = state.mapThumbnail
            if (tile != null) {
                Image(
                    bitmap = tile.asImageBitmap(),
                    contentDescription = "Satellite map of the current location",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                OfflineMapGraphic(Modifier.fillMaxSize())
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    top = 10.dp,
                    end = StampCard.CARD_PAD_DP.dp,
                    bottom = StampCard.CARD_PAD_DP.dp
                ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GEOPROOF",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = StampCard.LABEL_SP.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp
                    ),
                    color = SignalAmber
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val mark = Modifier
                        .size(StampCard.HEADER_ICON_DP.dp)
                        .clip(RoundedCornerShape(3.dp))
                    if (appIcon != null) {
                        Image(
                            bitmap = appIcon.asImageBitmap(),
                            contentDescription = null,
                            modifier = mark
                        )
                    } else {
                        Box(mark.border(1.dp, SignalAmber, RoundedCornerShape(3.dp)))
                    }
                    Text(
                        text = StampCard.APP_NAME,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = StampCard.HEADER_NAME_SP.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp
                        ),
                        color = PureFrost
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cityLine,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = StampCard.CITY_SP.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp
                    ),
                    color = PureFrost,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (cityFlag != null) {
                    Text(
                        text = cityFlag,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = StampCard.CITY_SP.sp,
                            letterSpacing = 0.sp
                        )
                    )
                }
            }
            if (streetLine.isNotEmpty()) {
                Text(
                    text = streetLine,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = StampCard.ADDRESS_SP.sp,
                        letterSpacing = 0.sp
                    ),
                    color = MutedSteel,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stamp.latLongLine,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = StampCard.COORDINATE_SP.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.sp
                ),
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stamp.captureTimestamp,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = StampCard.TIMESTAMP_SP.sp,
                        letterSpacing = 0.sp
                    ),
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = "GPS ${stamp.accuracyLine}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = StampCard.TIMESTAMP_SP.sp,
                        letterSpacing = 0.sp
                    ),
                    color = accuracyColor,
                    maxLines = 1
                )
            }
            Text(
                text = if (state.note.isBlank()) "ADD NOTE" else "Note : ${state.note}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = StampCard.NOTE_SP.sp,
                    letterSpacing = 0.sp
                ),
                color = if (state.note.isBlank()) MutedSteel.copy(alpha = 0.7f) else MutedSteel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onEditNote)
                    .padding(vertical = 2.dp)
            )
        }
    }
}

/** Radar grid and amber pin: the map square when the tile cannot be fetched. */
@Composable
private fun OfflineMapGraphic(modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(Color(0xFF15181D))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val middle = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.40f
            val hairline = 1.dp.toPx()

            repeat(3) { index ->
                drawCircle(
                    color = GraphiteHairline,
                    radius = radius * (index + 1) / 3f,
                    center = middle,
                    style = Stroke(width = hairline)
                )
            }
            drawLine(GraphiteHairline, Offset(middle.x - radius, middle.y), Offset(middle.x + radius, middle.y), hairline)
            drawLine(GraphiteHairline, Offset(middle.x, middle.y - radius), Offset(middle.x, middle.y + radius), hairline)

            val pinRadius = radius * 0.22f
            val pinCenter = Offset(middle.x, middle.y - pinRadius * 0.6f)
            drawCircle(SignalAmber, pinRadius, pinCenter)
            drawCircle(Color(0xFF15181D), pinRadius * 0.42f, pinCenter)
            drawPath(
                Path().apply {
                    moveTo(middle.x - pinRadius * 0.55f, middle.y + pinRadius * 0.15f)
                    lineTo(middle.x, middle.y + pinRadius * 1.3f)
                    lineTo(middle.x + pinRadius * 0.55f, middle.y + pinRadius * 0.15f)
                    close()
                },
                SignalAmber
            )
            drawLine(
                color = SignalAmber,
                start = Offset(middle.x, middle.y - radius),
                end = Offset(middle.x, middle.y - radius * 0.8f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun NoteDialog(
    note: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(note) { mutableStateOf(note) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianRaised,
        titleContentColor = PureFrost,
        textContentColor = MutedSteel,
        title = { Text("Note for the stamp", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 120) text = it },
                placeholder = { Text("Site inspection, block, visit purpose…") },
                maxLines = 3
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }) {
                Text("SAVE", color = SignalAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = MutedSteel)
            }
        }
    )
}

/** `ALT 920 m   ·   ±4 m`, only the readings the fix actually has. */
private fun liveReadings(stamp: StampData): String? = listOfNotNull(
    stamp.altitudeMeters?.let { "ALT ${stamp.altitudeLine}" },
    stamp.accuracyMeters?.let { stamp.accuracyLine }
).takeIf { it.isNotEmpty() }?.joinToString("   ·   ")

/** `02 DEC 2026, 21:32:16   ·   ALT 920 m   ·   ±4 m`, ticking with the clock. */
private fun liveMeta(stamp: StampData, nowMillis: Long): String = buildList {
    add(SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.US).format(Date(nowMillis)).uppercase(Locale.US))
    if (stamp.altitudeMeters != null) add("ALT ${stamp.altitudeLine}")
    if (stamp.accuracyMeters != null) add(stamp.accuracyLine)
}.joinToString("   ·   ")

/** A way out of a refused or switched-off location, instead of a dead end. */
private fun noFixAction(status: LocationStatus): String? = when (status) {
    LocationStatus.Denied -> "ALLOW LOCATION"
    LocationStatus.Disabled -> "TURN ON LOCATION"
    else -> null
}

private fun locationSettings(context: Context, status: LocationStatus): Intent =
    if (status == LocationStatus.Denied) {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
    } else {
        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }

private fun noFixNote(status: LocationStatus): String = when (status) {
    LocationStatus.Denied -> "Location permission is off. Allow it so the stamp can carry the place."
    LocationStatus.Disabled -> "Device location is off. Turn it on so the stamp can carry the place."
    LocationStatus.Unavailable -> "No location provider is responding right now."
    else -> "Waiting for a high-accuracy fix from the GPS."
}

/** Flash state as a bolt: solid on, hairline auto, struck through off. */
@Composable
private fun FlashButton(mode: Int, onClick: () -> Unit) {
    val accent = if (mode == ImageCapture.FLASH_MODE_OFF) MutedSteel else SignalAmber

    Pill(
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics { contentDescription = flashDescription(mode) },
        background = SlateGlass
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val bolt = Path().apply {
                moveTo(size.width * 0.62f, 0f)
                lineTo(size.width * 0.18f, size.height * 0.54f)
                lineTo(size.width * 0.44f, size.height * 0.54f)
                lineTo(size.width * 0.36f, size.height)
                lineTo(size.width * 0.82f, size.height * 0.42f)
                lineTo(size.width * 0.54f, size.height * 0.42f)
                close()
            }
            val outline = Stroke(width = size.width * 0.08f, join = StrokeJoin.Round)

            when (mode) {
                ImageCapture.FLASH_MODE_ON -> drawPath(bolt, accent)
                ImageCapture.FLASH_MODE_AUTO -> drawPath(bolt, accent, style = outline)
                else -> {
                    drawPath(bolt, accent, style = outline)
                    drawLine(
                        color = accent,
                        start = Offset(size.width * 0.08f, size.height * 0.10f),
                        end = Offset(size.width * 0.92f, size.height * 0.90f),
                        strokeWidth = size.width * 0.08f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/** Two facing arrows: the one control that swaps which way the camera looks. */
@Composable
private fun FlipCameraButton(onClick: () -> Unit) {
    Pill(
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Flip camera" },
        background = SlateGlass
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val shaft = w * 0.09f

            drawLine(PureFrost, Offset(w * 0.16f, h * 0.32f), Offset(w * 0.72f, h * 0.32f), shaft, StrokeCap.Round)
            drawPath(
                Path().apply {
                    moveTo(w * 0.70f, h * 0.12f)
                    lineTo(w * 0.96f, h * 0.32f)
                    lineTo(w * 0.70f, h * 0.52f)
                    close()
                },
                PureFrost
            )

            drawLine(PureFrost, Offset(w * 0.84f, h * 0.68f), Offset(w * 0.28f, h * 0.68f), shaft, StrokeCap.Round)
            drawPath(
                Path().apply {
                    moveTo(w * 0.30f, h * 0.48f)
                    lineTo(w * 0.04f, h * 0.68f)
                    lineTo(w * 0.30f, h * 0.88f)
                    close()
                },
                PureFrost
            )
        }
    }
}

/** `i` glyph: the app's info control, which opens the privacy policy. */
@Composable
private fun PrivacyButton(onClick: () -> Unit) {
    Pill(
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Privacy policy" },
        background = SlateGlass
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val ink = w * 0.075f

            drawCircle(
                color = PureFrost,
                radius = w * 0.38f,
                center = Offset(w / 2f, h / 2f),
                style = Stroke(width = ink)
            )
            drawCircle(
                color = PureFrost,
                radius = ink * 0.9f,
                center = Offset(w / 2f, h * 0.30f)
            )
            drawLine(
                color = PureFrost,
                start = Offset(w / 2f, h * 0.47f),
                end = Offset(w / 2f, h * 0.71f),
                strokeWidth = ink,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Pill(background = SlateGlass) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun Pill(
    modifier: Modifier = Modifier,
    background: Color,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, GraphiteHairline, shape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}

@Composable
private fun PrimaryAction(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SignalAmber)
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = ObsidianCarbon
        )
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MutedSteel,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

private fun cameraPermissions(): List<String> = buildList {
    add(Manifest.permission.CAMERA)
    // Scoped storage arrived with Android 10; older devices still need the legacy write grant.
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
}

private fun locationPermissions(): List<String> = listOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

/** `GPS  ±4 m` once locked; otherwise why there is no reading. */
private fun gpsLabel(state: CameraUiState): String {
    val accuracy = state.fix?.accuracyMeters
    if (accuracy != null) {
        // An approximate grant reports kilometres; keep the pill one short token.
        val reading = if (accuracy >= 1_000f) {
            "${(accuracy / 1_000f).roundToInt()} km"
        } else {
            "${accuracy.roundToInt()} m"
        }
        return "GPS  ±$reading"
    }
    if (state.fix != null) return "GPS  LOCKED"

    return when (state.locationStatus) {
        LocationStatus.Denied -> "GPS  DENIED"
        LocationStatus.Disabled -> "GPS  OFF"
        LocationStatus.Unavailable -> "GPS  N/A"
        else -> "GPS  ACQUIRING"
    }
}

/** Emerald under 10 m, amber under 50 m, coral beyond that. */
private fun gpsColor(state: CameraUiState): Color {
    val accuracy = state.fix?.accuracyMeters
    if (accuracy != null) {
        return when {
            accuracy <= 10f -> EmeraldLock
            accuracy <= 50f -> SignalAmber
            else -> WarningCoral
        }
    }
    if (state.fix != null) return SignalAmber

    return when (state.locationStatus) {
        LocationStatus.Denied, LocationStatus.Disabled -> WarningCoral
        else -> MutedSteel
    }
}

private fun Context.hasPermissions(permissions: List<String>): Boolean = permissions.all {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

private fun flashDescription(mode: Int): String = when (mode) {
    ImageCapture.FLASH_MODE_ON -> "Flash on"
    ImageCapture.FLASH_MODE_OFF -> "Flash off"
    else -> "Flash auto"
}

private fun nextFlashMode(mode: Int): Int = when (mode) {
    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
    else -> ImageCapture.FLASH_MODE_AUTO
}

private const val THUMBNAIL_PX = 96
