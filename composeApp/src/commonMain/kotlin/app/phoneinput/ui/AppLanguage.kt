package app.phoneinput.ui

/**
 * The languages the apps are translated into. [System] follows the phone's or computer's language
 * (and switches with it); the others are a manual override.
 *
 * [tag] is a BCP 47 tag matching the resource folders (values-es, values-pt-rBR, values-zh, values-zh-rTW).
 * [nativeName] is never translated: people look for their own language written in it.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    System("", ""),
    English("en", "English"),
    Spanish("es", "Español"),
    PortugueseBrazil("pt-BR", "Português (Brasil)"),
    ChineseSimplified("zh-CN", "简体中文"),
    ChineseTraditional("zh-TW", "繁體中文");

    companion object {
        /**
         * The entry for a saved or system-reported tag. Accepts close variants ("pt", "zh-Hant-HK", "es-MX"),
         * so a language chosen in Android's own settings still shows as selected here. Unknown or blank: [System].
         */
        fun of(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return System
            entries.firstOrNull { it != System && it.tag.equals(tag, ignoreCase = true) }?.let { return it }
            val parts = tag.replace('_', '-').split('-').map { it.lowercase() }
            return when (parts.first()) {
                "en" -> English
                "es" -> Spanish
                "pt" -> PortugueseBrazil
                "zh" -> if (parts.any { it == "hant" || it == "tw" || it == "hk" || it == "mo" }) ChineseTraditional else ChineseSimplified
                else -> System
            }
        }

        /**
         * The locale tag to load text in when following the system language. Text lookup only knows
         * language + region, so Traditional Chinese outside Taiwan (Hong Kong, Macau, "zh-Hant") would get
         * the Simplified text in values-zh; send it to the Traditional text in values-zh-rTW instead.
         */
        fun systemResourceTag(systemTag: String): String {
            val parts = systemTag.replace('_', '-').split('-').map { it.lowercase() }
            return if (of(systemTag) == ChineseTraditional && "tw" !in parts) ChineseTraditional.tag else systemTag
        }
    }
}
