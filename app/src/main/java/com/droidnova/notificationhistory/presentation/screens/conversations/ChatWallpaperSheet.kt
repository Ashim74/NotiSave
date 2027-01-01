package com.droidnova.notificationhistory.presentation.screens.conversations

import androidx.compose.ui.graphics.Brush
import com.droidnova.notificationhistory.presentation.ui.theme.AccentColors
import com.droidnova.notificationhistory.presentation.components.CrownBadge
import com.droidnova.notificationhistory.presentation.components.CrownIcon
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.model.BubbleColor
import com.droidnova.notificationhistory.data.model.ChatLook
import com.droidnova.notificationhistory.data.model.ChatWallpaper
import com.droidnova.notificationhistory.utils.WallpaperPhotos

@Composable
private fun isDark(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** The bubble's fill; its text is dark in the light theme and light in the dark one, like all text. */
@Composable
internal fun BubbleColor.color(): Color = Color(if (isDark()) dark else light)

/** What lies behind the messages: a ready-made wallpaper, the user's photo, or nothing. */
@Composable
internal fun ChatBackground(look: ChatLook, modifier: Modifier = Modifier) {
    val photo = look.photoFile
    val readyMade = look.readyMade
    when {
        photo != null -> {
            val context = LocalContext.current
            val image by produceState<ImageBitmap?>(null, photo) {
                value = WallpaperPhotos.load(context, photo)?.asImageBitmap()
            }
            image?.let {
                Image(
                    it,
                    contentDescription = null,
                    modifier = modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    // A bright photo is dimmed in the dark theme, so it doesn't glare.
                    colorFilter = if (isDark()) ColorFilter.tint(Color.Black.copy(alpha = 0.45f), BlendMode.SrcAtop) else null
                )
            }
        }
        readyMade != null -> Box(modifier.fillMaxSize().chatWallpaper(readyMade, isDark()))
    }
}

/** Lies behind the chat's title and quiets the wallpaper there, so the name can be read over any drawing or photo. */
@Composable
internal fun ChatLook.titleFade(): Brush {
    val wallpaper = readyMade
    val color = when {
        wallpaper == null -> MaterialTheme.colorScheme.background
        isDark() -> Color(wallpaper.darkTop)
        else -> Color(wallpaper.lightTop)
    }
    return Brush.verticalGradient(0f to color.copy(alpha = 0.85f), 0.7f to color.copy(alpha = 0.75f), 1f to color.copy(alpha = 0f))
}

/** Wallpaper and bubble color. Every tap shows right away in the chat above, which stays undimmed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatWallpaperSheet(
    look: ChatLook,
    onlyThisChat: Boolean,
    isPremium: Boolean,
    onLook: (ChatLook) -> Unit,
    onPickPhoto: () -> Unit,
    onOnlyThisChat: (Boolean) -> Unit,
    onPremium: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // A step deeper than the screen, which has no veil to set the sheet apart from.
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrimColor = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val wallpaper = stringResource(R.string.chat_wallpaper)
            Text(wallpaper, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val tile = RoundedCornerShape(14.dp)
            ChoiceRow {
                Swatch(
                    label = stringResource(R.string.chat_wallpaper_none),
                    selected = look.wallpaper.isEmpty(),
                    shape = tile,
                    size = Modifier.size(64.dp, 88.dp),
                    icon = Icons.Outlined.Block
                ) { onLook(look.copy(wallpaper = "")) }
                Swatch(
                    label = stringResource(R.string.chat_wallpaper_photo),
                    selected = look.photoFile != null,
                    shape = tile,
                    size = Modifier.size(64.dp, 88.dp),
                    icon = Icons.Outlined.AddPhotoAlternate,
                    locked = !isPremium
                ) { if (isPremium) onPickPhoto() else onPremium() }
                ChatWallpaper.entries.forEachIndexed { index, option ->
                    val locked = option.premium && !isPremium
                    Swatch(
                        label = "$wallpaper ${index + 1}",
                        selected = look.readyMade == option,
                        shape = tile,
                        size = Modifier.size(64.dp, 88.dp),
                        fill = Modifier.chatWallpaper(option, isDark(), zoom = 0.38f),
                        locked = locked
                    ) { if (locked) onPremium() else onLook(look.copy(wallpaper = option.name)) }
                }
            }
            SheetLabel(R.string.chat_bubble_color)
            val bubble = stringResource(R.string.chat_bubble_color)
            ChoiceRow {
                Swatch(
                    label = stringResource(R.string.chat_wallpaper_none),
                    selected = look.bubbleColor == null,
                    shape = CircleShape,
                    size = Modifier.size(48.dp),
                    icon = Icons.Outlined.Block
                ) { onLook(look.copy(bubble = "")) }
                BubbleColor.entries.forEachIndexed { index, option ->
                    val locked = option.premium && !isPremium
                    val color = option.color()
                    Swatch(
                        label = "$bubble ${index + 1}",
                        selected = look.bubbleColor == option,
                        shape = CircleShape,
                        size = Modifier.size(48.dp),
                        fill = Modifier.background(color),
                        locked = locked
                    ) { if (locked) onPremium() else onLook(look.copy(bubble = option.name)) }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = onlyThisChat, role = Role.Switch) {
                        if (isPremium) onOnlyThisChat(it) else onPremium()
                    }
                    .heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.chat_wallpaper_only_this),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge
                )
                if (isPremium) Switch(checked = onlyThisChat, onCheckedChange = null) else CrownBadge(size = 28.dp)
            }
        }
    }
}

@Composable
private fun SheetLabel(@StringRes text: Int) =
    Text(stringResource(text), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

@Composable
private fun ChoiceRow(content: @Composable () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(10.dp)
) { content() }

/** One choice: a filled shape or an icon, with a ring and check when chosen, a crown when Premium. */
@Composable
private fun Swatch(
    label: String,
    selected: Boolean,
    shape: Shape,
    size: Modifier,
    icon: ImageVector? = null,
    fill: Modifier? = null,
    locked: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = size
            .clip(shape)
            .then(fill ?: Modifier.background(colors.surfaceContainerHighest))
            .border(if (selected) 3.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant)
        val mark = when {
            selected && icon == null -> Icons.Filled.Check
            locked -> CrownIcon
            else -> null
        }
        if (mark != null) {
            Box(
                modifier = Modifier
                    .then(if (icon != null) Modifier.align(Alignment.BottomEnd).padding(5.dp) else Modifier)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    mark,
                    contentDescription = null,
                    tint = if (mark == CrownIcon) AccentColors.Amber else colors.onSurface,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
