package dev.alllexey.itmowidgets.feature.recap.data

import dev.alllexey.itmowidgets.core.debug.DebugBuild

/** Where the page is. */
internal object RecapAddress {

    private const val SITE = "https://widgets.alllexey.dev/recap/2026/"

    /** The page on the developer's computer (docs/features/recap.md, "Working on it"); http only in debug builds. */
    private const val LOCAL = "http://localhost:8847/app/index.html"

    fun of(build: DebugBuild): String = if (build.isDebug) LOCAL else SITE
}
