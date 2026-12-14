package dev.folio.notes.feature.about

/**
 * Release gates for About. Each flag hides its rows until the owner approves publishing them.
 */
internal object AboutLinks {
    /** The repository is private. While false, repository links stay hidden. */
    const val PUBLIC_REPOSITORY = false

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
