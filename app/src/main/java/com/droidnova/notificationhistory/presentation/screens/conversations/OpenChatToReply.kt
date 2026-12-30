package com.droidnova.notificationhistory.presentation.screens.conversations

import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.presentation.components.ReplyNoticeDialog
import com.droidnova.notificationhistory.presentation.dialogs.PremiumUpsell
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.utils.Analytics

internal const val REPLY_SOURCE_ACTION_SHEET = "action_sheet"
internal const val REPLY_SOURCE_CHAT = "chat"

/** Replying is free for everyone for now; set to false to make it Premium again. */
private const val REPLY_FREE_FOR_ALL = true

/** Whether this user may reply from the app. */
internal fun isReplyUnlocked(isPremium: Boolean): Boolean = REPLY_FREE_FOR_ALL || isPremium

/** A free user tapped a crowned Reply; [source] says where. */
internal fun logReplyLocked(context: Context, source: String) {
    Analytics.log(
        context,
        Analytics.REPLY_LOCKED_TAPPED,
        Bundle().apply { putString(Analytics.PARAM_SOURCE, source) }
    )
}

/**
 * Returns the action for a Reply tap: opens the chat, but the very first time shows
 * [ReplyNoticeDialog] and only continues once the user taps "Got it". While replying is locked
 * (see [isReplyUnlocked]) it opens the Premium sheet instead.
 */
@Composable
fun rememberOpenChatToReply(
    mainViewModel: MainViewModel,
    navController: NavController
): (conversationKey: String) -> Unit {
    val context = LocalContext.current
    val isPremium by mainViewModel.isPremium.collectAsState()
    val noticeShown by mainViewModel.replyNoticeShown.collectAsState()
    var pendingKey by remember { mutableStateOf<String?>(null) }
    var showPremium by remember { mutableStateOf(false) }
    val openChat = { key: String ->
        navController.navigate(Screens.ConversationDetail.createRoute(key))
    }

    pendingKey?.let { key ->
        ReplyNoticeDialog(
            onGotIt = {
                mainViewModel.markReplyNoticeShown()
                pendingKey = null
                openChat(key)
            },
            // Closing it without "Got it" keeps the notice for the next tap.
            onDismiss = { pendingKey = null }
        )
    }
    PremiumUpsell(mainViewModel, visible = showPremium, onDismiss = { showPremium = false })

    return { key ->
        when {
            !isReplyUnlocked(isPremium) -> {
                logReplyLocked(context, REPLY_SOURCE_ACTION_SHEET)
                showPremium = true
            }
            noticeShown -> openChat(key)
            else -> pendingKey = key
        }
    }
}
