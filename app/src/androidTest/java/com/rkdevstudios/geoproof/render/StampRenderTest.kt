package com.rkdevstudios.geoproof.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rkdevstudios.geoproof.data.PostalAddress
import com.rkdevstudios.geoproof.data.StampData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Renders the stamp card on synthetic frames and writes the result to the app's external
 * files directory, so the burnt stamp can be pulled off a device and inspected.
 */
@RunWith(AndroidJUnit4::class)
class StampRenderTest {

    @Test
    fun burnsTheTacticalCardOnAFullResolutionFrame() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val icon = appIconBitmap(context)
        val data = StampData(
            latitude = 26.91243,
            longitude = 75.78727,
            accuracyMeters = 5f,
            altitudeMeters = 214.0,
            headingDegrees = 247f,
            address = PostalAddress(
                primary = "112A 3rd Cross Road",
                secondary = "Yeshwanthpur Suburb II Stage, Yeshwanthpur Suburb, " +
                    "Jenakal Siddeswara Nagar, Peenya",
                detail = "Bengaluru, Karnataka 560058, India",
                cityLine = "Bengaluru, Karnataka, India",
                countryCode = "IN",
            ),
            capturedAtMillis = 1_796_245_925_000L,
        )

        val satellite = satelliteTile()
        val mapped = StampCompositor.stamp(
            frame(1080, 1920),
            data.copy(note = "Site Inspection - Block A progress"),
            satellite,
            icon,
        )
        assertEquals("Card kept the frame size", 1080, mapped.width)
        assertEquals("Card kept the frame size", 1920, mapped.height)
        write(context, "stamp-tactical-satellite.png", mapped)

        val landscape = StampCompositor.stamp(frame(1920, 1080), data, satellite, icon)
        write(context, "stamp-tactical-landscape.png", landscape)

        // Without a tile the card falls back to the radar graphic.
        write(context, "stamp-tactical-offline.png", StampCompositor.stamp(frame(1200, 1600), data, null, icon))

        // A no-fix frame must not crash and must not print an address.
        write(
            context,
            "stamp-tactical-nofix.png",
            StampCompositor.stamp(
                frame(1200, 1600),
                data.copy(latitude = null, longitude = null, address = null),
                null,
                icon,
            ),
        )

        // A small frame must stay inside the image instead of overflowing.
        val small = StampCompositor.stamp(frame(640, 480), data, satellite, icon)
        assertEquals("Small frames stay intact", 640, small.width)
        write(context, "stamp-tactical-small.png", small)

        assertTrue(
            "Card wrote output",
            File(context.getExternalFilesDir(null), "stamp-tactical-satellite.png").length() > 0,
        )
    }

    private fun write(context: android.content.Context, name: String, bitmap: Bitmap) {
        File(context.getExternalFilesDir(null), name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    /** A rough satellite-looking tile, so the crop and rounding can be inspected. */
    private fun satelliteTile(): Bitmap {
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(38, 48, 34))
        val field = Paint().apply { color = Color.rgb(58, 70, 46) }
        canvas.drawRect(20f, 30f, 180f, 210f, field)
        canvas.drawRect(220f, 60f, 380f, 250f, field)
        val road = Paint().apply { color = Color.rgb(96, 96, 88); strokeWidth = 18f }
        canvas.drawLine(0f, 300f, 400f, 250f, road)
        canvas.drawLine(200f, 0f, 240f, 400f, road)
        val building = Paint().apply { color = Color.rgb(120, 110, 90) }
        canvas.drawRect(60f, 240f, 160f, 340f, building)
        canvas.drawRect(260f, 280f, 360f, 370f, building)
        return bitmap
    }

    private fun frame(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                height.toFloat(),
                Color.rgb(126, 174, 220),
                Color.rgb(42, 72, 110),
                Shader.TileMode.CLAMP,
            )
        }
        Canvas(bitmap).drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        return bitmap
    }
}
