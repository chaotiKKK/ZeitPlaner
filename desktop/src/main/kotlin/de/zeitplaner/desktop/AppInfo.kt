package de.zeitplaner.desktop

/** Shared application metadata for the Windows app and its updater. */
object AppInfo {
    const val VERSION = "1.7.0"
    const val GITHUB_OWNER = "chaotiKKK"
    const val GITHUB_REPO = "ZeitPlaner"
    const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
}
