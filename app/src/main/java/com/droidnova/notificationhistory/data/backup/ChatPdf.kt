package com.droidnova.notificationhistory.data.backup

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.NotificationEntity
import com.droidnova.notificationhistory.data.model.senderLabel
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One chat as an A4 PDF: name and app on top, then every saved message in order under its day,
 * edited ones with their first text. Deleted messages look like any other, as on the chat screen.
 */
internal class ChatPdf(
    private val context: Context,
    private val title: String,
    private val appName: String,
    /** The sender name stored on the user's own replies; those are drawn on the right. */
    private val ownName: String
) {
    private val document = PdfDocument()
    private val zone = ZoneId.systemDefault()
    private val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
    private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val titlePaint = textPaint(18f, TEXT, bold = true)
    private val mutedPaint = textPaint(9f, MUTED)
    private val dayPaint = textPaint(9f, MUTED, bold = true)
    private val senderPaint = textPaint(9f, ACCENT, bold = true)
    private val bodyPaint = textPaint(11f, TEXT)

    private var page: PdfDocument.Page? = null
    private var y = 0f

    /** Writes the PDF of [rows] (oldest first) to [out]. */
    fun write(rows: List<NotificationEntity>, out: OutputStream) {
        try {
            newPage()
            header()
            var day: LocalDate? = null
            rows.forEach { row ->
                val at = Instant.ofEpochMilli(row.receivedAt).atZone(zone)
                if (at.toLocalDate() != day) {
                    day = at.toLocalDate()
                    dayHeader(at.format(dayFormat))
                }
                message(row, at.format(timeFormat))
            }
            finishPage()
            document.writeTo(out)
        } finally {
            document.close()
        }
    }

    private fun canvas(): Canvas = checkNotNull(page).canvas

    private fun newPage() {
        finishPage()
        page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, document.pages.size + 1).create())
        y = MARGIN
    }

    private fun finishPage() {
        val current = page ?: return
        val baseline = HEIGHT - MARGIN / 2
        val saved = context.getString(R.string.message_card_footer, context.getString(R.string.app_name))
        current.canvas.drawText(saved, MARGIN, baseline, mutedPaint)
        val number = current.info.pageNumber.toString()
        current.canvas.drawText(number, WIDTH - MARGIN - mutedPaint.measureText(number), baseline, mutedPaint)
        document.finishPage(current)
        page = null
    }

    private fun header() {
        val name = layout(title, titlePaint, CONTENT_WIDTH, maxLines = 2)
        draw(name, MARGIN, y)
        y += name.height + 2
        val app = layout(appName, mutedPaint, CONTENT_WIDTH, maxLines = 1)
        draw(app, MARGIN, y)
        y += app.height + 10
        fill.color = LINE
        canvas().drawRect(MARGIN, y, WIDTH - MARGIN, y + 1, fill)
        y += 8
    }

    private fun dayHeader(text: String) {
        // Never alone at the bottom: the day's first message needs some room too.
        if (y + 70 > BOTTOM) newPage()
        y += 8
        canvas().drawText(text, (WIDTH - dayPaint.measureText(text)) / 2, y - dayPaint.ascent(), dayPaint)
        y += dayPaint.descent() - dayPaint.ascent() + 8
    }

    private fun message(row: NotificationEntity, time: String) {
        val own = row.title == ownName
        val blocks = buildList {
            if (!own) senderLabel(row.title, title)?.let { add(layout(it, senderPaint, TEXT_WIDTH, maxLines = 1)) }
            add(layout(row.message.ifBlank { row.title }, bodyPaint, TEXT_WIDTH))
            row.originalMessage?.let {
                add(layout(context.getString(R.string.message_edited_original) + ": " + it, mutedPaint, TEXT_WIDTH))
            }
            add(
                layout(
                    if (row.editedAt != null) context.getString(R.string.message_edited_time, time) else time,
                    mutedPaint, TEXT_WIDTH
                )
            )
        }
        val color = if (own) OWN_BG else BUBBLE
        val height = blocks.sumOf { it.height } + 2 * PAD
        // A message moves to the next page whole; one longer than a page starts here and is split.
        if (y + height > BOTTOM && height <= BOTTOM - MARGIN) newPage()
        val width = blocks.maxOf { block -> (0 until block.lineCount).maxOf { block.getLineWidth(it) } }
            .coerceAtMost(TEXT_WIDTH.toFloat()) + 2 * PAD
        val left = if (own) WIDTH - MARGIN - width else MARGIN
        if (y + height <= BOTTOM) {
            bubble(left, width, height, color)
            var top = y + PAD
            blocks.forEach {
                draw(it, left + PAD, top, width - 2 * PAD)
                top += it.height
            }
            y += height + GAP
        } else {
            blocks.forEach { splitAcrossPages(it, left, width, color) }
            y += GAP
        }
    }

    /** Draws [block] as many lines per page as fit. */
    private fun splitAcrossPages(block: StaticLayout, left: Float, width: Float, color: Int) {
        var line = 0
        while (line < block.lineCount) {
            val top = block.getLineTop(line)
            val end = linesThatFit(line, block.lineCount, BOTTOM - y - 2 * PAD) { block.getLineBottom(it) - top }
            if (end == line) {
                newPage()
                continue
            }
            val height = block.getLineBottom(end - 1) - top
            bubble(left, width, height + 2 * PAD, color)
            val canvas = canvas()
            canvas.save()
            canvas.clipRect(left, y + PAD, left + width, y + PAD + height)
            draw(block, left + PAD, y + PAD - top, width - 2 * PAD)
            canvas.restore()
            y += height + 2 * PAD
            line = end
        }
    }

    private fun bubble(left: Float, width: Float, height: Float, color: Int) {
        fill.color = color
        canvas().drawRoundRect(RectF(left, y, left + width, y + height), 8f, 8f, fill)
    }

    /** [width] is the room it is drawn in: right-to-left text hugs that room's right edge. */
    private fun draw(layout: StaticLayout, x: Float, top: Float, width: Float = layout.width.toFloat()) {
        val rightToLeft = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
        val canvas = canvas()
        canvas.save()
        canvas.translate(if (rightToLeft) x + width - layout.width else x, top)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int = Int.MAX_VALUE): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.1f)
            .setMaxLines(maxLines)
            .setEllipsize(if (maxLines == Int.MAX_VALUE) null else TextUtils.TruncateAt.END)
            .build()

    private fun textPaint(size: Float, color: Int, bold: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

    internal companion object {
        /** A4 in points (1/72 inch). */
        private const val WIDTH = 595
        private const val HEIGHT = 842
        private const val MARGIN = 40f
        private const val BOTTOM = HEIGHT - MARGIN - 8
        private const val CONTENT_WIDTH = WIDTH - 80
        private const val TEXT_WIDTH = 360
        private const val PAD = 7f
        private const val GAP = 5f

        private const val TEXT = 0xFF1B1D22.toInt()
        private const val MUTED = 0xFF6B7180.toInt()
        private const val ACCENT = 0xFF00696B.toInt()
        private const val LINE = 0xFFD9DDE5.toInt()
        private const val BUBBLE = 0xFFF1F3F7.toInt()
        private const val OWN_BG = 0xFFDDF3F1.toInt()

        /**
         * The line after the last one that fits in [room], starting at [from]; [from] itself when
         * none does. [heightTo] is the height from the top of [from] to the bottom of a line.
         */
        fun linesThatFit(from: Int, count: Int, room: Float, heightTo: (Int) -> Int): Int {
            var end = from
            while (end < count && heightTo(end) <= room) end++
            return end
        }

        /** A file name for the chat's PDF, without the characters storage refuses. */
        fun fileName(title: String): String =
            title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().trim('.')
                .take(60).trim().ifEmpty { "chat" } + ".pdf"
    }
}
