package dev.alllexey.itmowidgets.core.platform

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The kinds of the widgets the user has placed, from WidgetKit's `getCurrentConfigurations`, which only Swift can call;
 * the app's `IosPlatform` implements it. [placedWidgetKinds] calls [completion] once, on any thread, with one kind per
 * placed widget (any family), or with null when WidgetKit gave no list.
 */
fun interface PlacedWidgetKinds {
    fun placedWidgetKinds(completion: (List<String>?) -> Unit)
}

/** [PlacedWidgetKinds.placedWidgetKinds] as a suspend call: the placed kinds, or null when WidgetKit gave no list. */
suspend fun PlacedWidgetKinds.placedKinds(): Set<String>? = suspendCancellableCoroutine { continuation ->
    placedWidgetKinds { kinds -> continuation.resume(kinds?.toSet()) }
}
