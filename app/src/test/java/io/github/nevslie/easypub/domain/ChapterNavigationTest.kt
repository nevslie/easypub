package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterNavigationTest {

    private val book = listOf("text/cover.xhtml", "text/kapitel1.xhtml", "text/kapitel2.xhtml")

    @Test
    fun `Ziele sind die Nachbarn in der Lesereihenfolge`() {
        assertEquals(ChapterTargets(previous = 0, next = 2), ChapterNavigation.targets(book, "text/kapitel1.xhtml"))
    }

    @Test
    fun `kein Ziel vor dem Anfang und hinter dem Ende des Buchs`() {
        assertEquals(ChapterTargets(previous = null, next = 1), ChapterNavigation.targets(book, "text/cover.xhtml"))
        assertEquals(ChapterTargets(previous = 1, next = null), ChapterNavigation.targets(book, "text/kapitel2.xhtml"))
        assertEquals(ChapterTargets(null, null), ChapterNavigation.targets(listOf("alles.xhtml"), "alles.xhtml"))
    }

    @Test
    fun `Fragmente werden beim Vergleich ignoriert`() {
        assertEquals(
            ChapterTargets(previous = 0, next = 2),
            ChapterNavigation.targets(book, "text/kapitel1.xhtml#abschnitt"),
        )
        assertEquals(
            ChapterTargets(previous = null, next = 1),
            ChapterNavigation.targets(listOf("a.xhtml#start", "b.xhtml"), "a.xhtml"),
        )
    }

    @Test
    fun `unbekannte Datei hat keine Ziele`() {
        assertEquals(ChapterTargets(null, null), ChapterNavigation.targets(book, "text/fehlt.xhtml"))
        assertEquals(ChapterTargets(null, null), ChapterNavigation.targets(emptyList(), "a.xhtml"))
    }
}
