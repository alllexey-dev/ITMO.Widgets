package dev.alllexey.itmowidgets.client.recap

import dev.alllexey.itmowidgets.client.support.RouteCase

/** One [RouteCase] per public function of [RecapApi]. */
object RecapRouteCases {
    val recap2026 = RouteCase("recap2026") { recap.recap2026() }

    val all: List<RouteCase> = listOf(recap2026)
}
