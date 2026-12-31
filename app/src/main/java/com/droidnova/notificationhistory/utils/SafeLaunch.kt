package com.droidnova.notificationhistory.utils

import android.content.Context
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import com.droidnova.notificationhistory.R

/**
 * Opens a system picker; says so on the few phones that have none, instead of closing the app.
 * False when it did not open, so no result will come.
 */
fun <I> ActivityResultLauncher<I>.launchSafely(context: Context, input: I): Boolean =
    runCatching { launch(input) }.onFailure { error ->
        CrashReporter.record(error)
        Toast.makeText(context, R.string.something_went_wrong, Toast.LENGTH_SHORT).show()
    }.isSuccess
