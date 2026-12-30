package com.droidnova.notificationhistory.presentation.screens

import com.droidnova.notificationhistory.data.db.NoteEntity
import com.droidnova.notificationhistory.presentation.screens.notes.NoteStyle
import com.droidnova.notificationhistory.presentation.screens.notes.keepOnClose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteStyleTest {

    private val fresh = NoteEntity(text = "Hi", author = "Ali", style = "YELLOW", handwriting = true, createdAt = 1)
    private val saved = fresh.copy(id = 4)

    @Test
    fun unknownStyleFallsBackToYellow() {
        assertEquals(NoteStyle.MINT, NoteStyle.of("MINT"))
        assertEquals(NoteStyle.YELLOW, NoteStyle.of("FROM_THE_FUTURE"))
    }

    @Test
    fun untouchedNewNoteIsDropped() {
        assertFalse(keepOnClose(fresh, fresh))
        assertFalse(keepOnClose(fresh, fresh.copy(style = "PINK")))
    }

    @Test
    fun typedWordsAndChangesToASavedNoteAreKept() {
        assertTrue(keepOnClose(fresh, fresh.copy(text = "Hi there")))
        assertTrue(keepOnClose(saved, saved.copy(style = "PINK")))
        assertFalse(keepOnClose(saved, saved))
    }

    @Test
    fun emptiedNoteIsNotSaved() {
        assertFalse(keepOnClose(saved, saved.copy(text = " ")))
    }
}
