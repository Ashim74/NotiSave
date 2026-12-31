package com.droidnova.notificationhistory.presentation.screens.conversations

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.data.model.ChatWallpaper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Where a little drawing sits in the repeating tile (parts of its side), its size and its turn. */
private class Spot(val x: Float, val y: Float, val scale: Float, val turn: Float)

/** Few and far apart, so the messages stay the main thing. */
private val SPOTS = listOf(
    Spot(0.20f, 0.15f, 1.0f, -14f),
    Spot(0.70f, 0.36f, 0.75f, 16f),
    Spot(0.40f, 0.64f, 0.85f, 12f),
    Spot(0.88f, 0.86f, 0.95f, -10f)
)

/** Fills the space with [wallpaper]: its soft color with small drawings all over, [zoom] times their size. */
internal fun Modifier.chatWallpaper(wallpaper: ChatWallpaper, dark: Boolean, zoom: Float = 1f): Modifier =
    drawWithCache {
        val base = Brush.verticalGradient(
            if (dark) listOf(Color(wallpaper.darkTop), Color(wallpaper.darkBottom))
            else listOf(Color(wallpaper.lightTop), Color(wallpaper.lightBottom))
        )
        val drawings = ShaderBrush(ImageShader(tile(wallpaper, zoom), TileMode.Repeated, TileMode.Repeated))
        // Quieter on the darker ground, where light drawings stand out more.
        val strength = if (dark) 0.68f else 0.8f
        onDrawBehind {
            drawRect(base)
            drawRect(drawings, alpha = strength)
        }
    }

private fun CacheDrawScope.tile(wallpaper: ChatWallpaper, zoom: Float): ImageBitmap {
    val side = (272.dp.toPx() * zoom).coerceAtLeast(1f)
    val bitmap = ImageBitmap(side.toInt().coerceAtLeast(1), side.toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), Size(side, side)) {
        SPOTS.forEachIndexed { index, spot ->
            translate(spot.x * side, spot.y * side) {
                rotate(spot.turn, Offset.Zero) { drawing(wallpaper, side * 0.056f * spot.scale, index) }
            }
        }
    }
    return bitmap
}

/** One little drawing around the origin, about [r] from its middle to its edge. */
private fun DrawScope.drawing(wallpaper: ChatWallpaper, r: Float, index: Int) {
    val second = index % 3 == 1
    when (wallpaper) {
        ChatWallpaper.FLOWERS -> flower(r, if (second) Color(0xFFFFD9E3) else Color.White, Color(0xFFF2B63C))
        ChatWallpaper.HEARTS -> heart(r, if (second) Color(0xFFFFFFFF) else Color(if (index % 2 == 0) 0xFFEF7F9C else 0xFFF6A9BC))
        ChatWallpaper.ROSES -> rose(r, second)
        ChatWallpaper.ICE -> snowflake(r, if (index % 2 == 0) Color.White else Color(0xFF7DB4DC))
        ChatWallpaper.SAKURA -> if (second) petal(r * 0.8f, Color(0xFFF08FB5)) else sakura(r)
        ChatWallpaper.SUNFLOWERS -> sunflower(r)
        ChatWallpaper.BUTTERFLIES -> if (second) flower(r * 0.6f, Color.White, Color(0xFFF2B63C))
        else butterfly(r, if (index % 2 == 0) Color(0xFFB294EE) else Color(0xFFEE8FB2))
        ChatWallpaper.MOON -> when (index % 3) {
            0 -> moon(r)
            1 -> star(r * 0.7f, Color(0xFFF2BC45))
            else -> cloud(r)
        }
    }
}

private fun DrawScope.around(count: Int, draw: DrawScope.() -> Unit) =
    repeat(count) { rotate(360f / count * it, Offset.Zero) { draw() } }

private fun DrawScope.flower(r: Float, petals: Color, middle: Color) {
    around(6) { drawOval(petals, Offset(-r * 0.27f, -r), Size(r * 0.54f, r * 0.8f)) }
    drawCircle(middle, r * 0.27f, Offset.Zero)
}

private fun DrawScope.heart(r: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(0f, r * 0.85f)
        cubicTo(-r * 1.5f, -r * 0.1f, -r * 0.75f, -r * 1.15f, 0f, -r * 0.4f)
        cubicTo(r * 0.75f, -r * 1.15f, r * 1.5f, -r * 0.1f, 0f, r * 0.85f)
        close()
    },
    color
)

private fun DrawScope.leaf(length: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(0f, 0f)
        quadraticTo(length * 0.5f, -length * 0.45f, length, 0f)
        quadraticTo(length * 0.5f, length * 0.45f, 0f, 0f)
        close()
    },
    color
)

/** A rose from above, its petals curling in; a [bud] is paler. Two leaves peep out. */
private fun DrawScope.rose(r: Float, bud: Boolean) {
    val outer = Color(if (bud) 0xFFF3A5B4 else 0xFFE26C86)
    val inner = Color(if (bud) 0xFFE98399 else 0xFFC94B6A)
    listOf(35f, 160f).forEach { turn ->
        rotate(turn, Offset.Zero) { translate(r * 0.45f, 0f) { leaf(r * 0.75f, Color(0xFF7FB287)) } }
    }
    around(5) { drawCircle(outer, r * 0.38f, Offset(0f, -r * 0.36f)) }
    drawCircle(outer, r * 0.5f, Offset.Zero)
    val line = Stroke(r * 0.09f, cap = StrokeCap.Round)
    listOf(0.5f to 20f, 0.34f to 150f, 0.18f to 280f).forEach { (size, start) ->
        drawArc(inner, start, 230f, false, Offset(-r * size, -r * size), Size(r * size * 2, r * size * 2), style = line)
    }
}

