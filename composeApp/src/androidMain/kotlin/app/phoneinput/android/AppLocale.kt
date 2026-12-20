package app.phoneinput.android

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import app.phoneinput.ui.AppLanguage
import java.util.Locale

/**
 * The app's language: the phone's own (the default, which switches whenever the phone's language does) or a
 * language the user picked.
 *
 * Android 13+: Android's per-app language ([LocaleManager]). It survives restarts, applies to the whole app and
 * shows in Settings › Apps › PhoneInput › Language, where changing it changes the app too.
 * Android 8–12: the choice is saved here and applied to each activity / service context in attachBaseContext.
 */
object AppLocale {
    private const val PREFS = "phoneinput"
    private const val KEY = "language"

    private val perAppSupported get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** The phone's own language, whatever the app is set to. */
    val systemLocale: Locale get() = Resources.getSystem().configuration.locales[0]

    fun current(context: Context): AppLanguage =
        if (perAppSupported) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales == null || locales.isEmpty) AppLanguage.System else AppLanguage.of(locales[0].toLanguageTag())
        } else {
            AppLanguage.of(prefs(context).getString(KEY, ""))
        }

    /** Switches the language and redraws [activity] in it. */
    fun set(activity: Activity, language: AppLanguage) {
        if (current(activity) == language) return
        if (perAppSupported) {
            // Android recreates the activity and updates services itself.
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (language == AppLanguage.System) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
            return
        }
        prefs(activity).edit().putString(KEY, language.tag).commit()
        // Notifications and messages built from the application context pick it up without a restart.
        val app = activity.applicationContext
        @Suppress("DEPRECATION")
        app.resources.updateConfiguration(configFor(app, language), app.resources.displayMetrics)
        activity.recreate()
    }

    /** For attachBaseContext of the application, activities and services (Android 8–12; a no-op on 13+). */
    fun wrap(base: Context): Context {
        if (perAppSupported) return base
        val language = AppLanguage.of(prefs(base).getString(KEY, ""))
        return base.createConfigurationContext(configFor(base, language))
    }

    /**
     * Android 13+ on the system language: Android sets Java's default locale from the system, and Compose reads
     * its text from that. Point Traditional Chinese outside Taiwan at the Traditional text (see
     * [AppLanguage.systemResourceTag]). Call from onCreate of the app and activities; a no-op otherwise.
     */
    fun fixSystemDefault(context: Context) {
        if (!perAppSupported || current(context) != AppLanguage.System) return
        val tag = AppLanguage.systemResourceTag(systemLocale.toLanguageTag())
        if (tag != systemLocale.toLanguageTag()) Locale.setDefault(Locale.forLanguageTag(tag))
    }

    private fun configFor(context: Context, language: AppLanguage): Configuration {
        val locale =
            if (language == AppLanguage.System) Locale.forLanguageTag(AppLanguage.systemResourceTag(systemLocale.toLanguageTag()))
            else Locale.forLanguageTag(language.tag)
        // Compose (and String.format) read the default locale.
        Locale.setDefault(locale)
        return Configuration(context.resources.configuration).apply { setLocales(LocaleList(locale)) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Applies the saved language to the application context on Android 8–12 (used by receivers and app-context strings). */
class PhoneInputApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        AppLocale.fixSystemDefault(this)
    }
}
