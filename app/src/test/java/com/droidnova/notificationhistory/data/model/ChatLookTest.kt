package com.droidnova.notificationhistory.data.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.droidnova.notificationhistory.data_shared.ThemeColor
import com.droidnova.notificationhistory.presentation.ui.theme.scheme
import com.droidnova.notificationhistory.utils.WallpaperPhotos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLookTest {

    private val photo = ChatLook(wallpaper = ChatLook.PHOTO_PREFIX + "1.jpg", bubble = "PINK")

    @Test
    fun aLookSurvivesSaving() {
        listOf(ChatLook(), photo, ChatLook("FLOWERS", ""), ChatLook("", "GREEN")).forEach {
            assertEquals(it, ChatLook.decode(it.encode()))
        }
        assertEquals("1.jpg", photo.photoFile)
    }

    @Test
    fun withoutPremiumOnlyFreeChoicesShow() {
        assertEquals(ChatLook.DEFAULT, photo.forPlan(premium = false))
        assertEquals(photo, photo.forPlan(premium = true))
        assertEquals(ChatLook("FLOWERS", "GREEN"), ChatLook("FLOWERS", "GREEN").forPlan(premium = false))
        assertEquals(ChatLook("ROSES", "GREEN"), ChatLook("MOON", "GREEN").forPlan(premium = false))
        assertEquals(ChatLook(), ChatLook().forPlan(premium = false))
    }

    @Test
    fun rosesAndWhiteUntilTheUserChooses() {
        assertEquals(ChatLook("ROSES", "WHITE"), ChatLook.ofAllChats(null))
        assertEquals(ChatLook.DEFAULT, ChatLook.DEFAULT.forPlan(premium = false))
        assertEquals(ChatLook(), ChatLook.ofAllChats(ChatLook().encode()))
    }

    @Test
    fun theFreeChoices() {
        assertEquals(listOf(ChatWallpaper.FLOWERS, ChatWallpaper.ROSES), ChatWallpaper.entries.filter { !it.premium })
        assertEquals(listOf(BubbleColor.WHITE, BubbleColor.GREEN), BubbleColor.entries.filter { !it.premium })
    }

    @Test
    fun aChatsOwnLookWinsWithPremiumOnly() {
        val looks = ChatLooks(all = ChatLook("FLOWERS"), own = mapOf("a" to photo))
        assertEquals(photo, looks.of("a", premium = true))
        assertEquals(ChatLook("FLOWERS"), looks.of("b", premium = true))
        assertEquals(ChatLook("FLOWERS"), looks.of("a", premium = false))
        assertTrue(looks.hasOwn("a", premium = true))
        assertFalse(looks.hasOwn("a", premium = false))
        assertEquals(setOf("1.jpg"), looks.photoFiles())
    }

    /** The message, the time and the sender's name on every bubble color, in every app theme. */
    @Test
    fun textIsReadableOnEveryBubble() {
        val unreadable = ThemeColor.entries.flatMap { theme ->
            listOf(true, false).flatMap { dark ->
                val colors = theme.scheme(dark)
                BubbleColor.entries.flatMap { bubble ->
                    val fill = Color(if (dark) bubble.dark else bubble.light)
                    listOf(colors.onBackground, colors.onSurfaceVariant, colors.primary)
                        .map { contrast(it, fill) }
                        .filter { it < 4.5f }
                        .map { "$theme dark=$dark $bubble $it" }
                }
            }
        }
        assertEquals(emptyList<String>(), unreadable)
    }

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun largePhotosAreScaledDown() {
        assertEquals(1, WallpaperPhotos.sampleSize(2000, 2000))
        assertEquals(4, WallpaperPhotos.sampleSize(6000, 2000))
    }
}
