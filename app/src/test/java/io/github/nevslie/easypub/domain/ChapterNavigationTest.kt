package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterNavigationTest {

    private val both = ChapterEdges(atStart = true, atEnd = true)
    private val start = ChapterEdges(atStart = true, atEnd = false)
    private val end = ChapterEdges(atStart = false, atEnd = true)

    private val book = listOf("text/cover.xhtml", "text/kapitel1.xhtml", "text/kapitel2.xhtml")

    private fun edges(scrollY: Int, contentHeight: Int, viewportHeight: Int = 2_000) =
        ChapterEdges.of(scrollY, viewportHeight, contentHeight, tolerance = 20)

    private fun targets(href: String, edges: ChapterEdges) =
        ChapterNavigation.targets(book, href, edges)

    @Test
    fun `langes Kapitel zeigt erst den Anfang und zuletzt das Ende`() {
        assertEquals(start, edges(scrollY = 0, contentHeight = 10_000))
        assertEquals(ChapterEdges.NONE, edges(scrollY = 4_000, contentHeight = 10_000))
        // Am Ende steht der obere Bildrand erst bei 80 %.
        assertEquals(end, edges(scrollY = 8_000, contentHeight = 10_000))
    }

    @Test
    fun `kleine Abweichungen am Rand zaehlen noch als Rand`() {
        assertEquals(start, edges(scrollY = 20, contentHeight = 10_000))
        assertEquals(ChapterEdges.NONE, edges(scrollY = 21, contentHeight = 10_000))
        assertEquals(end, edges(scrollY = 7_980, contentHeight = 10_000))
        assertEquals(ChapterEdges.NONE, edges(scrollY = 7_979, contentHeight = 10_000))
    }

    @Test
    fun `Kapitel kuerzer als der Bildschirm ist Anfang und Ende zugleich`() {
        assertEquals(both, edges(scrollY = 0, contentHeight = 2_000))
        assertEquals(both, edges(scrollY = 0, contentHeight = 500))
    }

    @Test
    fun `groessere Schrift macht aus dem Kapitelende wieder die Mitte`() {
        assertEquals(end, edges(scrollY = 8_000, contentHeight = 10_000))
        assertEquals(ChapterEdges.NONE, edges(scrollY = 8_000, contentHeight = 14_000))
    }

    @Test
    fun `ohne ausgemessenen Inhalt gibt es keine Raender`() {
        assertEquals(ChapterEdges.NONE, edges(scrollY = 0, contentHeight = 0))
        assertEquals(ChapterEdges.NONE, edges(scrollY = 0, contentHeight = 500, viewportHeight = 0))
    }

    @Test
    fun `Ziele sind die Nachbarn in der Lesereihenfolge`() {
        assertEquals(ChapterTargets(previous = 0, next = 2), targets("text/kapitel1.xhtml", both))
        assertEquals(ChapterTargets(previous = 0, next = null), targets("text/kapitel1.xhtml", start))
        assertEquals(ChapterTargets(previous = null, next = 2), targets("text/kapitel1.xhtml", end))
        assertEquals(ChapterTargets(null, null), targets("text/kapitel1.xhtml", ChapterEdges.NONE))
    }

    @Test
    fun `kein Ziel vor dem Anfang und hinter dem Ende des Buchs`() {
        assertEquals(ChapterTargets(previous = null, next = 1), targets("text/cover.xhtml", both))
        assertEquals(ChapterTargets(previous = 1, next = null), targets("text/kapitel2.xhtml", both))
        assertEquals(
            ChapterTargets(null, null),
            ChapterNavigation.targets(listOf("text/alles.xhtml"), "text/alles.xhtml", both),
        )
    }

    @Test
    fun `Fragmente werden beim Vergleich ignoriert`() {
        assertEquals(ChapterTargets(previous = 0, next = 2), targets("text/kapitel1.xhtml#abschnitt", both))
        assertEquals(
            ChapterTargets(previous = null, next = 1),
            ChapterNavigation.targets(listOf("a.xhtml#start", "b.xhtml"), "a.xhtml", both),
        )
    }

    @Test
    fun `unbekannte Datei hat keine Ziele`() {
        assertEquals(ChapterTargets(null, null), targets("text/fehlt.xhtml", both))
        assertEquals(ChapterTargets(null, null), ChapterNavigation.targets(emptyList(), "a.xhtml", both))
    }
}
