package com.rkdevstudios.geoproof.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.rkdevstudios.geoproof.data.StampData
import com.rkdevstudios.geoproof.render.PhotoProcessor
import com.rkdevstudios.geoproof.render.OriginalStore
import com.rkdevstudios.geoproof.render.StampCompositor
import com.rkdevstudios.geoproof.render.appIconBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Owns the CameraX use cases for the camera screen: binding the viewfinder, exposing the
 * flash mode, and burning the stamp into each capture before it reaches the gallery.
 */
class CameraController(private val context: Context) {

    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var flashMode: Int = ImageCapture.FLASH_MODE_AUTO

    /** The launcher icon burnt beside the app name in the card header. */
    private val stampIcon: Bitmap? by lazy { appIconBitmap(context) }

    /** Binds preview + still capture for [lensFacing] to the screen lifecycle. */
    suspend fun bind(lifecycleOwner: LifecycleOwner, previewView: PreviewView, lensFacing: Int) {
        val cameraProvider = context.awaitCameraProvider()

        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(flashMode)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        // The stamp is legible on ~12 MP; asking for the sensor's maximum
                        // puts a 50 MP frame plus its stamped copy outside a phone's heap.
                        ResolutionStrategy(
                            Size(MAX_CAPTURE_WIDTH, MAX_CAPTURE_HEIGHT),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()
            )
            .build()

        val preview = Preview.Builder().build().apply {
            setSurfaceProvider(previewView.surfaceProvider)
        }

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        withContext(Dispatchers.Main.immediate) {
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
        }

        provider = cameraProvider
        imageCapture = capture
    }

    fun applyFlashMode(mode: Int) {
        flashMode = mode
        imageCapture?.flashMode = mode
    }

    fun unbind() {
        provider?.unbindAll()
    }

    /**
     * Captures a still, burns [stamp] into the full-resolution frame, and publishes the
     * result to Pictures/GeoProof. The clean frame is kept in app-private storage first, so
     * an edit later can redraw the card without cropping or moving anything. The raw camera
     * file only ever lives in the cache directory.
     */
    suspend fun capture(
        stamp: StampData,
        map: Bitmap?,
    ): Uri =
        withContext(Dispatchers.IO) {
            val capture = imageCapture ?: error("Camera is still starting")
            val raw = File.createTempFile("geoproof_raw_", ".jpg", context.cacheDir)
            try {
                captureTo(capture, raw)

                val photo = PhotoProcessor.read(raw) ?: error("Could not read the captured photo")
                // Stored before the stamp is burnt in, so it stays clean.
                val cleanName = OriginalStore.save(context, photo)
                val recorded = if (cleanName != null) {
                    stamp.copy(rawFile = cleanName)
                } else {
                    stamp
                }
                val stamped = StampCompositor.stamp(photo, recorded, map, stampIcon)
                if (stamped !== photo) photo.recycle()

                try {
                    PhotoProcessor.save(context, stamped, recorded)
                } finally {
                    stamped.recycle()
                }
            } finally {
                raw.delete()
            }
        }

    private suspend fun captureTo(capture: ImageCapture, file: File) {
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        suspendCancellableCoroutine<Unit> { continuation ->
            capture.takePicture(
                options,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (continuation.isActive) continuation.resume(Unit)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (continuation.isActive) continuation.resumeWithException(exception)
                    }
                }
            )
        }
    }
}

private const val MAX_CAPTURE_WIDTH = 4000
private const val MAX_CAPTURE_HEIGHT = 3000

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                try {
                    val provider = future.get()
                    if (continuation.isActive) continuation.resume(provider)
                } catch (throwable: Throwable) {
                    if (continuation.isActive) continuation.resumeWithException(throwable)
                }
            },
            ContextCompat.getMainExecutor(this)
        )
    }
