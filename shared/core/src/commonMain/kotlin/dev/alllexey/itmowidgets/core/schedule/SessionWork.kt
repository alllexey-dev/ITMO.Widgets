package dev.alllexey.itmowidgets.core.schedule

/**
 * What a lesson of the timetable is in the session, by MyITMO's lesson type id (the ids [lessonTypeName] names):
 * 5 an exam, 6 a credit, 9 a graded credit, 10 a consultation. Any other type is an ordinary lesson and has none.
 */
enum class SessionWork {
    EXAM,
    CREDIT,
    GRADED_CREDIT,
    CONSULTATION;

    /** An exam or a credit of either kind: what the session asks to pass. */
    val isAssessment: Boolean get() = this != CONSULTATION

    companion object {
        fun of(typeId: Int): SessionWork? = when (typeId) {
            EXAM_TYPE_ID -> EXAM
            CREDIT_TYPE_ID -> CREDIT
            GRADED_CREDIT_TYPE_ID -> GRADED_CREDIT
            CONSULTATION_TYPE_ID -> CONSULTATION
            else -> null
        }

        private const val EXAM_TYPE_ID = 5
        private const val CREDIT_TYPE_ID = 6
        private const val GRADED_CREDIT_TYPE_ID = 9
        private const val CONSULTATION_TYPE_ID = 10
    }
}
