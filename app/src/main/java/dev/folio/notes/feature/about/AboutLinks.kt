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

    /** Folio's own licence is not chosen yet. While false, the License row stays hidden. */
    const val PROJECT_LICENSE_APPROVED = false

    const val DEVELOPER = "Bruno0416"
    const val DEVELOPER_PROFILE = "https://github.com/Bruno0416"
    const val REPOSITORY = "https://github.com/Bruno0416/folio"
    const val ISSUES = "$REPOSITORY/issues"
    const val RELEASES = "$REPOSITORY/releases"
    const val PROJECT_LICENSE = "$REPOSITORY/blob/main/LICENSE"
}

/** Version text shown in the About header and copied by a long press. */
internal object AboutVersion {
    fun isReview(applicationId: String, buildType: String): Boolean =
        buildType == "review" || applicationId.endsWith(".review")

    fun clipboardText(versionName: String, versionCode: Long): String = "Folio $versionName ($versionCode)"
}
