package dev.alllexey.itmowidgets.feature.recap.data.official

import dev.alllexey.itmowidgets.core.network.darwinHttpEngine
import io.ktor.client.engine.HttpClientEngine

internal actual fun officialRecapEngine(): HttpClientEngine = darwinHttpEngine()
