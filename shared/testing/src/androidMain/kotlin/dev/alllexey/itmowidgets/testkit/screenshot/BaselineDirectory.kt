package dev.alllexey.itmowidgets.testkit.screenshot

import dev.alllexey.itmowidgets.designsystem.preview.PreviewAppearance
import java.io.File

/**
 * A module's baselines, `<module>/screenshots/`: one `<base>_<appearance>.png` per capture, where `<base>` is
 * `<Preview>` or `<Preview>_<state>` ([PreviewCase.baseName]), and [REFERENCES], the bases `:app` records without a
 * preview (XML references, the shell chrome, the widgets).
 */
class BaselineDirectory(val dir: File) {

    fun file(base: String, appearance: PreviewAppearance): File = File(dir, fileName(base, appearance))

    /**
     * The appearances [base] is captured in: light and dark, all three ([PreviewAppearance.All]) when [full], and every appearance it already has
     * a baseline in, so a recorded baseline is never skipped by a narrower run. A [foldable] base (opted in by
     * [PreviewScreenshots.foldables] or its `:app` test) adds the [PreviewAppearance.Foldables] in every run, a [wide]
     * one ([PreviewScreenshots.wide]) the [PreviewAppearance.Unfolded] alone.
     */
    fun appearances(base: String, full: Boolean, foldable: Boolean = false, wide: Boolean = false): List<PreviewAppearance> =
        PreviewAppearance.All.filter { full || it in PreviewAppearance.Default || file(base, it).isFile } +
            when {
                foldable -> PreviewAppearance.Foldables
                wide -> listOf(PreviewAppearance.Unfolded)
                else -> emptyList()
            }

    /** Every PNG here with its base and appearance; both null for a name outside the scheme. */
    fun baselines(): List<Baseline> = dir.listFiles { file -> file.isFile && file.extension == PNG }
        .orEmpty()
        .map { parse(it.name) }
        .sortedBy { it.fileName }

    /** The bases [REFERENCES] lists. */
    fun references(): Set<String> = referencesFile.takeIf { it.isFile }
        ?.readLines()
        ?.map(String::trim)
        ?.filter { it.isNotEmpty() && !it.startsWith("#") }
        ?.toSet()
        .orEmpty()

    /** Lists [base] in [REFERENCES]; the file stays sorted, so parallel changes merge line by line. */
    fun addReference(base: String) {
        val bases = references() + base
        dir.mkdirs()
        referencesFile.writeText(REFERENCES_HEADER + bases.sorted().joinToString("\n", postfix = "\n"))
    }

    private val referencesFile: File get() = File(dir, REFERENCES)

    data class Baseline(val fileName: String, val base: String?, val appearance: PreviewAppearance?)

    companion object {
        /** The index of the bases no preview renders, one base per line. */
        const val REFERENCES = "references.txt"

        private const val PNG = "png"

        private const val REFERENCES_HEADER =
            "# Baselines recorded by :app that no preview renders.\n" +
                "# A preview that takes over a base re-records the files and deletes its line and the reference test.\n"

        fun fileName(base: String, appearance: PreviewAppearance): String = "${base}_${appearance.name}.$PNG"

        /** `shared/<module>/screenshots` under the repository [root]. */
        fun ofModule(root: File, module: String): BaselineDirectory =
            BaselineDirectory(File(root, "shared/$module/screenshots"))

        fun parse(fileName: String): Baseline {
            val appearance = PreviewAppearance.Known
                .sortedByDescending { it.name.length }
                .firstOrNull { fileName.endsWith("_${it.name}.$PNG") }
            val base = appearance?.let { fileName.removeSuffix("_${it.name}.$PNG") }?.takeIf(String::isNotEmpty)
            return Baseline(fileName, base, appearance.takeIf { base != null })
        }
    }
}
