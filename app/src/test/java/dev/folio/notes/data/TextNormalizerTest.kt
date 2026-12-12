package dev.folio.notes.data

import dev.folio.notes.core.model.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun normalizeForSearch_stripsAccentsAndLowercases() {
        assertEquals("reunion", TextNormalizer.normalizeForSearch("Reunión"))
        assertEquals("ano nuevo pingüino".let { TextNormalizer.normalizeForSearch(it) }, TextNormalizer.normalizeForSearch("AÑO NUEVO PINGÜINO"))
        assertEquals("cafe creme", TextNormalizer.normalizeForSearch("Café Crème"))
    }

    @Test
    fun normalizeForSearch_preservesSqlWildcardCharactersLiterally() {
        assertEquals("100%_descuento\\ok", TextNormalizer.normalizeForSearch("100%_Descuento\\OK"))
    }

    @Test
    fun normalizeForSearch_emptyInputReturnsEmpty() {
        assertEquals("", TextNormalizer.normalizeForSearch(""))
    }

    @Test
    fun normalizeFolderKey_trimsOuterWhitespaceAndLowercases() {
        assertEquals("trabajo diario", TextNormalizer.normalizeFolderKey("  Trabajo Diario  "))
        assertEquals("ideas", TextNormalizer.normalizeFolderKey("\tIDEAS\n"))
    }

    @Test
    fun escapeSqlLikeLiteral_escapesPercentUnderscoreAndBackslash() {
        assertEquals("100\\%\\_path\\\\end", TextNormalizer.escapeSqlLikeLiteral("100%_path\\end"))
        assertEquals("plain text", TextNormalizer.escapeSqlLikeLiteral("plain text"))
        assertEquals("", TextNormalizer.escapeSqlLikeLiteral(""))
    }
}
