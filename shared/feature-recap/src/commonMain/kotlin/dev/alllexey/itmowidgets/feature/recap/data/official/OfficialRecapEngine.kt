package dev.alllexey.itmowidgets.feature.recap.data.official

import io.ktor.client.engine.HttpClientEngine

/** OkHttp on Android, URLSession on iOS, each without cookie storage, cache or redirects of its own. */
internal expect fun officialRecapEngine(): HttpClientEngine
