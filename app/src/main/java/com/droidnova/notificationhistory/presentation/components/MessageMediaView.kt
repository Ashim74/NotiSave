package com.droidnova.notificationhistory.presentation.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.AppDatabase
import com.droidnova.notificationhistory.data.model.NotificationModel
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens
import com.droidnova.notificationhistory.service.MediaKind
import com.droidnova.notificationhistory.service.SavedMedia
import com.droidnova.notificationhistory.utils.CrashReporter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The saved photo or voice note of a chat message (Premium). Shows nothing when the row has
 * none or its file is gone (cleared, or restored from a backup on another phone).
 */
@Composable
fun MessageMedia(
    notification: NotificationModel,
    modifier: Modifier = Modifier,
    /**
     * Follow the database instead of [notification]'s copy: a dialog opened right after a
     * message arrived would otherwise miss the photo that attaches seconds later. Lists patch
     * their rows instead (one query each), so only single-message views should set this.
     */
    live: Boolean = false
) {
    val context = LocalContext.current
    val (name, type) = if (live) {
        rememberLiveMedia(notification)
    } else {
        notification.mediaPath to notification.mediaType
    }
    if (name == null) return
    val file = remember(name) { SavedMedia.file(context, name) } ?: return
    when (MediaKind.fromStored(type)) {
        MediaKind.IMAGE -> SavedPhoto(file, modifier)
        MediaKind.AUDIO -> VoiceNotePlayer(file, modifier)
        null -> Unit
    }
}

/**
 * A square tile for a gallery grid: the photo cropped to fill, or a mic for a voice note.
 * Tapping is left to the caller (it opens the message, where a voice note plays).
 */
@Composable
fun MediaThumbnail(notification: NotificationModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember(notification.mediaPath) {
        notification.mediaPath?.let { SavedMedia.file(context, it) }
    }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when {
            file == null -> Unit
            MediaKind.fromStored(notification.mediaType) == MediaKind.AUDIO -> Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.media_play_voice_note),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            else -> {
                val bitmap by rememberDecodedBitmap(file, maxSide = GRID_THUMBNAIL_SIDE)
                bitmap?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = stringResource(R.string.media_photo_description),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }
    }
}

/** The row's current media, re-read whenever any media is attached or cleared. */
@Composable
private fun rememberLiveMedia(notification: NotificationModel): Pair<String?, String?> {
    val context = LocalContext.current
    val dao = remember { AppDatabase.getInstance(context).notificationDao() }
    val mediaVersion by dao.observeMediaCount().collectAsState(initial = -1)
    val current by produceState(
        initialValue = notification.mediaPath to notification.mediaType,
        notification.id,
        mediaVersion
    ) {
        if (mediaVersion < 0) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                dao.getMediaForIds(listOf(notification.id)).firstOrNull()
                    .let { it?.mediaPath to it?.mediaType }
            }.getOrDefault(value)
        }
    }
    return current
}

@Composable
private fun SavedPhoto(file: File, modifier: Modifier) {
    val thumbnail by rememberDecodedBitmap(file, maxSide = THUMBNAIL_SIDE)
    var fullScreen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Dimens.TileCornerRadius)
    val bitmap = thumbnail
    if (bitmap == null) {
        // Keeps the bubble's height steady while the thumbnail decodes.
        Box(
            modifier
                .size(width = 200.dp, height = 150.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.media_photo_description),
            modifier = modifier
                .widthIn(max = 280.dp)
                .heightIn(max = 260.dp)
                .clip(shape)
                .clickable { fullScreen = true },
            contentScale = ContentScale.Fit
        )
    }
    if (fullScreen) FullScreenPhoto(file, onDismiss = { fullScreen = false })
}

@Composable
private fun FullScreenPhoto(file: File, onDismiss: () -> Unit) {
    val full by rememberDecodedBitmap(file, maxSide = FULL_SCREEN_SIDE)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            full?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = stringResource(R.string.media_photo_description),
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

/** Decodes off the main thread, downsampled so a list of photos never holds full-size bitmaps. */
@Composable
private fun rememberDecodedBitmap(file: File, maxSide: Int) =
    produceState<Bitmap?>(initialValue = null, file, maxSide) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                val options = BitmapFactory.Options().apply {
                    inSampleSize = SavedMedia.sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSide)
                }
                BitmapFactory.decodeFile(file.path, options)
            }.onFailure(CrashReporter::record).getOrNull()
        }
    }

@Composable
private fun VoiceNotePlayer(file: File, modifier: Modifier) {
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(file) { mutableStateOf(false) }
    var progress by remember(file) { mutableFloatStateOf(0f) }
    var durationMs by remember(file) { mutableIntStateOf(0) }

    // Reads the length up front so the row can show it before anything plays.
    LaunchedEffect(file) {
        durationMs = withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().run {
                    setDataSource(file.path)
                    prepare()
                    duration.also { release() }
                }
            }.getOrDefault(0)
        }
    }
    DisposableEffect(file) {
        onDispose {
            player?.release()
            player = null
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            val current = player ?: break
            val total = current.duration.takeIf { it > 0 } ?: break
            progress = current.currentPosition.toFloat() / total
            delay(PROGRESS_TICK_MS)
        }
    }

    fun toggle() {
        val current = player ?: runCatching {
            MediaPlayer().apply {
                setDataSource(file.path)
                prepare()
                setOnCompletionListener {
                    playing = false
                    progress = 0f
                    it.seekTo(0)
                }
            }
        }.onFailure(CrashReporter::record).getOrNull()?.also { player = it } ?: return
        if (current.isPlaying) {
            current.pause()
            playing = false
        } else {
            current.start()
            playing = true
        }
    }

    Row(
        modifier = modifier
            .widthIn(min = 200.dp, max = 280.dp)
            .clip(RoundedCornerShape(Dimens.TileCornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = ::toggle) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (playing) R.string.media_pause_voice_note else R.string.media_play_voice_note
                    ),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = formatDuration(durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun formatDuration(ms: Int): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return stringResource(R.string.duration_minutes_seconds, totalSeconds / 60, totalSeconds % 60)
}

private const val THUMBNAIL_SIDE = 720
private const val GRID_THUMBNAIL_SIDE = 360
private const val FULL_SCREEN_SIDE = 1600
private const val PROGRESS_TICK_MS = 200L
