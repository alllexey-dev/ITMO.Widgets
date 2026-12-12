package dev.alllexey.itmowidgets.testkit

import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/** Resolve a Compose label outside composition, after Robolectric has configured the test locale. */
fun testString(resource: StringResource, vararg args: Any): String = runBlocking {
    getString(resource, *args)
}
