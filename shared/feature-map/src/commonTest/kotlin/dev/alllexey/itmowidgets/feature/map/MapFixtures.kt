package dev.alllexey.itmowidgets.feature.map

import okio.ByteString.Companion.encodeUtf8

/** Two made-up published plans in the published format: `kron` (13) with 2403 and an entrance, `lomo` (273) with 1124. */
internal object MapFixtures {
    // Metres: x runs east, y south. The corridor is 40 m long, the rooms hang off it.
    private val PLAN_13 = """
        [{"id":"hall","kind":"corridor","level":0,"name":"1 этаж","x":20,"y":0,"polygon":[{"x":0,"y":-2},{"x":40,"y":-2},{"x":40,"y":2},{"x":0,"y":2}],"props":{"class":"corridor","subclass":"corridor"}},
         {"id":"wc","kind":"room","level":0,"x":10,"y":5,"polygon":[{"x":6,"y":2},{"x":14,"y":2},{"x":14,"y":8},{"x":6,"y":8}],"props":{"class":"room","subclass":"restroom.male"}},
         {"id":"door","kind":"room","level":0,"name":"Вход","x":2,"y":5,"polygon":[{"x":0,"y":2},{"x":4,"y":2},{"x":4,"y":8},{"x":0,"y":8}],"props":{"class":"room","subclass":"entrance"}},
         {"id":"2403","kind":"room","level":3,"name":"2403","isu":"59","x":30,"y":6,"polygon":[{"x":25,"y":2},{"x":35,"y":2},{"x":35,"y":10},{"x":25,"y":10}],"props":{"class":"room","subclass":"education"}},
         {"id":"hall3","kind":"corridor","level":3,"name":"4 этаж","x":20,"y":0,"polygon":[{"x":0,"y":-2},{"x":40,"y":-2},{"x":40,"y":2},{"x":0,"y":2}],"props":{"class":"corridor","subclass":"corridor"}}]
    """.trimIndent()

    private val OBJECTS_13 = """
        [{"id":"wall","kind":"wall","level":3,"x":25,"y":2,"h":0.2,"polygon":[{"x":25,"y":2},{"x":35,"y":2}]},
         {"id":"desk","kind":"desk","level":3,"x":30,"y":6,"w":1.4,"h":0.7,"room":"2403"},
         {"id":"later","kind":"cooler","level":0,"x":1,"y":0,"props":{"visibleFrom":"2100-01-01T00:00:00Z"}},
         {"id":"gone","kind":"cooler","level":0,"x":1,"y":0,"props":{"visibleUntil":"2020-01-01T00:00:00Z"}}]
    """.trimIndent()

    // The entrance - the corridor - stairs - 2403 on the fourth floor.
    private val GRAPH_13 = """
        {"nodes":[{"id":"n1","level":0,"x":2,"y":5,"object":"door"},{"id":"n2","level":0,"x":5,"y":0,"object":"hall"},
                  {"id":"n3","level":3,"x":5,"y":0,"object":"hall3"},{"id":"n4","level":3,"x":30,"y":6,"object":"2403"},{"id":"n5","level":0,"x":10,"y":5,"object":"wc"}],
         "edges":[{"from":"n1","to":"n2","kind":"walk","distance":3,"weight":5},{"from":"n2","to":"n1","kind":"walk","distance":3,"weight":5},
                  {"from":"n2","to":"n3","kind":"stairs","distance":5,"weight":20},{"from":"n3","to":"n2","kind":"stairs","distance":5,"weight":1},
                  {"from":"n3","to":"n4","kind":"walk","distance":4,"weight":5},{"from":"n4","to":"n3","kind":"walk","distance":4,"weight":5},
                  {"from":"n2","to":"n5","kind":"walk","distance":4,"weight":5},{"from":"n5","to":"n2","kind":"walk","distance":4,"weight":5}]}
    """.trimIndent()

    private val PLAN_273 = """
        [{"id":"lomo-door","kind":"room","level":0,"name":"Вход","x":2,"y":2,"polygon":[{"x":0,"y":0},{"x":4,"y":0},{"x":4,"y":4},{"x":0,"y":4}],"props":{"class":"room","subclass":"entrance"}},
         {"id":"1124","kind":"room","level":0,"name":"1124","x":7,"y":2,"polygon":[{"x":4,"y":0},{"x":10,"y":0},{"x":10,"y":4},{"x":4,"y":4}],"props":{"class":"room","subclass":"education"}}]
    """.trimIndent()

    private val GRAPH_273 = """
        {"nodes":[{"id":"m1","level":0,"x":2,"y":2,"object":"lomo-door"},{"id":"m2","level":0,"x":7,"y":2,"object":"1124"}],
         "edges":[{"from":"m1","to":"m2","kind":"walk","distance":3,"weight":5},{"from":"m2","to":"m1","kind":"walk","distance":3,"weight":5}]}
    """.trimIndent()

    private const val NOTHING = "[]"
    private const val TYPES = """{"cooler":{"name":"Кулер","aliases":["вода"]}}"""

    class Building(val id: String, val number: Int, val name: String, val lat: Double, val lon: Double, val bearing: Double, val plan: String, val objects: String, val graph: String) {
        val types: String get() = TYPES
    }

    val KRON = Building("kron", 13, "Кронверкский пр., 49", 59.9567, 30.3095, 160.0, PLAN_13, OBJECTS_13, GRAPH_13)
    val LOMO = Building("lomo", 273, "Ломоносова ул., 9", 59.9266, 30.338, 216.0, PLAN_273, NOTHING, GRAPH_273)

    fun sha(text: String) = text.encodeUtf8().sha256().hex()

    /** Path next to the manifest to body. */
    val FILES: Map<String, String> = listOf(KRON, LOMO).flatMap { listOf(it.plan, it.objects, it.types, it.graph) }.associateBy { "files/${sha(it)}.json" }

    val MANIFEST = manifest(listOf(KRON, LOMO))

    fun manifest(buildings: List<Building>, withdrawn: List<String> = emptyList(), schema: Int = 2): String =
        """{"schema":$schema,"generatedAt":"2026-12-01T00:00:00Z","withdrawn":[${withdrawn.joinToString { "\"$it\"" }}],"buildings":[${buildings.joinToString(transform = ::entry)}]}"""

    private fun entry(b: Building) = """
        {"id":"${b.id}","name":"${b.name}","revision":1,"lat":${b.lat},"lon":${b.lon},"bearing":${b.bearing},
         "files":{"plan":${file(b.plan)},"objects":${file(b.objects)},"types":${file(b.types)},"graph":${file(b.graph)}}}
    """.trimIndent()

    private fun file(text: String) = """{"file":"files/${sha(text)}.json","sha256":"${sha(text)}","bytes":${text.encodeToByteArray().size}}"""
}
