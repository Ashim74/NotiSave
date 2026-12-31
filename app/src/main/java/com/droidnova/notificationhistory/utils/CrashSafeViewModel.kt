package com.droidnova.notificationhistory.utils

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/** A ViewModel whose failed background jobs are reported instead of closing the app. */
abstract class CrashSafeViewModel(application: Application) : AndroidViewModel(application) {

    /** Used in place of the library's extension of the same name. */
    protected val viewModelScope: CoroutineScope = crashSafeScope()

    init {
        addCloseable { viewModelScope.cancel() }
    }
}
