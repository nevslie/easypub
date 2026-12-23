package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageCountTest {

    private fun pageList(vararg labels: Any?): Int? =
        PageCount.fromPageList(labels.flatMap { if (it is Iterable<*>) it.toList() else listOf(it) }.map { it?.toString() })
            ?.also { assertEquals(false, it.isEstimate) }
            ?.pages

    @Test
    fun `nimmt die letzte Seite der gedruckten Ausgabe`() {
        assertEquals(320, pageList(1..320))
        assertEquals(320, pageList((1..320).map { "Seite $it" }))
    }

    @Test
    fun `römische Ziffern im Vorspann zählen nicht mit`() {
        assertEquals(200, pageList("i", "ii", "iii", "iv", "XII", 1..200))
        assertNull(pageList("i", "ii", "iii", "iv", "v", "vi"))
    }

    @Test
    fun `fehlende und doppelte Seiten stören nicht`() {
        assertEquals(310, pageList(7..100, 100, 104..200, null, "", 205..310))
    }

    @Test
    fun `ein Ausreißer verfälscht das Ergebnis nicht`() {
        assertEquals(201, pageList(1..100, 2019, 101..200))
    }

    @Test
    fun `Sammelband mit mehreren Zählungen wird zusammengezählt`() {
        assertEquals(550, pageList(1..300, 1..250))
    }

    @Test
    fun `Band mit fortlaufender Zählung beginnt nicht bei null`() {
        assertEquals(400, pageList(401..800))
    }

    @Test
    fun `lückenhafte oder unklare Listen werden verworfen`() {
        assertNull(pageList())
        assertNull(pageList(1, 2, 3))
        assertNull(pageList(1, 25, 60, 90, 130, 170))
        assertNull(pageList((1..50).map { "3-$it" }))
        assertNull(pageList((1..50).map { "999999999$it" }))
    }

    @Test
    fun `Angabe aus den Metadaten muss eine sinnvolle Zahl sein`() {
        assertEquals(PageCount(412, isEstimate = false), PageCount.fromMetadata(" 412 "))
        assertNull(PageCount.fromMetadata(null))
        assertNull(PageCount.fromMetadata("0"))
        assertNull(PageCount.fromMetadata("-5"))
        assertNull(PageCount.fromMetadata("viele"))
    }

    @Test
    fun `Schätzung rechnet je Dokument in Seiten um`() {
        assertEquals(PageCount(20, isEstimate = true), PageCount.estimate(listOf(30_000)))
        assertEquals(3, PageCount.estimate(listOf(1_500, 1_501))?.pages)
    }

    @Test
    fun `Dokumente ohne Text zählen als eine Seite`() {
        assertEquals(24, PageCount.estimate(List(24) { 0L })?.pages)
        assertNull(PageCount.estimate(emptyList()))
    }

    @Test
    fun `sehr große Bücher laufen nicht über`() {
        assertEquals(Int.MAX_VALUE, PageCount.estimate(listOf(Long.MAX_VALUE / 2))?.pages)
    }
}
