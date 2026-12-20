package app.phoneinput.desktop

import app.phoneinput.ui.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.prefs.Preferences

/**
 * The desktop app's language: the computer's own (the default) or one the user picked. Compose resources read
 * [Locale.getDefault], so switching sets it and bumps [language]; the UI redraws under `key(language)`.
 */
object DesktopLocale {
    private const val KEY = "language"
    private val prefs = Preferences.userRoot().node("app/phoneinput")

    /** The computer's language as the JVM started with it, before any override. */
    val systemLocale: Locale = Locale.getDefault()

    private val _language = MutableStateFlow(AppLanguage.of(prefs.get(KEY, "")))
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    /** Applies the saved choice; call first thing in main, before any text is loaded. */
    fun init() = apply(_language.value)

    fun set(language: AppLanguage) {
        if (language == _language.value) return
        prefs.put(KEY, language.tag)
        apply(language)
        _language.value = language
    }

    private fun apply(language: AppLanguage) {
        Locale.setDefault(
            if (language == AppLanguage.System) Locale.forLanguageTag(AppLanguage.systemResourceTag(systemLocale.toLanguageTag()))
            else Locale.forLanguageTag(language.tag),
        )
    }
}
