package io.github.nevslie.easypub.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportNamesTest {

    @Test
    fun `normale Namen bleiben erhalten`() {
        assertEquals("Der Hobbit.epub", ImportNames.sanitize("Der Hobbit.epub"))
        assertEquals("Käthe & Söhne (1).epub", ImportNames.sanitize("Käthe & Söhne (1).epub"))
    }

    @Test
    fun `Endung wird ergänzt und vereinheitlicht`() {
        assertEquals("Buch 1.epub", ImportNames.sanitize("Buch 1"))
        assertEquals("BUCH.epub", ImportNames.sanitize("BUCH.EPUB"))
        assertEquals("Band 1.5.epub", ImportNames.sanitize("Band 1.5"))
    }

    @Test
    fun `Pfadtrenner und verbotene Zeichen werden ersetzt`() {
        assertEquals("AC_DC.epub", ImportNames.sanitize("AC/DC.epub"))
        assertEquals("a_b_c.epub", ImportNames.sanitize("a\\b:c.epub"))
        assertEquals("a_b.epub", ImportNames.sanitize("a\nb.epub"))
        assertFalse(ImportNames.sanitize("../../geheim.epub").contains('/'))
    }

    @Test
    fun `Ergebnis ist nie versteckt`() {
        assertEquals("Buch.epub", ImportNames.sanitize("..Buch.epub"))
        assertFalse(EpubFiles.isHidden(ImportNames.sanitize("../../geheim.epub")))
    }

    @Test
    fun `leere Namen bekommen einen Ersatznamen`() {
        listOf(null, "", "   ", ".epub", "..", " . .epub").forEach {
            assertEquals("Eingabe: $it", "Buch.epub", ImportNames.sanitize(it))
        }
    }

    @Test
    fun `lange Namen werden gekürzt ohne Zeichen zu zerteilen`() {
        val name = ImportNames.sanitize("x" + "\uD83D\uDCDA".repeat(100) + ".epub")
        assertTrue(name.toByteArray().size <= 245)
        assertTrue(name.endsWith("\uD83D\uDCDA.epub"))
    }

    @Test
    fun `Konflikte bekommen den nächsten freien Zähler`() {
        assertEquals("Buch.epub", ImportNames.resolveConflict("Buch.epub", listOf("Anderes.epub")))
        assertEquals("Buch (2).epub", ImportNames.resolveConflict("Buch.epub", listOf("Buch.epub")))
        assertEquals("Buch (3).epub", ImportNames.resolveConflict("Buch.epub", listOf("Buch.epub", "Buch (2).epub")))
    }

    @Test
    fun `Konflikte ignorieren Groß- und Kleinschreibung`() {
        assertEquals("buch (3).epub", ImportNames.resolveConflict("buch.epub", listOf("BUCH.EPUB", "Buch (2).epub")))
    }
}
