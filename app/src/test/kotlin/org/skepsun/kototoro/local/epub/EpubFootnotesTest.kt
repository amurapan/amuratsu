package org.skepsun.kototoro.local.epub

import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class EpubFootnotesTest {
    @Test
    fun `a local file note is linked only to its matching marker`(@TempDir temp: Path) {
        val file = temp.resolve("notes.epub").toFile()
        ZipOutputStream(file.outputStream()).use { archive ->
            fun write(name: String, content: String) {
                archive.putNextEntry(ZipEntry(name))
                archive.write(content.toByteArray())
                archive.closeEntry()
            }
            write("OPS/one.xhtml", """<p>Green forest<a role="doc-noteref" href="notes.xhtml#reference">1</a> before dawn.</p>
                <p>Another marker<a role="doc-noteref" href="https://example.org/n#x">2</a>.</p>""")
            write("OPS/notes.xhtml", """<aside id="reference">A birch forest.</aside>""")
        }
        val note = EpubFootnotes.load(file, "OPS/one.xhtml").single()
        assertEquals("A birch forest.", note.body)
        assertEquals(listOf(12), note.offsets("Green forest1 before dawn. Other 1 text."))
        assertEquals(emptyList<Int>(), note.offsets("An unrelated 1 elsewhere."))
    }
}
