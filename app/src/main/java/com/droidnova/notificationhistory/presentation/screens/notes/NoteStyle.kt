package com.droidnova.notificationhistory.presentation.screens.notes

import com.droidnova.notificationhistory.data.db.NoteEntity

internal const val MAX_NOTE_LENGTH = 2_000

/** The paper of a sticky note, as ARGB from top to bottom. Names are saved: never rename one. */
enum class NoteStyle(val top: Long, val bottom: Long, val ink: Long = 0xFF2B2620, val premium: Boolean = false) {
    YELLOW(0xFFFFF4B0, 0xFFFFE57A),
    PINK(0xFFFFDCE5, 0xFFFFBDCF),
    MINT(0xFFDDF7E5, 0xFFB2E8C6),
    SKY(0xFFDCEFFF, 0xFFB2DAFB),
    PEACH(0xFFFFE6D3, 0xFFFFCBA6),
    SUNSET(0xFFFFB199, 0xFFFFD37E, premium = true),
    AURORA(0xFFD3C5FF, 0xFFA0E9F3, premium = true),
    NIGHT(0xFF2B2D5B, 0xFF5B3F8C, ink = 0xFFFDF6E3, premium = true);

    companion object {
        /** Yellow for a name this version doesn't know (a backup from a newer one). */
        fun of(name: String): NoteStyle = entries.firstOrNull { it.name == name } ?: YELLOW
    }
}

/**
 * Whether closing the editor without Save keeps [edited]: words the user typed and changes to a
 * note already on the wall are never lost, an untouched new note is dropped.
 */
internal fun keepOnClose(original: NoteEntity, edited: NoteEntity): Boolean = when {
    edited.text.isBlank() -> false
    original.id != 0L -> edited != original
    else -> edited.text != original.text
}

/** Sticky notes a free user can have; more need Premium. */
internal const val FREE_NOTE_LIMIT = 10
