package dev.folio.notes.feature.about

/**
 * Release gates for About. Each flag hides its rows until the owner approves publishing them.
 */
internal object AboutLinks {
    /**
     * The repository row always ships: it points at Folio's public home. Issue and release
     * rows stay hidden until those pages exist publicly, so About never shows an empty destination.
     */
    const val ISSUES_AND_RELEASES_PUBLISHED = false

    const val DEVELOPER = "Bruno0416"
    const val DEVELOPER_PROFILE = "https://github.com/Bruno0416"
    const val REPOSITORY = "https://github.com/Bruno0416/folio"
    const val ISSUES = "$REPOSITORY/issues"
    const val RELEASES = "$REPOSITORY/releases"
}

/**
 * Folio's own licence. The full text is the root LICENSE file, copied unchanged into
 * res/raw/project_license by the build, and shown offline in English.
 */
internal object ProjectLicense {
    const val SPDX = "GPL-3.0-only"
    const val OFFICIAL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
}

/** Rows of the Legal and credits section of About, in display order. */
internal enum class AboutLegalRow { OpenSourceLicenses, Credits, ProjectLicense }

/** Version text shown in the About header and copied by a long press. */
internal object AboutVersion {
    fun isReview(applicationId: String, buildType: String): Boolean =
        buildType == "review" || applicationId.endsWith(".review")

    fun clipboardText(versionName: String, versionCode: Long): String = "Folio $versionName ($versionCode)"
}
