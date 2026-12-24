package dev.alllexey.itmowidgets.feature.recap.data.official

/** Invented answers in the shape of ITMO's: no student has these numbers, and the keys open nothing. */
internal object RecapFixtures {
    const val KEY = "made-up-key"

    fun address(column: String, host: String = ANIMATIONS_HOST, scheme: String = "https") =
        "$scheme://$host/made-up?key=$KEY&column=$column&v=1"

    /** `misc/relevant` with a plain card and, unless [addresses] is null, the recap: a page of pictures, then a page each. */
    fun relevant(addresses: List<String>?): String {
        val pages = addresses?.map { """{"order":1,"layers":[$BACKGROUND,{"type":"lottie","properties":{"url":"$it"}}]}""" }
        val recap = pages?.let {
            """,{"id":102026,"type_actual":3,"date_end_show":"2027-01-20","pages":[{"order":0,"layers":[$BACKGROUND]},${it.joinToString(",")}]}"""
        }.orEmpty()
        return """{"code":0,"message":null,"result":{"attention":[],"actual":[{"id":1,"type_actual":1,"pages":null}$recap]}}"""
    }

    /** An animation with a counter or a still number in the text layer [layer], [nested] in an asset as ITMO nests it. */
    fun animation(layer: String, vararg texts: String, nested: Boolean = false): String {
        val keys = texts.mapIndexed { i, text -> """{"t":$i,"s":{"t":"$text","s":40}}""" }.joinToString(",")
        val number = """{"ty":5,"nm":"$layer","t":{"d":{"k":[$keys]}}}"""
        val words = """{"ty":5,"nm":"unit","t":{"d":{"k":[{"t":0,"s":{"t":"за 365 дней"}}]}}}"""
        return if (nested) {
            """{"v":"5.7","layers":[{"ty":0,"nm":"$layer","refId":"a"},$words],"assets":[{"id":"p","u":"","p":"x.png"},{"id":"a","layers":[$number]}]}"""
        } else {
            """{"v":"5.7","layers":[$words,$number],"assets":[]}"""
        }
    }

    val ANIMATIONS = mapOf(
        "hours" to animation("Счётчик часов", "0", "150", "321", nested = true),
        "hours_place" to animation("place", "4567", nested = true),
        "nights" to animation("count", "7 раз"),
        "student_common" to animation("count", "123"),
        "student_bars" to animation("score", "987,5"),
        // A page the app does not read.
        "weather" to animation("count", "40"),
    )

    private const val BACKGROUND = """{"type":"image","properties":{"url":"https://example.org/a.png"}},{"type":"color","properties":{"color":"#000"}}"""
}
