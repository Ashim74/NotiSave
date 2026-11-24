package com.droidnova.notificationhistory.utils

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** A language the app is translated into; [tag] is a BCP 47 tag, empty for the phone's own language. */
data class Language(val tag: String, val name: String)

/**
 * The app's language. It follows the phone unless the user picks one in Settings. On Android 13+
 * the system keeps the choice (it also shows in the system's per-app language setting); before
 * that it is kept here and applied to every context through [wrap] and [applyToApp].
 */
object AppLanguage {
    /** Each one written in its own language, so it can be found whatever the app is showing. */
    val supported = listOf(
        Language("en", "English"),
        Language("hi", "हिन्दी"),
        Language("es", "Español"),
        Language("pt-BR", "Português (Brasil)"),
        Language("fr", "Français"),
        Language("de", "Deutsch"),
        Language("id", "Bahasa Indonesia"),
        Language("ru", "Русский"),
        Language("uk", "Українська"),
        Language("ja", "日本語"),
        Language("ko", "한국어"),
        Language("ar", "العربية"),
    )

    private const val PREFS = "language"
    private const val KEY = "tag"

    /** The picked language's tag, or "" when the app follows the phone. */
    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: ""
        }

    /** Switches to [tag] ("" for the phone's language) and redraws [activity] in it. */
    fun set(activity: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system recreates the activity itself.
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
            applyToApp(activity.applicationContext, tag)
            activity.recreate()
        }
    }

    /**
     * Before Android 13: moves the application's own resources to the picked language, so
     * alerts from the listener service, the reminder and the widget use it too. Call from
     * Application.onCreate.
     */
    fun applyToApp(context: Context, tag: String = current(context)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        val locale = if (tag.isEmpty()) Resources.getSystem().configuration.locales[0] else Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val app = context.applicationContext.resources
        @Suppress("DEPRECATION")
        app.updateConfiguration(Configuration(app.configuration).apply { setLocales(LocaleList(locale)) }, app.displayMetrics)
    }

    /** Before Android 13: [base] with the picked language applied; unchanged when following the phone. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = current(base).ifEmpty { return base }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocales(LocaleList(locale)) }
        return base.createConfigurationContext(config)
    }
}
