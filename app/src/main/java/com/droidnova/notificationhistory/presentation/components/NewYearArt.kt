package com.droidnova.notificationhistory.presentation.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import com.droidnova.notificationhistory.R

// The New Year notification's pictures, drawn with the garden's own butterfly and flowers.

private val FestiveSky = listOf(Color(0xFF33206B), Color(0xFF8A3F9E), Color(0xFFE8648F), Color(0xFFFFB27A))

/** One flower at the bottom edge; [x] and [height] are fractions of the picture. */
private class GardenSpot(val x: Float, val height: Float, val r: Float, val colors: PetalColors)

private val GardenSpots = listOf(
    GardenSpot(0.06f, 0.20f, 0.110f, Pink),
    GardenSpot(0.20f, 0.12f, 0.080f, Lilac),
    GardenSpot(0.35f, 0.07f, 0.060f, Peach),
    GardenSpot(0.50f, 0.10f, 0.075f, Pink),
    GardenSpot(0.65f, 0.07f, 0.060f, Lilac),
    GardenSpot(0.80f, 0.13f, 0.085f, Peach),
    GardenSpot(0.94f, 0.21f, 0.110f, Pink)
)

/** A row of flowers along the bottom. */
private fun DrawScope.festiveGarden() {
    val unit = size.minDimension
    GardenSpots.forEachIndexed { i, spot ->
        val root = Offset(size.width * spot.x, size.height)
        val head = Offset(root.x, size.height * (1f - spot.height))
        val bend = Offset(root.x + unit * 0.02f * if (i % 2 == 0) 1f else -1f, (root.y + head.y) / 2f)
        stem(root, head, bend, unit * 0.010f)
        leaf(Offset(root.x, size.height * (1f - spot.height * 0.3f)), unit * 0.07f, if (i % 2 == 0) -35f else 215f)
        flower(head, unit * spot.r, spot.colors, turn = i * 23f)
    }
}

/** Draws [content] into a picture; needs no screen, so it also works from the background. */
private fun gardenPicture(width: Int, height: Int, content: DrawScope.() -> Unit): Bitmap {
    val bitmap = createBitmap(width, height)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(width.toFloat(), height.toFloat()), content
    )
    return bitmap
}

private fun DrawScope.festiveBackground() = drawRect(Brush.verticalGradient(FestiveSky))

/** One line of text, made smaller if needed so it fits [maxWidth]. [x] is its middle. */
private fun DrawScope.pictureText(
    text: String,
    x: Float,
    baseline: Float,
    textSize: Float,
    maxWidth: Float
) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.textSize = textSize
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setShadowLayer(textSize * 0.08f, 0f, textSize * 0.03f, 0x55000000)
    }
    val width = paint.measureText(text)
    if (width > maxWidth) paint.textSize = (textSize * maxWidth / width).coerceAtLeast(textSize * 0.6f)
    val fitted = TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
    drawContext.canvas.nativeCanvas.drawText(fitted, x, baseline, paint)
}

object NewYearPictures {

    /** The wide picture inside the notification. */
    fun banner(context: Context, year: Int): Bitmap = gardenPicture(1024, 512) {
        festiveBackground()
        festiveGarden()
        butterfly(Offset(size.width / 2f, size.height * 0.22f), size.height * 0.25f, open = 1f, tilt = 14f)
        pictureText(context.getString(R.string.new_year_wish), size.width / 2f, size.height * 0.52f, 74f, size.width * 0.86f)
        pictureText(year.toString(), size.width / 2f, size.height * 0.73f, 104f, size.width * 0.5f)
    }

    /** The small square beside the text while the notification is folded. */
    fun badge(): Bitmap = gardenPicture(256, 256) {
        festiveBackground()
        flower(Offset(size.width * 0.36f, size.height * 0.66f), size.width * 0.27f, Pink)
        flower(Offset(size.width * 0.78f, size.height * 0.80f), size.width * 0.16f, Peach, turn = 20f)
        butterfly(Offset(size.width * 0.62f, size.height * 0.34f), size.width * 0.52f, open = 1f, tilt = 18f)
    }
}
