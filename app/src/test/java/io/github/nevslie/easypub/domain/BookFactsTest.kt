package io.github.nevslie.easypub.domain

import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookFactsTest {

    private fun date(iso: String) = PublicationDate.of(Instant.parse(iso).toEpochMilli())

    @Test
    fun `ISBN wird erkannt und bevorzugt`() {
        assertEquals(BookIdentifier("9783608938288", isIsbn = true), BookIdentifier.best(listOf("urn:isbn:9783608938288")))
        assertEquals(
            BookIdentifier("978-3-608-93828-8", isIsbn = true),
            BookIdentifier.best(listOf("urn:uuid:1234", "978-3-608-93828-8")),
        )
    }

    @Test
    fun `ohne ISBN gilt die erste Kennung`() {
        assertEquals(BookIdentifier("1234", isIsbn = false), BookIdentifier.best(listOf(" ", "urn:uuid:1234", "abc")))
        assertNull(BookIdentifier.best(listOf("", "urn:isbn:")))
    }

    @Test
    fun `Datum bleibt unabhängig von der Zeitzone gleich`() {
        assertEquals(PublicationDate(1937, LocalDate.of(1937, 9, 21)), date("1937-09-21T00:00:00Z"))
        assertEquals("21. September 1937", date("1937-09-21T00:00:00Z")?.format(Locale.GERMANY))
    }

    @Test
    fun `erster Januar steht nur für das Jahr`() {
        assertEquals("2012", date("2012-01-01T00:00:00Z")?.format(Locale.GERMANY))
    }

    @Test
    fun `Platzhalter für unbekanntes Datum wird weggelassen`() {
        assertNull(date("0101-01-01T00:00:00Z"))
    }

    @Test
    fun `Jahr kommt notfalls aus der OPF-Datei`() {
        assertEquals(
            PublicationDate(2012),
            PublicationDate.yearFromOpf(
                """<dc:date opf:event="modification">2020</dc:date><dc:date opf:event="publication"> 2012-05</dc:date>""",
            ),
        )
        assertNull(PublicationDate.yearFromOpf("<dc:date>unbekannt</dc:date><dc:title>1984</dc:title>"))
    }

    @Test
    fun `Sprachen werden ausgeschrieben`() {
        assertEquals("Deutsch, Englisch", Languages.names(listOf("de", "en", "de"), Locale.GERMAN))
        assertEquals("Deutsch (Österreich)", Languages.names(listOf("de_AT"), Locale.GERMAN))
        assertEquals("Français", Languages.names(listOf("fr"), Locale.FRENCH))
    }

    @Test
    fun `unbekannte Sprachangaben`() {
        assertEquals("English", Languages.names(listOf("English"), Locale.GERMAN))
        assertNull(Languages.names(listOf("und", " "), Locale.GERMAN))
        assertNull(Languages.names(emptyList(), Locale.GERMAN))
    }
}