private fun DrawScope.snowflake(r: Float, color: Color) {
    val width = r * 0.11f
    around(6) {
        drawLine(color, Offset.Zero, Offset(0f, -r), width, StrokeCap.Round)
        listOf(0.45f to 0.28f, 0.72f to 0.2f).forEach { (from, length) ->
            drawLine(color, Offset(0f, -r * from), Offset(-r * length, -r * (from + length)), width, StrokeCap.Round)
            drawLine(color, Offset(0f, -r * from), Offset(r * length, -r * (from + length)), width, StrokeCap.Round)
        }
    }
}

/** A cherry blossom petal pointing up from the origin, with the notch at its tip. */
private fun DrawScope.petal(r: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(0f, 0f)
        cubicTo(-r * 0.52f, -r * 0.4f, -r * 0.44f, -r * 0.88f, -r * 0.15f, -r)
        lineTo(0f, -r * 0.8f)
        lineTo(r * 0.15f, -r)
        cubicTo(r * 0.44f, -r * 0.88f, r * 0.52f, -r * 0.4f, 0f, 0f)
        close()
    },
    color
)

private fun DrawScope.sakura(r: Float) {
    around(5) { petal(r, Color(0xFFFAB4D0)) }
    around(5) {
        drawLine(Color(0xFFD95F8E), Offset.Zero, Offset(0f, -r * 0.38f), r * 0.05f)
        drawCircle(Color(0xFFD95F8E), r * 0.07f, Offset(0f, -r * 0.4f))
    }
}

private fun DrawScope.sunflower(r: Float) {
    around(12) {
        drawPath(
            Path().apply {
                moveTo(-r * 0.17f, -r * 0.35f)
                quadraticTo(-r * 0.2f, -r * 0.75f, 0f, -r)
                quadraticTo(r * 0.2f, -r * 0.75f, r * 0.17f, -r * 0.35f)
                close()
            },
            Color(0xFFF2AE2B)
        )
    }
    drawCircle(Color(0xFF8B5B34), r * 0.42f, Offset.Zero)
    drawCircle(Color(0xFFA9754A), r * 0.24f, Offset.Zero)
}

private fun DrawScope.butterfly(r: Float, color: Color) {
    listOf(-1f, 1f).forEach { side ->
        val upper = Path().apply {
            moveTo(0f, -r * 0.05f)
            cubicTo(side * r * 0.25f, -r * 0.95f, side * r * 1.15f, -r * 0.95f, side * r * 0.95f, -r * 0.25f)
            cubicTo(side * r * 0.85f, r * 0.1f, side * r * 0.3f, r * 0.1f, 0f, -r * 0.05f)
            close()
        }
        val lower = Path().apply {
            moveTo(0f, 0f)
            cubicTo(side * r * 0.5f, r * 0.05f, side * r * 0.9f, r * 0.35f, side * r * 0.6f, r * 0.7f)
            cubicTo(side * r * 0.35f, r * 0.9f, side * r * 0.1f, r * 0.5f, 0f, 0f)
            close()
        }
        drawPath(upper, color)
        drawPath(lower, color.copy(alpha = 0.75f))
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.13f, Offset(side * r * 0.62f, -r * 0.42f))
    }
    val body = Color(0xFF5B4A78)
    drawLine(body, Offset(0f, -r * 0.35f), Offset(0f, r * 0.42f), r * 0.12f, StrokeCap.Round)
    listOf(-1f, 1f).forEach { drawLine(body, Offset(0f, -r * 0.35f), Offset(it * r * 0.22f, -r * 0.75f), r * 0.05f, StrokeCap.Round) }
}

private fun DrawScope.moon(r: Float) {
    val full = Path().apply { addOval(Rect(Offset.Zero, r * 0.85f)) }
    val bite = Path().apply { addOval(Rect(Offset(r * 0.42f, -r * 0.22f), r * 0.72f)) }
    drawPath(Path.combine(PathOperation.Difference, full, bite), Color(0xFFF0B63A))
}

private fun DrawScope.star(r: Float, color: Color) = drawPath(
    Path().apply {
        repeat(10) { point ->
            val reach = if (point % 2 == 0) r else r * 0.5f
            val angle = PI / 5 * point - PI / 2
            val x = (cos(angle) * reach).toFloat()
            val y = (sin(angle) * reach).toFloat()
            if (point == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    },
    color
)

private fun DrawScope.cloud(r: Float) {
    drawCircle(Color.White, r * 0.38f, Offset(-r * 0.42f, r * 0.1f))
    drawCircle(Color.White, r * 0.5f, Offset(0f, -r * 0.1f))
    drawCircle(Color.White, r * 0.36f, Offset(r * 0.45f, r * 0.12f))
    drawRoundRect(
        Color.White, Offset(-r * 0.8f, r * 0.08f), Size(r * 1.61f, r * 0.4f),
        CornerRadius(r * 0.2f)
    )
}
