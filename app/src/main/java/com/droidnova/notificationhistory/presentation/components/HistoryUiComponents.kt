package com.droidnova.notificationhistory.presentation.components

import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.core.apps.AppAccent
import com.droidnova.notificationhistory.core.apps.AppInfoCache
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

/**
 * Compact two-line notification row: app icon, title + time, then the body. The app's name
 * lives in the icon (and its TalkBack label), or becomes the title when the notification has
 * none. Pass [shape] from [groupedShape] and a small [spacing] to stack rows as one block.
 */
@Composable
fun NotificationHistoryCard(
    notification: NotificationModel,
    searchQuery: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    footerText: String? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    spacing: Dp = 8.dp,
    horizontalPadding: Dp = Dimens.ScreenHorizontal,
    /** Shown under the message text, such as the message's saved photo or voice note. */
    extraContent: (@Composable () -> Unit)? = null
) {
    val appName = notification.appName.ifBlank { notification.packageName }
    val title = notification.title.ifBlank { appName }
    val body = notification.text.replace('\n', ' ')
    // A neutral card (not the theme color), so the only color on it is the app's own wash.
    val containerColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else neutralCardColor(),
        label = "notificationSelected"
    )
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = spacing / 2)
            .pressScale(interaction, 0.98f)
            .clip(shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .appColorWash(notification.packageName, enabled = !selected)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Top
        ) {
            Crossfade(targetState = selected, label = "notificationIcon") { isSelected ->
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(Dimens.TileCornerRadius))
                        .background(tileColor()),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.content_description_selected),
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        HistoryAppIcon(
                            packageName = notification.packageName,
                            size = 30.dp,
                            contentDescription = appName
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = highlightedText(title, searchQuery),
                        modifier = Modifier.weight(1f),
                        // Reads as the row's heading: bigger and bold, in full-strength text color.
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 23.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Pops in with a bounce when starred; already-starred rows show it still.
                    AnimatedVisibility(
                        visible = notification.isArchived,
                        enter = scaleIn(
                            spring(dampingRatio = 0.35f, stiffness = 400f),
                            initialScale = 0.2f
                        ) + fadeIn(),
                        exit = scaleOut() + fadeOut()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.history_filter_archived),
                            modifier = Modifier.padding(start = 6.dp).size(16.dp),
                            tint = Color(0xFFF5B400)
                        )
                    }
                    val time = notification.receivedAt.substringAfter(", ")
                    Text(
                        // "Edited · 1:40 am" when the sender edited it, as chat apps label it.
                        text = if (notification.editedAtEpoch != null) {
                            stringResource(R.string.message_edited_time, time)
                        } else {
                            time
                        },
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (body.isNotBlank()) {
                    Text(
                        text = highlightedText(body, searchQuery),
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        // Dark (not grey) so the message reads as easily as its heading.
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                extraContent?.invoke()
                if (!footerText.isNullOrBlank()) {
                    Text(
                        text = footerText,
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Shows the launcher icon for [packageName] from [AppInfoCache]: cached icons render on the
 * first frame, uncached ones load off the main thread. A null package (or an uninstalled one)
 * falls back to the generic icon.
 */
@Composable
fun HistoryAppIcon(
    packageName: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    contentDescription: String? = null
) {
    val icon = if (packageName != null) rememberAppIcon(packageName) else null
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = contentDescription,
            modifier = modifier.size(size)
        )
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_apps),
            contentDescription = contentDescription,
            modifier = modifier.size(size),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun rememberAppIcon(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    val icon by produceState(initialValue = AppInfoCache.peekIcon(packageName), packageName) {
        if (value == null) value = AppInfoCache.icon(context, packageName)
    }
    return icon
}

/** A notification card's base: plain grey-white (or grey-black), the same for every theme color. */
@Composable
private fun neutralCardColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF1F2124) else Color(0xFFF4F5F7)

/**
 * The History card look for other rows: the neutral base plus [packageName]'s color wash,
 * clipped to [shape]. Give the row a transparent container so this shows through.
 */
@Composable
fun Modifier.appCardBackground(packageName: String, shape: Shape): Modifier =
    clip(shape).background(neutralCardColor()).appColorWash(packageName, enabled = true)

/** The app's icon colors, once extracted off the main thread; null for grey icons. */
@Composable
fun rememberAppAccent(packageName: String): AppAccent? {
    val context = LocalContext.current
    val accent by produceState(initialValue = AppInfoCache.peekAccent(packageName), packageName) {
        if (value == null) value = AppInfoCache.accent(context, packageName)
    }
    return accent
}

/**
 * Fills the card with a soft left-to-right gradient between [packageName]'s icon colors
 * (one color fading lighter for single-color icons), light enough that text stays
 * readable. Fades in once the colors are known.
 */
@Composable
internal fun Modifier.appColorWash(packageName: String, enabled: Boolean): Modifier {
    val accent = rememberAppAccent(packageName)
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val alpha = if (dark) 0.20f else 0.14f
    val show = enabled && accent != null
    val twoTone = accent != null && accent.end != accent.start
    val start by animateColorAsState(
        if (show) Color(accent!!.start).copy(alpha = alpha) else Color.Transparent,
        label = "appColorWashStart"
    )
    val end by animateColorAsState(
        when {
            !show -> Color.Transparent
            twoTone -> Color(accent!!.end).copy(alpha = alpha * 0.9f)
            else -> Color(accent!!.start).copy(alpha = alpha * 0.55f)
        },
        label = "appColorWashEnd"
    )
    if (start.alpha == 0f && end.alpha == 0f) return this
    return background(Brush.horizontalGradient(listOf(start, end)))
}

@Composable
fun PackageAppIcon(packageName: String, modifier: Modifier = Modifier) {
    HistoryAppIcon(packageName = packageName, modifier = modifier)
}

@Composable
fun HistoryEmptyState(message: String, modifier: Modifier = Modifier) {
    EmptyState(title = message, modifier = modifier)
}

@Composable
fun HistoryLoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.padding(32.dp))
    }
}

/** Highlights case-insensitive matches of [query] using theme roles (readable in dark mode). */
@Composable
fun highlightedText(text: String, query: String): AnnotatedString {
    if (query.isBlank()) return buildAnnotatedString { append(text) }
    val highlightColor = MaterialTheme.colorScheme.secondaryContainer
    val highlightContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    return buildAnnotatedString {
        var startIndex = 0
        while (startIndex < text.length) {
            val index = text.indexOf(query, startIndex, ignoreCase = true)
            if (index == -1) {
                append(text.substring(startIndex))
                break
            }
            append(text.substring(startIndex, index))
            withStyle(
                SpanStyle(
                    color = highlightContentColor,
                    background = highlightColor
                )
            ) {
                append(text.substring(index, index + query.length))
            }
            startIndex = index + query.length
        }
    }
}
