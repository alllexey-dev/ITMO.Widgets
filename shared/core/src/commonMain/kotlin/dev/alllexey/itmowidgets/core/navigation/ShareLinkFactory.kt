package dev.alllexey.itmowidgets.core.navigation

/**
 * Builds app links from the build's [baseUrl], so they parse back with [AppLinks].
 */
class ShareLinkFactory(private val baseUrl: String) {

    fun profile(isu: Int): String {
        require(isu > 0) { "A shared profile needs a positive ISU, got $isu" }
        return "$baseUrl${AppLinks.PROFILE_PREFIX}$isu"
    }

    fun sportLesson(lessonId: Long): String {
        require(lessonId > 0) { "A shared sport lesson needs a positive id, got $lessonId" }
        return "$baseUrl${AppLinks.SPORT_PREFIX}$lessonId"
    }

    /** A predicted lesson is named by the catalog lesson it repeats. */
    fun predictedSportLesson(prototypeLessonId: Long): String {
        require(prototypeLessonId > 0) { "A shared predicted lesson needs a positive prototype id, got $prototypeLessonId" }
        return "$baseUrl${AppLinks.PREDICTED_SPORT_PREFIX}$prototypeLessonId"
    }

    companion object {
        /** The public landing page shared in invitations from all builds. */
        const val INVITATION_URL = "https://${AppLinks.PROD_HOST}/"
    }
}
