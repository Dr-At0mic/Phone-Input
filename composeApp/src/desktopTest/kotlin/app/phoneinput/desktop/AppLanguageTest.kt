package app.phoneinput.desktop

import app.phoneinput.ui.AppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {
    @Test
    fun exactTags() {
        AppLanguage.entries.filter { it != AppLanguage.System }.forEach { assertEquals(it, AppLanguage.of(it.tag)) }
    }

    @Test
    fun blankOrUnknownIsSystem() {
        assertEquals(AppLanguage.System, AppLanguage.of(null))
        assertEquals(AppLanguage.System, AppLanguage.of(""))
        assertEquals(AppLanguage.System, AppLanguage.of("de-DE"))
    }

    @Test
    fun closeVariants() {
        assertEquals(AppLanguage.Spanish, AppLanguage.of("es-MX"))
        assertEquals(AppLanguage.PortugueseBrazil, AppLanguage.of("pt"))
        assertEquals(AppLanguage.PortugueseBrazil, AppLanguage.of("pt_PT"))
        assertEquals(AppLanguage.ChineseSimplified, AppLanguage.of("zh"))
        assertEquals(AppLanguage.ChineseSimplified, AppLanguage.of("zh-Hans-CN"))
        assertEquals(AppLanguage.ChineseTraditional, AppLanguage.of("zh-Hant"))
        assertEquals(AppLanguage.ChineseTraditional, AppLanguage.of("zh-HK"))
        assertEquals(AppLanguage.English, AppLanguage.of("en-GB"))
    }

    @Test
    fun traditionalChineseOutsideTaiwanUsesTheTraditionalText() {
        assertEquals("zh-TW", AppLanguage.systemResourceTag("zh-HK"))
        assertEquals("zh-TW", AppLanguage.systemResourceTag("zh-Hant-MO"))
        assertEquals("zh-TW", AppLanguage.systemResourceTag("zh-Hant"))
        assertEquals("zh-Hant-TW", AppLanguage.systemResourceTag("zh-Hant-TW"))
        assertEquals("zh-CN", AppLanguage.systemResourceTag("zh-CN"))
        assertEquals("en-US", AppLanguage.systemResourceTag("en-US"))
    }
}
