package com.droidnova.notificationhistory.presentation.screens.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PaperShape = RoundedCornerShape(6.dp)

internal fun NoteStyle.brush(): Brush = Brush.verticalGradient(listOf(Color(top), Color(bottom)))

/** The writing on a note. The phone's own handwriting font: other scripts fall back to the normal one. */
@Composable
internal fun noteTextStyle(style: NoteStyle, handwriting: Boolean): TextStyle {
    val base = MaterialTheme.typography.bodyLarge.copy(color = Color(style.ink))
    return if (handwriting) {
        base.copy(fontFamily = FontFamily.Cursive, fontSize = 22.sp, lineHeight = 29.sp)
    } else {
        base
    }
}

/** A piece of note paper held by a strip of tape. [modifier] applies to the paper and its tape. */
@Composable
internal fun StickyPaper(style: NoteStyle, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // The tape sticks out above the paper.
    Box(modifier.padding(top = 9.dp)) {
        Box(
            Modifier
                .shadow(4.dp, PaperShape)
                .background(style.brush(), PaperShape)
                .padding(start = 14.dp, end = 14.dp, top = 20.dp, bottom = 14.dp),
            content = content
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-9).dp)
                .rotate(-3f)
                .size(width = 56.dp, height = 18.dp)
                .background(TapeColor)
        )
    }
}

private val TapeColor = Color(0xB3E9DFC8)
