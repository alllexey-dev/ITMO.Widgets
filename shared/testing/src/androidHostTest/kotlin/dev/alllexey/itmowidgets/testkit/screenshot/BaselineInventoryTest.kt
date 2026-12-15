package dev.alllexey.itmowidgets.testkit.screenshot

import dev.alllexey.itmowidgets.designsystem.preview.PreviewAppearance
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BaselineInventoryTest {

    private val dir: File = Files.createTempDirectory("baselines").toFile()
    private val directory = BaselineDirectory(dir)

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `a file name splits into base and appearance`() {
        val baseline = BaselineDirectory.parse("SportCard_waiting_green-narrow.png")

        assertEquals("SportCard_waiting", baseline.base)
        assertEquals(PreviewAppearance.GreenNarrow, baseline.appearance)
        assertNull(BaselineDirectory.parse("ProbeSwatch.png").base)
        assertNull(BaselineDirectory.parse("_light.png").base)
    }

    @Test
    fun `light and dark by default, all three when full, and every recorded appearance`() {
        touch("Card_green-narrow.png")

        assertEquals(PreviewAppearance.Default, directory.appearances("Other", full = false))
        assertEquals(PreviewAppearance.All, directory.appearances("Other", full = true))
        assertEquals(
            listOf(PreviewAppearance.Light, PreviewAppearance.Dark, PreviewAppearance.GreenNarrow),
            directory.appearances("Card", full = false),
        )
    }

    @Test
    fun `a baseline in an appearance the matrix does not have is stale`() {
        touch("Card_light.png", "Card_dark-narrow.png")

        val inventory = BaselineInventory(previewBases = setOf("Card"), directory)

        assertEquals(listOf("Card_dark-narrow.png"), inventory.stale)
    }

    @Test
    fun `a foldable base adds the foldable windows in every run`() {
        assertEquals(
            PreviewAppearance.Default + PreviewAppearance.Foldables,
            directory.appearances("Root", full = false, foldable = true),
        )
        assertEquals(
            PreviewAppearance.All + PreviewAppearance.Foldables,
            directory.appearances("Root", full = true, foldable = true),
        )
        assertEquals(PreviewAppearance.Cover, BaselineDirectory.parse("Root_now_cover.png").appearance)
        assertEquals("Root_now", BaselineDirectory.parse("Root_now_tall-flip.png").base)
    }

    @Test
    fun `a foldable baseline of a preview that no longer opts in is stale`() {
        touch("Root_light.png", "Root_unfolded.png", "Card_light.png", "Card_cover.png")

        val inventory = BaselineInventory(previewBases = setOf("Root", "Card"), directory, foldableBases = setOf("Root"))

        assertEquals(listOf("Card_cover.png"), inventory.stale)
    }

    @Test
    fun `a wide base adds the unfolded window alone`() {
        assertEquals(
            PreviewAppearance.Default + PreviewAppearance.Unfolded,
            directory.appearances("Root", full = false, wide = true),
        )
    }

    @Test
    fun `a wide base keeps its unfolded baseline and no other foldable one`() {
        touch("Root_light.png", "Root_unfolded.png", "Root_cover.png")

        val inventory = BaselineInventory(previewBases = setOf("Root"), directory, wideBases = setOf("Root"))

        assertEquals(listOf("Root_cover.png"), inventory.stale)
    }

    @Test
    fun `a listed reference without its preview is a reference, not stale`() {
        touch("Card_light.png", "SportScreen_content_light.png", "SportScreen_content_dark.png")
        directory.addReference("SportScreen_content")

        val inventory = BaselineInventory(previewBases = setOf("Card"), directory)

        assertEquals(
            listOf("SportScreen_content_dark.png", "SportScreen_content_light.png"),
            inventory.referenceFiles,
        )
        assertEquals(emptyList(), inventory.problems)
        assertTrue("reference: SportScreen_content_light.png" in inventory.report())
    }

    @Test
    fun `a baseline without preview or reference is stale`() {
        touch("Card_light.png", "Removed_light.png", "ProbeSwatch.png")

        val inventory = BaselineInventory(previewBases = setOf("Card"), directory)

        assertEquals(listOf("ProbeSwatch.png", "Removed_light.png"), inventory.stale)
        assertEquals(2, inventory.problems.size)
    }

    @Test
    fun `a listed reference that also has a preview fails`() {
        touch("SportScreen_content_light.png")
        directory.addReference("SportScreen_content")

        val inventory = BaselineInventory(previewBases = setOf("SportScreen_content"), directory)

        assertEquals(listOf("SportScreen_content"), inventory.previewedReferences)
        assertEquals(emptyList(), inventory.referenceFiles)
        assertTrue(inventory.problems.single().startsWith("reference SportScreen_content also has a preview"))
    }

    @Test
    fun `a listed reference without a baseline fails`() {
        directory.addReference("SportScreen_content")

        val inventory = BaselineInventory(previewBases = emptySet(), directory)

        assertEquals(listOf("SportScreen_content"), inventory.missingReferences)
        assertEquals(1, inventory.problems.size)
    }

    @Test
    fun `the reference index stays sorted and keeps its header`() {
        directory.addReference("Zeta")
        directory.addReference("Alpha")
        directory.addReference("Zeta")

        assertEquals(setOf("Alpha", "Zeta"), directory.references())
        val lines = File(dir, BaselineDirectory.REFERENCES).readLines()
        assertTrue(lines.first().startsWith("#"))
        assertEquals(listOf("Alpha", "Zeta"), lines.filterNot { it.startsWith("#") })
    }

    private fun touch(vararg names: String) = names.forEach { File(dir, it).writeBytes(byteArrayOf(0)) }
}
