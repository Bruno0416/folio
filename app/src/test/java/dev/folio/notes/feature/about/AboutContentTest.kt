package dev.folio.notes.feature.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class AboutContentTest {
    private companion object {
        /** SHA-256 of https://www.gnu.org/licenses/gpl-3.0.txt (35149 bytes). */
        const val GPL_3_0_SHA256 = "3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986"

        fun rootFile(name: String): File = File("..", name).takeIf { it.exists() } ?: File(name)

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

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
    }

    @Test fun projectLicenseRowIsShownAndIdentifiesGplV3Only() {
        assertTrue(AboutLegalRow.ProjectLicense in AboutLegalRow.entries)
        assertEquals(AboutLegalRow.entries.last(), AboutLegalRow.ProjectLicense)
        assertEquals("GPL-3.0-only", ProjectLicense.SPDX)
        assertEquals("https://www.gnu.org/licenses/gpl-3.0.html", ProjectLicense.OFFICIAL_URL)
    }

    @Test fun rootLicenseIsTheCanonicalGplV3Text() {
        val license = rootFile("LICENSE").readBytes()
        assertEquals(GPL_3_0_SHA256, sha256(license))
        val text = String(license, Charsets.UTF_8)
        assertTrue(text.startsWith("                    GNU GENERAL PUBLIC LICENSE\n                       Version 3, 29 June 2007"))
    }

    @Test fun bundledLicenseIsTheRootLicenseByteForByte() {
        val dir = System.getProperty("folio.bundledDocuments")
        assertNotNull("Gradle passes the generated document directory", dir)
        val bundled = File(dir!!, "raw/project_license.txt")
        assertTrue("missing ${bundled.path}", bundled.isFile)
        assertEquals(sha256(rootFile("LICENSE").readBytes()), sha256(bundled.readBytes()))
        assertEquals(GPL_3_0_SHA256, sha256(bundled.readBytes()))
        assertEquals(rootFile("PRIVACY.md").readText(), File(dir, "raw/privacy_policy.md").readText())
    }

    @Test fun licenseDocumentsCarryNoPendingMarkers() {
        val readme = rootFile("README.md").readText()
        val license = readme.substringAfter("## License").substringBefore("\n## ")
        assertTrue(license.contains("GPL-3.0-only"))
        listOf("not been chosen", "no license is granted", "pending", "draft", "or later", "activate at publication").forEach { marker ->
            assertFalse("README License section contains '$marker'", license.contains(marker, ignoreCase = true))
        }
        assertFalse(readme.contains("activate at publication"))
        val contributing = rootFile("CONTRIBUTING.md").readText()
        assertTrue(contributing.contains("GPL-3.0-only"))
        assertFalse(contributing.contains("has not been chosen", ignoreCase = true))
        assertTrue(rootFile("TRADEMARKS.md").readText().contains("section 7", ignoreCase = true))
    }

    @Test fun companionLibrariesAreApacheAndFluentGeometryStaysMit() {
        val catalog = LicenseCatalog.parse(File("src/main/res/raw/third_party_licenses.json").readText())
        val byId = catalog.associateBy { it.id }
        listOf(
            "fluent-icons-compose" to "https://github.com/Bruno0416/fluent-icons-compose",
            "expressive-motion-compose" to "https://github.com/Bruno0416/expressive-motion-compose",
        ).forEach { (id, url) ->
            val component = byId.getValue(id)
            assertEquals("Apache-2.0", component.spdx)
            assertEquals("license_apache_2_0", component.licenseResource)
            assertEquals(url, component.url)
        }
        assertTrue(byId.getValue("fluent-icons-compose").copyright.contains("Microsoft Corporation"))
        val fluent = byId.getValue("fluent-ui-system-icons")
        assertEquals("MIT", fluent.spdx)
        assertTrue(fluent.copyright.contains("Microsoft Corporation"))
        catalog.forEach { component ->
            listOf("pending", "draft", "unlicensed", "private").forEach { marker ->
                assertFalse("${component.id} mentions '$marker'", "${component.name} ${component.licenseName}".contains(marker, ignoreCase = true))
            }
        }
    }

    @Test fun plainTextLicenseKeepsEveryCharacterAndFindsSections() {
        val text = rootFile("LICENSE").readText()
        assertEquals(text.trimEnd('\n'), PlainTextDocument.split(text).joinToString("\n\n"))
        val paragraphs = PlainTextDocument.paragraphs(text)
        val headings = paragraphs.filter { it.heading }.map { it.text }
        assertTrue("  0. Definitions." in headings)
        assertTrue("  17. Interpretation of Sections 15 and 16." in headings)
        assertTrue(headings.any { it.trim() == "TERMS AND CONDITIONS" })
        assertEquals(18, headings.count { Regex("^  \\d+\\. ").containsMatchIn(it) })
        assertFalse(PlainTextDocument.isHeading("  \"This License\" refers to version 3 of the GNU General Public License."))
        assertFalse(PlainTextDocument.isHeading("  0. Definitions.\n  more"))
    }

    @Test fun bundledPrivacyPolicyCarriesNoDraftMarker() {
        val text = rootFile("PRIVACY.md").readText()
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
