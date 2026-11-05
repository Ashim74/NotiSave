package com.droidnova.notificationhistory.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedMediaTest {

    @Test
    fun `mime types from WhatsApp map to the right kind`() {
        assertEquals(MediaKind.IMAGE, MediaKind.fromMimeType("image/jpeg"))
        assertEquals(MediaKind.AUDIO, MediaKind.fromMimeType("audio/ogg; codecs=opus"))
        assertEquals(MediaKind.IMAGE, MediaKind.fromMimeType("IMAGE/PNG"))
    }

    @Test
    fun `other or missing mime types are not saved`() {
        assertNull(MediaKind.fromMimeType(null))
        assertNull(MediaKind.fromMimeType("video/mp4"))
        assertNull(MediaKind.fromMimeType("application/pdf"))
    }

    @Test
    fun `stored value round trips`() {
        MediaKind.entries.forEach { assertEquals(it, MediaKind.fromStored(it.storedValue)) }
        assertNull(MediaKind.fromStored("video"))
    }

    @Test
    fun `after keep saving the popup returns at the next 500 MB step`() {
        val mb = 1000L * 1000
        assertEquals(500 * mb, SavedMedia.WARN_STEP_BYTES)
        assertEquals(1000 * mb, SavedMedia.nextWarnAt(500 * mb))
        assertEquals(1000 * mb, SavedMedia.nextWarnAt(730 * mb))
        assertEquals(1500 * mb, SavedMedia.nextWarnAt(1000 * mb))
    }

    @Test
    fun `sample size halves only while the result stays at least the target`() {
        assertEquals(1, SavedMedia.sampleSizeFor(1200, 900, 1600))
        assertEquals(1, SavedMedia.sampleSizeFor(3000, 2000, 1600))
        assertEquals(2, SavedMedia.sampleSizeFor(4000, 3000, 1600))
        assertEquals(4, SavedMedia.sampleSizeFor(8000, 6000, 1600))
    }
}
