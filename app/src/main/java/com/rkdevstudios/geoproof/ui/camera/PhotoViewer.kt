package com.rkdevstudios.geoproof.ui.camera

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rkdevstudios.geoproof.data.PhotoStore
import com.rkdevstudios.geoproof.ui.theme.MutedSteel
import com.rkdevstudios.geoproof.ui.theme.ObsidianCarbon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The left slot opens the most recent stamped photo straight away, full screen — no grid in
 * between. Swiping moves through the older shots this app saved to Pictures/GeoProof, and
 * nothing else from the phone. The back arrow or the back gesture leaves the viewer completely,
 * back to the camera.
 */
@Composable
fun PhotoViewerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val photos by produceState<List<Uri>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { PhotoStore.all(context) }
    }

    Dialog(
        // Back closes the photo and everything it opened, back to the camera.
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val list = photos
        when {
            list == null -> ViewerNote(text = "LOADING PHOTO", onDismiss = onDismiss)
            list.isEmpty() -> ViewerNote(text = "NO STAMPED PHOTOS YET", onDismiss = onDismiss)
            else -> PhotoPreviewOverlay(
                uris = list,
                initialIndex = 0,
                onDismiss = onDismiss
            )
        }
    }
}

/** Loading or empty state, with the same back arrow as the viewer. */
@Composable
private fun ViewerNote(text: String, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCarbon)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MutedSteel,
            modifier = Modifier.align(Alignment.Center)
        )
        ViewerBackButton(
            onDismiss = onDismiss,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        )
    }
}
