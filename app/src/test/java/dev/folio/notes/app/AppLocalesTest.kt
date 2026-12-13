package dev.folio.notes.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLocalesTest {

    @Test
    fun offersAtLeastTwentyDistinctLanguages() {
        assertTrue(AppLocales.supported.size >= 20)
        assertEquals(AppLocales.supported.size, AppLocales.supported.toSet().size)
    }

    @Test
    fun platformTagsMapToSupportedResources() {
        assertEquals("pt-BR", AppLocales.normalize("pt-BR"))
        assertEquals("zh-Hans", AppLocales.normalize("zh-Hans-CN"))
        assertEquals("zh-Hant", AppLocales.normalize("zh-TW"))
        assertEquals("zh-Hans", AppLocales.normalize("zh-CN"))
        assertEquals("de", AppLocales.normalize("de-AT"))
        assertEquals("ar", AppLocales.normalize("ar-EG"))
        // Android reports Indonesian with its legacy code.
        assertEquals("id", AppLocales.normalize("in-ID"))
        assertEquals("id", AppLocales.normalize("id-ID"))
    }

    @Test
    fun nativeNamesAreWrittenInTheirOwnLanguage() {
        assertEquals("Deutsch", AppLocales.nativeName("de"))
        assertEquals("Español", AppLocales.nativeName("es"))
        assertTrue(AppLocales.nativeName("ja").startsWith("日本語"))
    }
}
