package dev.folio.notes.feature.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutContentTest {
    private val catalog = """
        {
          "components": [
            {"id": "zeta", "name": "Zeta \"lib\"", "version": "2.0", "author": "Z", "spdx": "MIT",
             "licenseName": "MIT License", "copyright": "Copyright (c) Z", "url": "https://z.example",
             "licenseText": "mit"},
            {"id": "alpha", "name": "alpha kit", "version": "1.0", "author": "Aé", "spdx": "Apache-2.0",
             "licenseName": "", "copyright": "", "url": "", "licenseText": "missing"},
            {"id": "nameless", "name": ""},
            {"id": "alpha", "name": "Duplicate"}
          ],
          "licenseTexts": {"mit": "license_mit_fluent", "apache_2_0": "license_apache_2_0"}
        }
    """.trimIndent()

    @Test fun licenseCatalogIsAlphabeticalAndResolvesTexts() {
        val parsed = LicenseCatalog.parse(catalog)
        assertEquals(listOf("alpha", "zeta"), parsed.map { it.id })
        val zeta = parsed[1]
        assertEquals("Zeta \"lib\"", zeta.name)
        assertEquals("license_mit_fluent", zeta.licenseResource)
        val alpha = parsed[0]
        assertEquals("Aé", alpha.author)
        // An empty licence name falls back to the SPDX id; an unknown text key has no resource.
        assertEquals("Apache-2.0", alpha.licenseName)
        assertNull(alpha.licenseResource)
    }

    @Test fun malformedCatalogIsEmpty() {
        assertTrue(LicenseCatalog.parse("").isEmpty())
        assertTrue(LicenseCatalog.parse("{\"components\": [").isEmpty())
        assertTrue(LicenseCatalog.parse("[]").isEmpty())
        assertTrue(LicenseCatalog.parse("{\"components\":[]}").isEmpty())
    }

    @Test fun versionLabelMarksOnlyReviewBuilds() {
        assertTrue(AboutVersion.isReview("dev.folio.notes.review", "release"))
        assertTrue(AboutVersion.isReview("dev.folio.notes", "review"))
        assertFalse(AboutVersion.isReview("dev.folio.notes", "release"))
        assertFalse(AboutVersion.isReview("dev.folio.notes.debug", "debug"))
        assertEquals("Folio 0.4.2 (10)", AboutVersion.clipboardText("0.4.2", 10))
    }

    @Test fun projectLinksPointAtFolioAndCreditsAtTheDeveloper() {
        assertEquals("https://github.com/Bruno0416/folio", AboutLinks.REPOSITORY)
        assertEquals("https://github.com/Bruno0416", AboutLinks.DEVELOPER_PROFILE)
        assertFalse(AboutLinks.ISSUES_AND_RELEASES_PUBLISHED)
        assertFalse(AboutLinks.PROJECT_LICENSE_APPROVED)
    }

    @Test fun bundledPrivacyPolicyCarriesNoDraftMarker() {
        val policy = java.io.File("../PRIVACY.md").takeIf { it.exists() } ?: java.io.File("PRIVACY.md")
        val text = policy.readText()
        listOf("Draft —", "pending owner approval", "not yet an approved", "Pending review").forEach { marker ->
            assertFalse("PRIVACY.md still contains '$marker'", text.contains(marker, ignoreCase = true))
        }
    }

    @Test fun documentMarkdownDropsQuoteMarkers() {
        assertEquals(
            listOf(DocumentBlock.Paragraph("Draft notice")),
            DocumentMarkdown.parse("> Draft notice\n"),
        )
    }

    @Test fun documentMarkdownParsesSubset() {
        val blocks = DocumentMarkdown.parse("# Title\n\nFirst line\nsecond line\n\n## Data\n- one **bold**\n* two\n")
        assertEquals(
            listOf(
                DocumentBlock.Heading(1, "Title"),
                DocumentBlock.Paragraph("First line second line"),
                DocumentBlock.Heading(2, "Data"),
                DocumentBlock.Bullet("one **bold**"),
                DocumentBlock.Bullet("two"),
            ),
            blocks,
        )
        assertEquals(
            listOf(InlineSpan("one ", false), InlineSpan("bold", true), InlineSpan(" and **open", false)),
            DocumentMarkdown.inline("one **bold** and **open"),
        )
    }
}
