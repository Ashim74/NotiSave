package com.droidnova.notificationhistory.data.model

/**
 * Ready-made chat wallpapers: a soft color, ARGB from top to bottom, with small drawings on it (see
 * ChatWallpaperArt). A little deeper in the dark theme. Names are saved: never rename one.
 */
enum class ChatWallpaper(
    val lightTop: Long,
    val lightBottom: Long,
    val darkTop: Long,
    val darkBottom: Long,
    val premium: Boolean = true
) {
    FLOWERS(0xFFD9EDDD, 0xFFE8F3D8, 0xFF56775F, 0xFF66795A, premium = false),
    HEARTS(0xFFFBDCE4, 0xFFFCE8E4, 0xFF85586A, 0xFF8A6464),
    ROSES(0xFFFBEEE2, 0xFFF9E0E3, 0xFF7E6262, 0xFF815C6A, premium = false),
    ICE(0xFFD2E7F6, 0xFFE4F1F9, 0xFF4F718C, 0xFF5D8496),
    SAKURA(0xFFE9DFF5, 0xFFF8E3EE, 0xFF6C5A86, 0xFF82607A),
    SUNFLOWERS(0xFFFDF1D0, 0xFFFAE6C8, 0xFF80704A, 0xFF85694A),
    BUTTERFLIES(0xFFE2E0F7, 0xFFDCEDF4, 0xFF635F90, 0xFF58768A),
    MOON(0xFFD6DEF5, 0xFFE7DDF4, 0xFF4E5A8C, 0xFF665A8C)
}

/** Colors for the bubbles of received messages. Names are saved: never rename one. */
enum class BubbleColor(val light: Long, val dark: Long, val premium: Boolean = false) {
    WHITE(0xFFFFFFFF, 0xFF353940),
    GREEN(0xFFD9F0DD, 0xFF2A4A36),
    BLUE(0xFFDAE8F8, 0xFF294563, premium = true),
    PURPLE(0xFFE8E0F8, 0xFF43395F, premium = true),
    PINK(0xFFF8DFE7, 0xFF553746, premium = true),
    AMBER(0xFFF8EACB, 0xFF4E422A, premium = true)
}

/** How a chat looks. Blank = None: no wallpaper, the app's own bubble color. */
data class ChatLook(
    /** A [ChatWallpaper] name, or [PHOTO_PREFIX] and the file of the user's own photo (Premium). */
    val wallpaper: String = "",
    /** A [BubbleColor] name. */
    val bubble: String = ""
) {
    val readyMade: ChatWallpaper? get() = ChatWallpaper.entries.find { it.name == wallpaper }
    val bubbleColor: BubbleColor? get() = BubbleColor.entries.find { it.name == bubble }
    val photoFile: String?
        get() = wallpaper.takeIf { it.startsWith(PHOTO_PREFIX) }?.removePrefix(PHOTO_PREFIX)?.ifEmpty { null }

    /** Without Premium its choices fall back to [DEFAULT]; they return with Premium. */
    fun forPlan(premium: Boolean): ChatLook = if (premium) this else ChatLook(
        wallpaper = if (photoFile != null || readyMade?.premium == true) DEFAULT.wallpaper else wallpaper,
        bubble = if (bubbleColor?.premium == true) DEFAULT.bubble else bubble
    )

    fun encode(): String = "$wallpaper|$bubble"

    companion object {
        const val PHOTO_PREFIX = "photo:"

        /** Every chat, until the user chooses something else. Both are free. */
        val DEFAULT = ChatLook(ChatWallpaper.ROSES.name, BubbleColor.WHITE.name)

        /** The saved look of all chats; [DEFAULT] when nothing was ever chosen (None is a choice). */
        fun ofAllChats(saved: String?): ChatLook = saved?.let(::decode) ?: DEFAULT

        fun decode(text: String): ChatLook = ChatLook(text.substringBefore('|'), text.substringAfter('|', ""))
    }
}

/** The look of all chats, and of the chats that have their own (Premium), by conversationKey. */
data class ChatLooks(val all: ChatLook = ChatLook.DEFAULT, val own: Map<String, ChatLook> = emptyMap()) {

    fun hasOwn(conversationKey: String, premium: Boolean): Boolean = premium && conversationKey in own

    fun of(conversationKey: String, premium: Boolean): ChatLook =
        (own[conversationKey].takeIf { premium } ?: all).forPlan(premium)

    /** Photo files still in use; the others can go. */
    fun photoFiles(): Set<String> = (own.values + all).mapNotNullTo(HashSet()) { it.photoFile }
}
