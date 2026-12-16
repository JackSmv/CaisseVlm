package com.caisse.vlm.i18n

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

/** Languages offered in Settings. [tag] is the BCP 47 language tag; [nativeName] is never translated. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    MALAGASY("mg", "Malagasy"),
    FRENCH("fr", "Français"),
    ENGLISH("en", "English");

    val locale: Locale get() = Locale.forLanguageTag(tag)

    companion object {
        fun fromTag(tag: String?): AppLanguage? = entries.firstOrNull { it.tag == tag }
    }
}

/**
 * App language. The choice is stored in the app preferences (none = follow the phone when it uses one of
 * the supported languages, English otherwise). Activities are created with [wrap]; code without a
 * Compose context (data layer, sync) reads its texts through [string], which uses the same language.
 */
object L10n {
    private const val PREFS = "settings"
    private const val KEY_LANGUAGE = "language"

    var language: AppLanguage = AppLanguage.ENGLISH
        private set
    val locale: Locale get() = language.locale

    private var resources: Resources? = null

    /** Reads the stored language and prepares localized resources. Called by the Application. */
    fun init(context: Context) {
        val app = context.applicationContext ?: context
        language = savedLanguage(app) ?: systemLanguage()
        Locale.setDefault(locale)
        resources = localized(app).resources
    }

    /** The language explicitly chosen in Settings, if any. */
    fun savedLanguage(context: Context): AppLanguage? =
        AppLanguage.fromTag(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null))

    private fun systemLanguage(): AppLanguage {
        val system = Resources.getSystem().configuration.locales
        for (i in 0 until system.size()) AppLanguage.fromTag(system[i].language)?.let { return it }
        return AppLanguage.ENGLISH
    }

    /** Context whose resources use the app language. */
    fun wrap(base: Context): Context = localized(base)

    private fun localized(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    /** Text in the app language. Without [init] (plain JVM unit tests) a stable placeholder is returned. */
    fun string(@StringRes id: Int, vararg args: Any): String =
        resources?.getString(id, *args) ?: "[$id]"

    /**
     * Stores [lang] and restarts the screen with a new task, so every ViewModel (and the texts it
     * computed) is rebuilt in the new language.
     */
    fun change(activity: Activity, lang: AppLanguage) {
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LANGUAGE, lang.tag).commit()
        init(activity)
        activity.startActivity(
            Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        activity.finish()
    }
}
