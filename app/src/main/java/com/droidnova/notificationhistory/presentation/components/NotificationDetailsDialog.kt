package com.droidnova.notificationhistory.presentation.components

import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.MainViewModel
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.OutlinedTextField
import android.widget.Toast
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.droidnova.notificationhistory.core.review.rememberInAppReview
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import java.util.regex.Pattern

@Composable
fun NotificationDetailsDialog(
    notification: NotificationModel,
    onDismiss: () -> Unit,
    /** Opens the upgrade sheet from an edited message's locked original (free accounts). */
    mainViewModel: MainViewModel? = null
) {
    val context = LocalContext.current
    // Closing a saved notification after reading it is when the app has just helped: a good
    // moment for Play's review sheet (InAppReview decides whether it is actually time).
    val review = rememberInAppReview()
    val close = {
        onDismiss()
        review.onValueMoment()
    }

    val isPremium = mainViewModel?.isPremium?.collectAsState()?.value ?: false
    var showPremium by remember { mutableStateOf(false) }
    var showKeywordDialog by remember { mutableStateOf(false) }

    val urlPattern = remember {
        Pattern.compile(
            "(https?://|www\\.)" +
                    "[-a-zA-Z0-9+&@#/%?=~_:]+" +
                    "(\\.[-a-zA-Z0-9+&@#/%?=~_:]+)*" +
                    "([-a-zA-Z0-9+&@#/%?=~_]*)?"
        )
    }

    // Professional, softer blue (less harsh than Color.Blue)
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val linkColor = remember(primaryColor, onSurfaceColor) {
        lerp(primaryColor, onSurfaceColor, 0.35f)
    }

    val annotatedText = remember(notification.text, linkColor) {
        val linkStyles = TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline
            )
        )
        buildAnnotatedString {
            append(notification.text)

            val matcher = urlPattern.matcher(notification.text)
            while (matcher.find()) {
                val raw = matcher.group()
                val url = if (raw.startsWith("www.", ignoreCase = true)) "https://$raw" else raw
                addLink(
                    LinkAnnotation.Url(url, linkStyles) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    start = matcher.start(),
                    end = matcher.end()
                )
            }
        }
    }

    AlertDialog(
        onDismissRequest = close,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                    .background(tintedCardColor()),
                contentAlignment = Alignment.Center
            ) {
                HistoryAppIcon(
                    packageName = notification.packageName,
                    size = 38.dp,
                    contentDescription = notification.appName.ifBlank { notification.packageName }
                )
            }
        },
        title = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = notification.title.ifBlank { stringResource(R.string.notification_fallback_title) },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(notification.appName, notification.receivedAt)
                        .filter { it.isNotBlank() }
                        .joinToString(stringResource(R.string.separator_dot)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column {
                // Saved photo / voice note (Premium), above the text it came with.
                MessageMedia(
                    notification,
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp),
                    live = true
                )
                // SelectionContainer makes text copyable (long-press to select/copy)
                SelectionContainer {
                    Text(
                        text = annotatedText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                            .background(tintedCardColor())
                            .heightIn(min = 64.dp, max = 360.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
                val original = notification.originalText
                if (original != null) {
                    OriginalMessage(
                        original = original,
                        isPremium = isPremium || !EDITED_ORIGINAL_IS_PREMIUM,
                        onUnlock = { showPremium = true },
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = close) { Text(stringResource(R.string.close)) }
        },
        dismissButton = if (mainViewModel == null) null else ({
            // Turn this message into a keyword alert (free), starting from its sender.
            TextButton(onClick = { showKeywordDialog = true }) {
                Icon(Icons.Outlined.Sell, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.keyword_from_message))
            }
        })
    )
    if (mainViewModel != null) {
        PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })
        if (showKeywordDialog) {
            KeywordFromMessageDialog(
                initial = notification.title,
                onAdd = { entry ->
                    mainViewModel.addKeywordAlert(entry)
                    showKeywordDialog = false
                    Toast.makeText(context, R.string.keyword_added, Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showKeywordDialog = false }
            )
        }
    }
}

/** Asks which words of a message should raise an alert; starts from its sender's name. */
@Composable
private fun KeywordFromMessageDialog(initial: String, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(initial.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Sell, contentDescription = null) },
        title = { Text(stringResource(R.string.keyword_from_message_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.keyword_group_hint),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(input) }, enabled = input.isNotBlank()) {
                Text(stringResource(R.string.keyword_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * What an edited message said first. Premium reads it; free accounts see a locked line that
 * opens the upgrade, like a deleted message's locked text.
 */
@Composable
private fun OriginalMessage(
    original: String,
    isPremium: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .then(if (isPremium) Modifier else Modifier.clickable(onClick = onUnlock))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isPremium) Icons.Outlined.History else Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.message_edited_original),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(4.dp))
        if (isPremium) {
            SelectionContainer {
                Text(
                    text = original,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(
                text = stringResource(R.string.message_edited_locked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun lerp(a: Color, b: Color, t: Float): Color {
    val clamped = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * clamped,
        green = a.green + (b.green - a.green) * clamped,
        blue = a.blue + (b.blue - a.blue) * clamped,
        alpha = a.alpha + (b.alpha - a.alpha) * clamped
    )
}

/**
 * Whether reading an edited message's original text needs Premium (it does); false makes it
 * free for everyone.
 */
private const val EDITED_ORIGINAL_IS_PREMIUM = true
