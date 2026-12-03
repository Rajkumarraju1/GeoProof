package com.rkdevstudios.geoproof.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.rkdevstudios.geoproof.ui.theme.ObsidianCarbon
import com.rkdevstudios.geoproof.ui.theme.PureFrost
import com.rkdevstudios.geoproof.ui.theme.SignalAmber

/** The GeoProof mark, drawn live so it scales with the layout. */
@Composable
fun GeoProofMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val side = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringRadius = side * 0.40f
        val hairline = side * 0.034f

        drawCircle(
            color = PureFrost,
            radius = ringRadius,
            center = center,
            style = Stroke(width = hairline)
        )

        val tickLength = side * 0.115f
        val tickWidth = side * 0.052f

        fun tick(from: Offset, to: Offset) =
            drawLine(SignalAmber, from, to, tickWidth, StrokeCap.Round)

        tick(
            Offset(center.x, center.y - ringRadius - tickLength / 2f),
            Offset(center.x, center.y - ringRadius + tickLength / 2f)
        )
        tick(
            Offset(center.x, center.y + ringRadius - tickLength / 2f),
            Offset(center.x, center.y + ringRadius + tickLength / 2f)
        )
        tick(
            Offset(center.x - ringRadius - tickLength / 2f, center.y),
            Offset(center.x - ringRadius + tickLength / 2f, center.y)
        )
        tick(
            Offset(center.x + ringRadius - tickLength / 2f, center.y),
            Offset(center.x + ringRadius + tickLength / 2f, center.y)
        )

        val pinRadius = side * 0.155f
        val pinCenter = Offset(center.x, center.y - side * 0.035f)
        val pinTip = Offset(center.x, pinCenter.y + side * 0.235f)

        val pin = Path().apply {
            addOval(Rect(center = pinCenter, radius = pinRadius))
            moveTo(pinCenter.x - pinRadius, pinCenter.y)
            lineTo(pinTip.x, pinTip.y)
            lineTo(pinCenter.x + pinRadius, pinCenter.y)
            close()
        }
        drawPath(pin, SignalAmber)

        val check = Path().apply {
            moveTo(pinCenter.x - pinRadius * 0.46f, pinCenter.y + pinRadius * 0.02f)
            lineTo(pinCenter.x - pinRadius * 0.10f, pinCenter.y + pinRadius * 0.38f)
            lineTo(pinCenter.x + pinRadius * 0.52f, pinCenter.y - pinRadius * 0.34f)
        }
        drawPath(
            path = check,
            color = ObsidianCarbon,
            style = Stroke(
                width = side * 0.048f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
