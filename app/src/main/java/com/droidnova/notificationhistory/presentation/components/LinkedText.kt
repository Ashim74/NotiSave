package com.droidnova.notificationhistory.presentation.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import com.droidnova.notificationhistory.utils.MessageLink
import com.droidnova.notificationhistory.utils.MessageLinks
import com.droidnova.notificationhistory.utils.about_utils.IntentUtil

/**
 * A message whose web addresses are underlined and open when tapped. Taps beside an address and
 * long presses anywhere go to [onClick] and [onLongClick], so a message that is only a link can
 * still be selected. With [linksOpen] false (while selecting) every touch is left to the parent.
 */
@Composable
fun LinkedText(
    text: String,
    linksOpen: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    style: TextStyle,
    color: Color = Color.Unspecified
) {
    val links = remember(text) { MessageLinks.find(text) }
    if (links.isEmpty()) {
        Text(text = text, style = style, color = color)
        return
    }
    val context = LocalContext.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val underlined = remember(text, links) {
        buildAnnotatedString {
            append(text)
            links.forEach { addStyle(SpanStyle(textDecoration = TextDecoration.Underline), it.start, it.end) }
        }
    }
    Text(
        text = underlined,
        modifier = if (!linksOpen) Modifier else Modifier.pointerInput(links) {
            detectTapGestures(
                onLongPress = { currentOnLongClick() },
                onTap = { position ->
                    val link = layout?.linkAt(position, links)
                    if (link != null) IntentUtil.openLink(context, link.url) else currentOnClick()
                }
            )
        },
        style = style,
        color = color,
        onTextLayout = { layout = it }
    )
}

/** The link drawn at [position]; null beside it, also in the empty end of its last line. */
private fun TextLayoutResult.linkAt(position: Offset, links: List<MessageLink>): MessageLink? {
    val line = getLineForVerticalPosition(position.y)
    if (position.x < getLineLeft(line) || position.x > getLineRight(line)) return null
    val offset = getOffsetForPosition(position)
    return links.firstOrNull { offset in it.start..it.end }
}
