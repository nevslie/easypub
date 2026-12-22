package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TableOfContentsTest {

    private val toc = listOf(
        TocEntry("text/vorwort.xhtml", "Vorwort"),
        TocEntry(
            "text/teil1.xhtml",
            "Teil 1",
            listOf(
                TocEntry(
                    "text/kapitel1.xhtml#start",
                    "Kapitel 1",
                    listOf(TocEntry("text/kapitel1.xhtml#a", "Abschnitt A")),
                ),
            ),
        ),
        TocEntry("text/sammlung.xhtml#eins", "Erzählung 1"),
        TocEntry("text/sammlung.xhtml#zwei", "Erzählung 2"),
        TocEntry("", null, listOf(TocEntry("text/anhang.xhtml", " Anhang "))),
        TocEntry("text/leer.xhtml", " "),
    )

    private fun title(href: String) = TableOfContents.chapterTitle(toc, href)

    @Test
    fun `findet Kapitel auf oberster Ebene`() {
        assertEquals("Vorwort", title("text/vorwort.xhtml"))
    }

    @Test
    fun `findet verschachtelte Kapitel und ignoriert Fragmente`() {
        assertEquals("Kapitel 1", title("text/kapitel1.xhtml"))
        assertEquals("Kapitel 1", title("text/kapitel1.xhtml#b"))
        assertEquals("Anhang", title("text/anhang.xhtml"))
    }

    @Test
    fun `mehrere Kapitel in einer Datei sind nicht eindeutig`() {
        assertNull(title("text/sammlung.xhtml"))
    }

    @Test
    fun `unbekannte Datei oder leerer Titel ergibt kein Kapitel`() {
        assertNull(title("text/impressum.xhtml"))
        assertNull(title("text/leer.xhtml"))
        assertNull(TableOfContents.chapterTitle(emptyList(), "text/vorwort.xhtml"))
    }
}
