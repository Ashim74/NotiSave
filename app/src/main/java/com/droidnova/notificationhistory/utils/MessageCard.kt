package com.droidnova.notificationhistory.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateUtils
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import java.io.File

/**
 * A saved message drawn as a shareable picture ("proof"): app, sender, time, the text, a red
 * "Deleted" mark when the sender deleted it, and the app's name at the bottom.
 */
object MessageCard {

    private const val WIDTH = 1080
    private const val OUTER = 48f
    private const val INNER = 56f
    private const val ICON = 104
    private const val MAX_LINES = 40

    private const val BACKGROUND = 0xFFEEF1F6.toInt()
    private const val CARD = Color.WHITE
    private const val BUBBLE = 0xFFF1F3F7.toInt()
    private const val TEXT = 0xFF1B1D22.toInt()
    private const val MUTED = 0xFF6B7180.toInt()
    private const val DELETED_BG = 0xFFFDE8E8.toInt()
    private const val DELETED_FG = 0xFFC62828.toInt()

    /** Draws [notification] and opens the share sheet with the picture. */
    fun share(context: Context, notification: NotificationModel) =
        sharePicture(context, "message.png") { render(context, notification) }

    /** Opens the share sheet with the picture [draw] makes. */
    internal fun sharePicture(context: Context, fileName: String, draw: () -> Bitmap) {
        val uri = runCatching {
            val bitmap = draw()
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, fileName)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse {
            Toast.makeText(context, R.string.message_card_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, context.getString(R.string.message_card_chooser))
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
    }

    internal fun render(context: Context, n: NotificationModel): Bitmap {
        val contentWidth = (WIDTH - 2 * OUTER - 2 * INNER).toInt()

        val appPaint = textPaint(36f, MUTED, bold = true)
        val timePaint = textPaint(32f, MUTED)
        val senderPaint = textPaint(50f, TEXT, bold = true)
        val bodyPaint = textPaint(44f, TEXT)
        val badgePaint = textPaint(32f, DELETED_FG, bold = true)
        val footerPaint = textPaint(28f, MUTED)

        val headerTextWidth = contentWidth - ICON - 28
        val appName = ellipsize(n.appName.ifBlank { n.packageName }, appPaint, headerTextWidth)
        val time = ellipsize(n.receivedAt, timePaint, headerTextWidth)
        val sender = layout(
            n.title.ifBlank { context.getString(R.string.notification_fallback_title) },
            senderPaint, contentWidth, maxLines = 2
        )
        val bubblePad = 36
        val body = layout(n.text.ifBlank { " " }, bodyPaint, contentWidth - 2 * bubblePad, MAX_LINES)
        val badge = n.deletedAtEpoch?.let { deletedAt ->
            val whenText = DateUtils.formatDateTime(
                context, deletedAt,
                DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
            )
            context.getString(if (n.deletedGuess) R.string.deleted_possibly_at else R.string.deleted_at, whenText)
        }
        val footer = context.getString(R.string.message_card_footer, context.getString(R.string.app_name))

        // Heights, top to bottom inside the card.
        val headerH = ICON
        val badgeH = if (badge != null) 64 else 0
        val gap = 36
        var cardH = INNER + headerH + gap
        if (badge != null) cardH += badgeH + gap
        cardH += sender.height + 20 + body.height + 2 * bubblePad + INNER
        val footerH = 96
        val height = (OUTER + cardH + footerH).toInt()

        val bitmap = createBitmap(WIDTH, height)
        val canvas = Canvas(bitmap)
        canvas.drawColor(BACKGROUND)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val card = RectF(OUTER, OUTER, WIDTH - OUTER, OUTER + cardH)
        fill.color = CARD
        canvas.drawRoundRect(card, 48f, 48f, fill)

        val left = OUTER + INNER
        var y = OUTER + INNER

        // App icon + name + time.
        runCatching { context.packageManager.getApplicationIcon(n.packageName) }.getOrNull()?.let { icon ->
            icon.setBounds(left.toInt(), y.toInt(), left.toInt() + ICON, y.toInt() + ICON)
            icon.draw(canvas)
        }
        val textLeft = left + ICON + 28
        canvas.drawText(appName, textLeft, y + 44, appPaint)
        canvas.drawText(time, textLeft, y + 92, timePaint)
        y += headerH + gap

        if (badge != null) {
            val text = ellipsize(badge, badgePaint, contentWidth - 56)
            val w = badgePaint.measureText(text) + 56
            fill.color = DELETED_BG
            canvas.drawRoundRect(RectF(left, y, left + w, y + badgeH), badgeH / 2f, badgeH / 2f, fill)
            canvas.drawText(text, left + 28, y + badgeH / 2f - (badgePaint.descent() + badgePaint.ascent()) / 2, badgePaint)
            y += badgeH + gap
        }

        drawLayout(canvas, sender, left, y)
        y += sender.height + 20

        fill.color = BUBBLE
        canvas.drawRoundRect(
            RectF(left, y, left + contentWidth, y + body.height + 2 * bubblePad), 36f, 36f, fill
        )
        drawLayout(canvas, body, left + bubblePad, y + bubblePad)

        footerPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(footer, WIDTH / 2f, OUTER + cardH + footerH / 2f + 10, footerPaint)
        return bitmap
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

    private fun ellipsize(text: String, paint: TextPaint, width: Int): String =
        TextUtils.ellipsize(text, paint, width.toFloat(), TextUtils.TruncateAt.END).toString()

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
