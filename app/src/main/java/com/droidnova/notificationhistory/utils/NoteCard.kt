package com.droidnova.notificationhistory.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.NoteEntity
import com.droidnova.notificationhistory.presentation.screens.notes.NoteStyle

/** A sticky note drawn as a shareable picture, looking as it does on the wall. */
object NoteCard {

    private const val WIDTH = 1080
    private const val OUTER = 72f
    private const val INNER = 72f
    private const val FOOTER = 104f
    private const val MIN_TEXT_HEIGHT = 360
    private const val MAX_LINES = 60
    private const val BACKGROUND = 0xFFF4F1EA.toInt()
    private const val TAPE = 0xD9E9DFC8.toInt()
    private const val MUTED = 0xFF6B7180.toInt()

    fun share(context: Context, note: NoteEntity) =
        MessageCard.sharePicture(context, "note.png") { render(context, note) }

    internal fun render(context: Context, note: NoteEntity): Bitmap {
        val style = NoteStyle.of(note.style)
        val ink = style.ink.toInt()
        val textWidth = (WIDTH - 2 * OUTER - 2 * INNER).toInt()
        val body = layout(
            note.text,
            paint(if (note.handwriting) 68f else 50f, ink).apply {
                if (note.handwriting) typeface = Typeface.create("cursive", Typeface.NORMAL)
            },
            textWidth, MAX_LINES, Layout.Alignment.ALIGN_NORMAL
        )
        val author = note.author.takeIf { it.isNotBlank() }?.let {
            layout("— $it", paint(38f, ink).apply { alpha = 190 }, textWidth, 1, Layout.Alignment.ALIGN_OPPOSITE)
        }
        val bodyHeight = maxOf(body.height, MIN_TEXT_HEIGHT)
        val paperHeight = 2 * INNER + bodyHeight + (author?.let { it.height + 36 } ?: 0)

        val bitmap = createBitmap(WIDTH, (OUTER + paperHeight + FOOTER).toInt())
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)

        val paper = RectF(OUTER, OUTER, WIDTH - OUTER, OUTER + paperHeight)
        canvas.drawRoundRect(paper, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, paper.top, 0f, paper.bottom, style.top.toInt(), style.bottom.toInt(), Shader.TileMode.CLAMP
            )
            setShadowLayer(22f, 0f, 10f, 0x40000000)
        })
        canvas.withRotation(-3f, WIDTH / 2f, OUTER) {
            drawRect(
                WIDTH / 2f - 110, OUTER - 30, WIDTH / 2f + 110, OUTER + 34,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TAPE }
            )
        }
        canvas.withTranslation(OUTER + INNER, OUTER + INNER) { body.draw(this) }
        author?.let {
            canvas.withTranslation(OUTER + INNER, OUTER + INNER + bodyHeight + 36) { it.draw(this) }
        }
        canvas.drawText(
            context.getString(R.string.message_card_footer, context.getString(R.string.app_name)),
            WIDTH / 2f, paper.bottom + FOOTER / 2f + 16,
            paint(28f, MUTED).apply { textAlign = Paint.Align.CENTER }
        )
        return bitmap
    }

    private fun paint(size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
    }

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int, alignment: Layout.Alignment) =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.15f)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
}
