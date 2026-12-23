package io.github.nevslie.easypub.data.library

import io.github.nevslie.easypub.data.library.ImportResult.Part
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class BookCopierTest {

    @Test
    fun `kopiert Inhalte und benennt bei Konflikten um`() {
        val files = FakeFiles(
            sources = mapOf("a" to "Buch.epub", "b" to "Buch.epub"),
            folder = mutableMapOf("Buch.epub" to "alt"),
        )

        assertEquals(ImportResult(imported = 2), BookCopier.copyAll(listOf("a", "b"), files))
        assertEquals(
            mapOf("Buch.epub" to "alt", "Buch (2).epub" to "Inhalt a", "Buch (3).epub" to "Inhalt b"),
            files.contents(),
        )
    }

    @Test
    fun `eine abgebrochene Kopie wird entfernt und hält die übrigen nicht auf`() {
        val files = FakeFiles(
            sources = mapOf("a" to "A.epub", "kaputt" to "Kaputt.epub", "b" to "B.epub"),
            brokenWhileReading = setOf("kaputt"),
        )

        val result = BookCopier.copyAll(listOf("a", "kaputt", "b"), files)

        assertEquals(ImportResult(imported = 2, failed = 1), result)
        assertEquals(setOf("A.epub", "B.epub"), files.contents().keys)
        assertEquals(listOf("Kaputt.epub"), files.deleted)
    }

    @Test
    fun `nicht lesbare Quelle legt keine Datei an`() {
        val files = FakeFiles(sources = mapOf("a" to "A.epub"), unreadable = setOf("a"))

        assertEquals(ImportResult(failed = 1), BookCopier.copyAll(listOf("a"), files))
        assertEquals(emptyList<String>(), files.created)
    }

    @Test
    fun `vorhandene Dateien bleiben unberührt, wenn das Anlegen scheitert`() {
        val files = FakeFiles(
            sources = mapOf("a" to "A.epub"),
            folder = mutableMapOf("A.epub" to "alt"),
            createFails = true,
        )

        assertEquals(ImportResult(failed = 1), BookCopier.copyAll(listOf("a"), files))
        assertEquals(mapOf("A.epub" to "alt"), files.contents())
        assertEquals(emptyList<String>(), files.deleted)
    }

    @Test
    fun `andere Dateitypen werden abgewiesen`() {
        val files = FakeFiles(sources = mapOf("a" to "Rechnung.pdf", "b" to "B.epub"))

        assertEquals(ImportResult(imported = 1, rejected = 1), BookCopier.copyAll(listOf("a", "b"), files))
        assertEquals(setOf("B.epub"), files.contents().keys)
    }

    @Test
    fun `nicht lesbarer Zielordner zählt als Fehler`() {
        val files = FakeFiles(sources = mapOf("a" to "A.epub", "b" to "B.epub"), folderUnreadable = true)

        assertEquals(ImportResult(failed = 2), BookCopier.copyAll(listOf("a", "b"), files))
        assertEquals(emptyList<String>(), files.created)
    }

    @Test
    fun `Meldung nennt nur, was vorkam`() {
        assertEquals(listOf(Part.IMPORTED to 3), ImportResult(imported = 3).parts)
        assertEquals(listOf(Part.FAILED to 1), ImportResult(failed = 1).parts)
        assertEquals(
            listOf(Part.IMPORTED to 2, Part.FAILED to 1, Part.REJECTED to 4),
            ImportResult(imported = 2, failed = 1, rejected = 4).parts,
        )
    }

    /** Quellen und Ziele werden über Strings angesprochen, Ziele über ihren Dateinamen. */
    private class FakeFiles(
        private val sources: Map<String, String>,
        folder: Map<String, String> = emptyMap(),
        private val unreadable: Set<String> = emptySet(),
        private val brokenWhileReading: Set<String> = emptySet(),
        private val createFails: Boolean = false,
        private val folderUnreadable: Boolean = false,
    ) : ImportFiles<String> {

        private val folder = folder.mapValues { (_, text) ->
            ByteArrayOutputStream().apply { write(text.toByteArray()) }
        }.toMutableMap()
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()

        fun contents() = folder.mapValues { it.value.toString() }

        override fun describe(source: String) =
            ImportFiles.Source(sources.getValue(source), "application/octet-stream")

        override fun openSource(source: String): InputStream {
            if (source in unreadable) throw SecurityException()
            val content = ByteArrayInputStream("Inhalt $source".toByteArray())
            if (source !in brokenWhileReading) return content
            return object : InputStream() {
                override fun read(): Int = content.read().also { if (it == -1) throw IOException("abgebrochen") }
            }
        }

        override fun existingNames(): List<String> {
            if (folderUnreadable) throw IOException()
            return folder.keys.toList()
        }

        override fun createTarget(name: String): String {
            if (createFails) throw IOException()
            check(name !in folder) { "$name würde überschrieben" }
            folder[name] = ByteArrayOutputStream()
            created += name
            return name
        }

        override fun openTarget(target: String): OutputStream = folder.getValue(target)

        override fun deleteTarget(target: String) {
            folder.remove(target)
            deleted += target
        }

        override fun onError(source: String, error: Exception) = Unit
    }
}
