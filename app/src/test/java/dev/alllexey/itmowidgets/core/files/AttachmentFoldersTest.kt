package dev.alllexey.itmowidgets.core.files

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Every folder of downloaded files is a cache path the `FileProvider` shares, under the name it always had. */
class AttachmentFoldersTest {

    private val paths = listOf(File("src/main/res/xml/file_paths.xml"), File("app/src/main/res/xml/file_paths.xml"))
        .first { it.isFile }

    @Test
    fun `every attachment folder is a cache path of the FileProvider`() {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(paths)
        val nodes = document.getElementsByTagName("cache-path")
        val shared = (0 until nodes.length).map { nodes.item(it) as Element }
            .associate { it.getAttribute("path") to it.getAttribute("name") }

        AttachmentFolder.entries.forEach { folder ->
            assertTrue("$folder is not shared", "${folder.directory}/" in shared)
        }
        // Addresses handed out before an update keep working: the ISU folder keeps its path and name.
        assertEquals("isu", shared["isu-files/"])
        assertEquals("isu-files", AttachmentFolder.ISU_MESSAGES.directory)
    }
}
