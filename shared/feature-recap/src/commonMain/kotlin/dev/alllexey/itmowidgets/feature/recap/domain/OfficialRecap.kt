package dev.alllexey.itmowidgets.feature.recap.domain

/**
 * The numbers only ITMO's own recap has: [hours] in the buildings, [place] in the university by them, [nights] spent
 * there, [streamStudents] people on the student's streams and [barsTotal] points in BARS. A number the student's recap
 * lacks is null, and so is one the app could not read.
 */
data class OfficialRecap(
    val hours: Int? = null,
    val place: Int? = null,
    val nights: Int? = null,
    val streamStudents: Int? = null,
    val barsTotal: Double? = null,
) {
    override fun toString(): String = "OfficialRecap"
}
