package io.github.nevslie.easypub.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class BookMoverTest {

    @Test
    fun `verschiebt die Datei samt Inhalt`() {
        val files = FakeFiles("quelle" to "Text")

        assertEquals("Buch.epub", BookMover.move("quelle", "Buch.epub", files))
        assertEquals(mapOf("Buch.epub" to "Text"), files.contents())
    }

    @Test
    fun `gleicher Name im Ziel wird nie überschrieben`() {
        val files = FakeFiles("quelle" to "Text", "Buch.epub" to "alt")

        assertEquals("Buch (2).epub", BookMover.move("quelle", "Buch.epub", files))
        assertEquals(mapOf("Buch.epub" to "alt", "Buch (2).epub" to "Text"), files.contents())
    }

    @Test
    fun `reservierte Namen gelten als vergeben`() {
        val files = FakeFiles("quelle" to "Text")

        assertEquals("Buch (2).epub", BookMover.move("quelle", "Buch.epub", files, listOf("Buch.epub")))
    }

    @Test
    fun `scheitert das Kopieren, bleibt das Original und keine halbe Kopie`() {
        val files = FakeFiles("quelle" to "Text", writeFails = true)

        assertThrows(IOException::class.java) { BookMover.move("quelle", "Buch.epub", files) }
        assertEquals(mapOf("quelle" to "Text"), files.contents())
    }

    @Test
    fun `lässt sich das Original nicht löschen, wird die Kopie entfernt`() {
        val files = FakeFiles("quelle" to "Text", deleteFails = true)

        assertThrows(IOException::class.java) { BookMover.move("quelle", "Buch.epub", files) }
        assertEquals(mapOf("quelle" to "Text"), files.contents())
    }

    @Test
    fun `meldet das Löschen einen Fehler, obwohl das Original weg ist, bleibt die Kopie`() {
        val files = FakeFiles("quelle" to "Text", deleteFails = true, goneDespiteError = true)

        assertEquals("Buch.epub", BookMover.move("quelle", "Buch.epub", files))
        assertEquals(mapOf("Buch.epub" to "Text"), files.contents())
    }

    private class FakeFiles(
        vararg files: Pair<String, String>,
        private val writeFails: Boolean = false,
        private val deleteFails: Boolean = false,
        private val goneDespiteError: Boolean = false,
    ) : MoveFiles<String> {

        private val files = files.associate { (name, text) ->
            name to ByteArrayOutputStream().apply { write(text.toByteArray()) }
        }.toMutableMap()

        fun contents() = files.mapValues { it.value.toString() }

        override fun openSource(source: String): InputStream =
            files[source]?.toByteArray()?.inputStream() ?: throw FileNotFoundException()

        override fun existingNames() = files.keys.toList()

        override fun createTarget(name: String): String {
            check(name !in files) { "$name würde überschrieben" }
            files[name] = ByteArrayOutputStream()
            return name
        }

        override fun openTarget(target: String): OutputStream {
            if (writeFails) throw IOException("Speicher voll")
            return files.getValue(target)
        }

        override fun deleteTarget(target: String) {
            files.remove(target)
        }

        override fun deleteSource(source: String) {
            if (!deleteFails || goneDespiteError) files.remove(source)
            if (deleteFails) throw IOException("nicht erlaubt")
        }
    }
}
