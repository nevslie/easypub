package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlTextTest {

    @Test
    fun `reiner Text behält seine Absätze`() {
        assertEquals("Erster Absatz.\n\nZweiter.", HtmlText.toPlainText("  Erster Absatz.\r\n\r\nZweiter. "))
    }

    @Test
    fun `Absätze, Umbrüche und Listen bleiben erkennbar`() {
        assertEquals(
            "Ein Hobbit\nauf Reisen.\n\nMit:\n\n• Gandalf\n• Bilbo\n\nEnde",
            HtmlText.toPlainText(
                """<div><p class="a">Ein <b>Hobbit</b><br/>auf
                Reisen.</p> <p>Mit:</p><ul> <li>Gandalf</li> <li>Bilbo</li> </ul>Ende</div>""",
            ),
        )
    }

    @Test
    fun `Entitäten werden aufgelöst`() {
        assertEquals("„Größe“ & Maß… € <b>", HtmlText.toPlainText("&bdquo;Gr&ouml;&szlig;e&ldquo; &amp; Ma&#223;&#x2026; &#8364; &lt;b&gt;"))
        assertEquals("&unbekannt; AT&T", HtmlText.toPlainText("&unbekannt; AT&T"))
        assertEquals("a", HtmlText.toPlainText("a&#0;&#9999999;"))
    }

    @Test
    fun `Kommentare und Stylesheets verschwinden`() {
        assertEquals("Text", HtmlText.toPlainText("<style>p { color: red }</style><!-- <p>weg</p> --><p>Text</p>"))
    }

    @Test
    fun `Vergleichszeichen im Text ist kein Tag`() {
        assertEquals("3 < 5 und 7 > 6", HtmlText.toPlainText("3 < 5 und 7 > 6"))
    }

    @Test
    fun `ohne Text bleibt nichts übrig`() {
        assertNull(HtmlText.toPlainText("  "))
        assertNull(HtmlText.toPlainText("<p>&nbsp;</p><br/>"))
    }

    @Test
    fun `sehr lange Beschreibungen werden gekürzt`() {
        val text = HtmlText.toPlainText("<p>" + "Wort ".repeat(100_000) + "</p>")!!
        assertTrue(text.length < 21_000)
        assertTrue(text.endsWith("…"))
    }
}
