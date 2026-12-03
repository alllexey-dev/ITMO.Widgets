package dev.alllexey.itmowidgets.catalog

import dev.alllexey.itmowidgets.core.ui.ExportedStringIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A notification's texts are resolved through Android resources (`UiText.resolve(context)`), so every string key of
 * a file that builds an `AppNotification` has to be in a file its module names in `androidExport(...)`. A key that
 * is not crashes the app when the notification is shown, which no screen or preview ever exercises.
 */
class NotificationStringsTest {

    private val root = listOf(File("."), File(".."))
        .map { it.absoluteFile.normalize() }
        .first { File(it, "app/src/main/AndroidManifest.xml").isFile }

    private val builders by lazy {
        val shared = File(root, "shared").listFiles { file -> file.isDirectory }.orEmpty()
            .flatMap { module -> SHARED_SETS.map { File(module, "src/$it/kotlin") } }
        (shared + APP_SETS.map { File(root, "app/src/$it/java") })
            .flatMap { dir -> dir.walkTopDown().filter { it.extension == "kt" }.toList() }
            .map { it to it.readText() }
            .filter { (_, text) -> BUILDS_NOTIFICATION.containsMatchIn(text) }
    }

    @Test
    fun `every string of a file that builds a notification is exported to Android`() {
        assertTrue("Only ${builders.size} files build a notification", builders.size >= MIN_BUILDERS)

        val missing = builders.flatMap { (file, text) ->
            KEY.findAll(text)
                .filterNot { exported(it.groupValues[1], it.groupValues[2]) }
                .map { "${file.name}: ${it.groupValues[2]}" }
                .toList()
        }

        assertEquals(emptyList<String>(), missing.distinct().sorted())
    }

    private fun exported(kind: String, key: String): Boolean = try {
        if (kind == "Plurals") ExportedStringIds.plural(key) else ExportedStringIds.string(key)
        true
    } catch (_: IllegalArgumentException) {
        false
    }

    private companion object {
        val SHARED_SETS = listOf("commonMain", "androidMain")
        // Only production source sets, as in StringOwnershipTest.
        val APP_SETS = listOf("main", "github", "play")
        val BUILDS_NOTIFICATION = Regex("""\bAppNotification\(""")
        // The generated accessors: CoreStrings.key, AccountStrings.key, CorePlurals.key.
        val KEY = Regex("""\b[A-Z]\w*(Strings|Plurals)\.(\w+)""")
        const val MIN_BUILDERS = 8
    }
}
