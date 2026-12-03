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
 * Renders every template on a synthetic frame and writes the result to the app's external
 * files directory, so the burnt stamp can be pulled off a device and inspected.
 */
@RunWith(AndroidJUnit4::class)
class StampRenderTest {

    @Test
    fun burnsEveryTemplateOnAFullResolutionFrame() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val data = StampData(
            latitude = 26.91243,
            longitude = 75.78727,
            accuracyMeters = 5f,
            altitudeMeters = 214.0,
            headingDegrees = 247f,
            address = PostalAddress("Johari Bazaar Road", "Jaipur, Rajasthan, India"),
            capturedAtMillis = 1_796_245_925_000L,
        )

        StampTemplate.entries.forEach { template ->
            val stamped = StampCompositor.stamp(frame(1200, 1600), data, template)
            assertEquals("${template.label} kept the frame size", 1200, stamped.width)
            assertEquals("${template.label} kept the frame size", 1600, stamped.height)
            write(context, "stamp-${template.name.lowercase()}.png", stamped)
        }

        // A small frame must scale down instead of overflowing, and a no-fix frame must not crash.
        val small = StampCompositor.stamp(frame(640, 480), data, StampTemplate.Tactical)
        assertEquals("Small frames stay intact", 640, small.width)
        write(context, "stamp-small-tactical.png", small)

        val noFix = StampCompositor.stamp(
            frame(1200, 1600),
            data.copy(latitude = null, longitude = null, address = null),
            StampTemplate.Minimal,
        )
        write(context, "stamp-nofix-minimal.png", noFix)

        assertTrue("Templates wrote output", File(context.getExternalFilesDir(null), "stamp-tactical.png").length() > 0)
    }

    private fun write(context: android.content.Context, name: String, bitmap: Bitmap) {
        File(context.getExternalFilesDir(null), name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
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
