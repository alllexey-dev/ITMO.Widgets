package dev.alllexey.itmowidgets.feature.recap.data.year

/** My ITMO's answers about an invented student of the second year: a pair, a discipline in every semester, yoga. */
internal object RecapYearFixtures {

    fun answer(path: String): String = when (path) {
        "/api/schedule/schedule/personal" -> SCHEDULE
        "/api/record_book/specializations" -> PROGRAMS
        "/api/sport/semesters/list" -> SPORT_SEMESTERS
        "/api/sport/personal/score" -> SPORT_SCORE
        else -> RECORD_BOOK
    }

    /** The answers about someone who neither studied nor went to sport in the year. */
    fun nothing(path: String): String = when (path) {
        "/api/schedule/schedule/personal" -> """{"code":0,"message":null,"data":[]}"""
        "/api/sport/personal/score" -> """{"error_code":0,"error_message":null,"result":{"sum":{"attendances":0,"other":0},"attendances":[]}}"""
        "/api/sport/semesters/list" -> SPORT_SEMESTERS
        else -> """{"error_code":0,"error_message":null,"result":[]}"""
    }

    private const val SCHEDULE = """{"code":0,"message":null,"data":[{"day_number":1,"week_number":1,"date":"2026-03-02","note":null,
        "lessons":[{"pair_id":1,"subject":"Физика","type":"Лекции","work_type_id":1,"room":"1229","building":"Кронверкский пр., д.49"}]}]}"""
    private const val PROGRAMS = """{"error_code":0,"error_message":null,"result":[{"main_plan":77,"specialization_name":"Программа","semesters":[
        {"study_year":"2024/2025","semester":0,"course":1,"actual":false},
        {"study_year":"2025/2026","semester":1,"course":1,"actual":false},
        {"study_year":"2025/2026","semester":2,"course":1,"actual":false},
        {"study_year":"2026/2027","semester":3,"course":2,"actual":true}]}]}"""
    private const val RECORD_BOOK = """{"error_code":0,"error_message":null,"result":[{"name":"Физика","discipline_id":1,"est_id":1,
        "current_score":90,"rate":"4/B","exam_date":"2026-06-15T10:00:00+03:00"}]}"""
    private const val SPORT_SEMESTERS = """{"error_code":0,"error_message":null,"result":[{"id":7,"value":"Осень 2024/2025"},
        {"id":8,"value":"Весна 2025/2026"},{"id":9,"value":"Осень 2026/2027"}]}"""
    private const val SPORT_SCORE = """{"error_code":0,"error_message":null,"result":{"sum":{"attendances":10,"other":0},"attendances":[
        {"type":"lesson","name":"Йога","evaluation_id":1,"evaluation_name":"Посещение","score":10,"date":"2026-10-01T10:00:00+03:00"}]}}"""
}
