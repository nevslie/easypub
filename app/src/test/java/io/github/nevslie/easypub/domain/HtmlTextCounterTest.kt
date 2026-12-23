package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTextCounterTest {

    private fun count(html: String, chunkSize: Int = Int.MAX_VALUE, bytes: ByteArray = html.toByteArray()): Long =
        HtmlTextCounter().apply { bytes.toList().chunked(chunkSize).forEach { add(it.toByteArray()) } }.count

    @Test
    fun `zählt nur sichtbaren Text`() {
        val html = """<?xml version="1.0"?><html><head><title>Titel</title><style>p > a { }</style></head>""" +
            """<body class="x > y"><!-- Kommentar > mit <b>Tag</b> --><p>Hallo <b>Welt</b></p></body></html>"""
        assertEquals(10, count(html))
    }

    @Test
    fun `eingebettete Bilder blähen das Ergebnis nicht auf`() {
        assertEquals(3, count("""<p>a<img src="data:image/png;base64,${"QUJD".repeat(50_000)}"/>bc</p>"""))
    }

    @Test
    fun `Skripte zählen nicht, auch nicht mit Vergleichszeichen`() {
        assertEquals(2, count("<p>a</p><script>if (a<b && c > 'd') { x('<p>nein</p>') }</script><p>b</p>"))
    }

    @Test
    fun `selbstschließendes Skript verschluckt nicht den Rest`() {
        assertEquals(4, count("""<script src="a.js"/><p>Text</p>"""))
        assertEquals(4, count("""<head /><p>Text</p>"""))
    }

    @Test
    fun `mehrere Leerzeichen und Umbrüche zählen als eins`() {
        assertEquals(3, count("<p>\n    a \n\t <i> b</i></p>"))
    }

    @Test
    fun `Umlaute und Entitäten zählen als ein Zeichen`() {
        assertEquals(3, count("äß€"))
        assertEquals(3, count("a&auml;&#8230;"))
        assertEquals(5, count("a & b"))
        assertEquals(3, count("äöü", bytes = "äöü".toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun `die Abschnittsgrenzen spielen keine Rolle`() {
        val html = "<head><title>x</title></head><p class='a>b'>Größe &amp; Maß</p><!-- -- > --><p>Ende</p>"
        val expected = count(html)
        assertEquals(15, expected)
        for (size in 1..7) assertEquals(expected, count(html, chunkSize = size))
    }
}
