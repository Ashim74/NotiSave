package com.droidnova.notificationhistory.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.droidnova.notificationhistory.data.datastore.UserPreferences
import kotlinx.coroutines.delay

/**
 * The end of an ad-free period earned with the old "watch an ad" offer (epoch millis), or null while it is still being read or
 * when there is none. Turns back to null by itself the moment the period runs out.
 */
@Composable
fun rememberAdFreeUntil(): Long? {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    // null until read, so nothing flashes an ad before we know
    val until by prefs.adFreeUntil.collectAsState(initial = null)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        now = System.currentTimeMillis()
        val end = until ?: return@LaunchedEffect
        if (end > now) {
            delay(end - now)
            now = System.currentTimeMillis()
        }
    }
    return until?.takeIf { it > now }
}

/** True when ads may be shown: not premium, preference read, and no ad-free period running. */
@Composable
fun rememberShowAds(isPremium: Boolean): Boolean {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    val until by prefs.adFreeUntil.collectAsState(initial = null)
    val adFreeUntil = rememberAdFreeUntil()
    return !isPremium && until != null && adFreeUntil == null
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
