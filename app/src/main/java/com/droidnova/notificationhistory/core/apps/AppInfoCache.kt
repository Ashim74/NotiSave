package com.droidnova.notificationhistory.core.apps

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Process-wide cache of app labels and rasterized launcher icons keyed by package name.
 *
 * PackageManager lookups are IPC calls and adaptive icons rasterize to ~0.7 MB each at
 * intrinsic size, so every list row resolving its own icon was both slow and memory-heavy.
 * Icons are downscaled to [ICON_PX] (plenty for the 24–48 dp they are drawn at) and kept
 * in a byte-bounded LRU.
 */
/** An app's icon colors (ARGB) for its card gradient; [end] equals [start] for one-color icons. */
data class AppAccent(val start: Int, val end: Int)

object AppInfoCache {

    private const val ICON_PX = 96
    private const val MAX_ICON_CACHE_BYTES = 6 * 1024 * 1024

    /** Marks "extracted, but the icon has no usable color" (real colors are opaque). */
    private val NO_ACCENT = AppAccent(0, 0)

    private val labels = ConcurrentHashMap<String, String>()
    private val accents = ConcurrentHashMap<String, AppAccent>()
    private val missingIcons: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val icons = object : LruCache<String, ImageBitmap>(MAX_ICON_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /** Cached label. The first call per package hits PackageManager, so call off the main thread. */
    fun label(pm: PackageManager, packageName: String): String =
        labels.getOrPut(packageName) {
            runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrElse { packageName }
        }

    /** Non-blocking: returns the icon only if already rasterized. */
    fun peekIcon(packageName: String): ImageBitmap? = icons.get(packageName)

    /** Blocking: resolves and rasterizes the icon. Call from Dispatchers.IO. */
    fun loadIcon(pm: PackageManager, packageName: String): ImageBitmap? {
        icons.get(packageName)?.let { return it }
        if (packageName in missingIcons) return null
        val bitmap = runCatching {
            pm.getApplicationIcon(packageName).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
        }.getOrNull()
        if (bitmap == null) missingIcons += packageName else icons.put(packageName, bitmap)
        return bitmap
    }

    suspend fun icon(context: Context, packageName: String): ImageBitmap? =
        peekIcon(packageName)
            ?: withContext(Dispatchers.IO) { loadIcon(context.packageManager, packageName) }

    /** Non-blocking: the app's icon colors if already extracted and the icon has any. */
    fun peekAccent(packageName: String): AppAccent? = accents[packageName]?.takeIf { it != NO_ACCENT }

    /**
     * The icon's colors, or null for grey/monochrome icons (and uninstalled apps).
     * Extracted once per package; off the main thread.
     */
    suspend fun accent(context: Context, packageName: String): AppAccent? {
        accents[packageName]?.let { return it.takeIf { c -> c != NO_ACCENT } }
        return withContext(Dispatchers.Default) {
            val icon = withContext(Dispatchers.IO) { loadIcon(context.packageManager, packageName) }
                ?: return@withContext null
            val accent = runCatching { extractAccent(icon.asAndroidBitmap()) }.getOrNull()
            accents[packageName] = accent ?: NO_ACCENT
            accent
        }
    }

    /**
     * The brand color first (vibrant swatches: WhatsApp green, YouTube red), then the icon's
     * most common color of a clearly different hue, so multicolor icons get their own blend
     * (Instagram purple to orange, Google blue to red) instead of all looking alike.
     * Near-grey and near-white/black swatches are skipped; they only muddy the card.
     */
    private fun extractAccent(bitmap: Bitmap): AppAccent? {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val primary = listOfNotNull(
            palette.vibrantSwatch,
            palette.darkVibrantSwatch,
            palette.lightVibrantSwatch,
            palette.dominantSwatch,
            palette.mutedSwatch
        ).firstOrNull(::isColorful) ?: return null
        val secondary = palette.swatches
            .filter { isColorful(it) && hueDistance(it.hsl[0], primary.hsl[0]) >= MIN_HUE_GAP }
            .maxByOrNull { it.population }
        return AppAccent(start = primary.rgb, end = secondary?.rgb ?: primary.rgb)
    }

    private fun isColorful(swatch: Palette.Swatch): Boolean {
        val (_, saturation, lightness) = swatch.hsl
        return saturation >= 0.25f && lightness in 0.15f..0.85f
    }

    private fun hueDistance(a: Float, b: Float): Float {
        val d = kotlin.math.abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    /** Hues closer than this read as one color (Telegram's two blues). */
    private const val MIN_HUE_GAP = 40f

    /**
     * Forget negative results so apps installed since the last lookup resolve again.
     * Call whenever the installed-app list is refreshed.
     */
    fun invalidateMisses() {
        missingIcons.clear()
        // An unresolved label is cached as the package name itself.
        labels.entries.removeIf { (pkg, label) -> label == pkg }
    }

    fun clear() {
        labels.clear()
        missingIcons.clear()
        icons.evictAll()
        accents.clear()
    }
}
