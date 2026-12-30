package com.droidnova.notificationhistory.presentation.screens.history

import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.AnimatedVisibility
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.components.HistoryAppIcon
import com.droidnova.notificationhistory.presentation.components.appColorWash
import com.droidnova.notificationhistory.presentation.components.tileColor
import com.droidnova.notificationhistory.presentation.components.highlightedText
import com.droidnova.notificationhistory.presentation.components.pressScale
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.presentation.ui.theme.SerifFontFamily
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// History's editorial look: a serif title and day headings, one white card per notification
// with a thin warm border and the app's color wash, led by the app icon.

/** Space between two notification cards. */
internal val EditorialCardGap = 8.dp
internal val EditorialCardShape = RoundedCornerShape(16.dp)

/** The big serif "History" title with round icon buttons on its right. */
@Composable
internal fun EditorialTitleRow(title: String, actions: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, top = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = TextStyle(
                fontFamily = SerifFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                letterSpacing = (-0.5).sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

/** A round, outlined icon button; [active] fills it with the accent. */
@Composable
internal fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(if (active) colors.primary else colors.surfaceContainerLowest, label = "circleBtn")
    val content by animateColorAsState(if (active) colors.onPrimary else colors.onSurface, label = "circleBtnIcon")
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interaction)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, if (active) colors.primary else colors.outlineVariant, CircleShape)
            .selectable(
                selected = active,
                onClick = onClick,
                role = Role.Button,
                interactionSource = interaction,
                indication = ripple()
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = content, modifier = Modifier.size(iconSize))
    }
}

/** A pill-shaped toggle chip (History's Important filter). */
@Composable
internal fun EditorialChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(if (selected) colors.primary else colors.surfaceContainerLowest, label = "chip")
    val content by animateColorAsState(if (selected) colors.onPrimary else colors.onSurface, label = "chipText")
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(36.dp)
            .pressScale(interaction)
            .clip(RoundedCornerShape(50))
            .background(container)
            .border(1.dp, if (selected) colors.primary else colors.outlineVariant, RoundedCornerShape(50))
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Checkbox,
                interactionSource = interaction,
                indication = ripple()
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            modifier = Modifier.widthIn(max = 120.dp),
            color = content,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Minimal text tabs; the selected one is bold with an accent line under it. */
@Composable
internal fun UnderlineTabs(
    @StringRes labels: List<Int>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val line by animateColorAsState(if (selected) colors.primary else Color.Transparent, label = "tabLine")
            val interaction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .pressScale(interaction, 0.94f)
                    // A soft rounded ripple, not a hard rectangle.
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        interactionSource = interaction,
                        indication = ripple(color = colors.primary),
                        onClick = { onSelected(index) }
                    )
                    .padding(horizontal = 6.dp)
                    .padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp)
                )
                Spacer(Modifier.height(9.dp))
                Box(
                    Modifier
                        .height(2.dp)
                        .width(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(line)
                )
            }
        }
    }
}

/** A day's heading in the serif: "Today", "Yesterday", "04 Dec 2026". */
@Composable
internal fun EditorialDayHeader(date: LocalDate, first: Boolean, modifier: Modifier = Modifier) {
    val today = LocalDate.now()
    Text(
        text = when (date) {
            today -> stringResource(R.string.date_today)
            today.minusDays(1) -> stringResource(R.string.date_yesterday)
            else -> date.format(DayFormat)
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.ScreenHorizontal + 4.dp,
                end = Dimens.ScreenHorizontal,
                top = if (first) 12.dp else 22.dp,
                bottom = 6.dp
            )
            .semantics { heading() },
        style = EditorialHeadingStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onBackground
    )
}

/** Serif section heading, shared by the day headers and History's "Pinned". */
internal val EditorialHeadingStyle = TextStyle(
    fontFamily = SerifFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.2).sp
)

private val DayFormat = DateTimeFormatter.ofPattern("dd MMM yyyy")

/**
 * One notification as its own white card washed in its app's colors: the app icon, the
 * sender or app in bold with the Important star, the time, then the message (up to three lines).
 */
@Composable
internal fun EditorialNotificationCard(
    notification: NotificationModel,
    searchQuery: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val appName = notification.appName.ifBlank { notification.packageName }
    val title = notification.title.ifBlank { appName }
    val body = notification.text.replace('\n', ' ')
    val container by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = 0.7f) else colors.surfaceContainerLowest,
        label = "editorialCard"
    )
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(EditorialCardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = EditorialCardShape,
        color = container,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // The app's own icon colors as a soft gradient over the white card.
                .appColorWash(notification.packageName, enabled = !selected)
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            AppIconBadge(packageName = notification.packageName, appName = appName, selected = selected)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = highlightedText(title, searchQuery),
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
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
                            modifier = Modifier.padding(start = 5.dp).size(14.dp),
                            tint = Color(0xFFB7862C)
                        )
                    }
                  }
                    val time = notification.receivedAt.substringAfter(", ")
                    Text(
                        text = if (notification.editedAtEpoch != null) {
                            stringResource(R.string.message_edited_time, time)
                        } else {
                            time
                        },
                        modifier = Modifier.padding(start = 8.dp).widthIn(max = 130.dp),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Normal,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (body.isNotBlank()) {
                    Text(
                        text = highlightedText(body, searchQuery),
                        modifier = Modifier.padding(top = 3.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.onSurface.copy(alpha = 0.82f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** The app's own icon on a soft tile, as History always showed it; a check while selected. */
@Composable
private fun AppIconBadge(packageName: String, appName: String, selected: Boolean) {
    Crossfade(targetState = selected, label = "editorialIcon") { isSelected ->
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
                HistoryAppIcon(packageName = packageName, size = 30.dp, contentDescription = appName)
            }
        }
    }
}

/** One app on History's Apps tab: its logo and name on a white card in the app's colors. */
@Composable
internal fun EditorialAppCard(
    packageName: String,
    appName: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = 0.7f) else colors.surfaceContainerLowest,
        label = "editorialAppCard"
    )
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(EditorialCardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = EditorialCardShape,
        color = container,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .appColorWash(packageName, enabled = !selected)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconBadge(packageName = packageName, appName = appName, selected = selected)
            Spacer(Modifier.width(12.dp))
            Text(
                text = appName,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
