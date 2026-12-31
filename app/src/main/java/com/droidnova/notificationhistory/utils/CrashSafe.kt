package com.droidnova.notificationhistory.utils

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Reports a failed background job instead of closing the app. */
val crashSafeHandler = CoroutineExceptionHandler { _, error ->
    Log.e("CrashSafe", "Background job failed", error)
    CrashReporter.record(error)
}

/**
 * The scope for a ViewModel: like the default one, but a job that fails (full storage, locked
 * database) is reported and the rest of the screen goes on.
 */
fun crashSafeScope(): CoroutineScope =
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashSafeHandler)

/** [block]'s result, or [fallback] when it fails; the failure is reported. */
suspend fun <T> orFallback(fallback: T, block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    CrashReporter.record(e)
    fallback
}
