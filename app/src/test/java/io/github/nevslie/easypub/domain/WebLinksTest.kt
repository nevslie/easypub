package io.github.nevslie.easypub.domain

import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLinksTest {

    private fun parameters(url: String): Map<String, String> =
        URI(url).rawQuery.split("&").associate {
            it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
        }

    @Test
    fun `Übersetzer-Adresse enthält Text und Zielsprache`() {
        assertEquals(
            "https://translate.google.com/?sl=auto&tl=de&op=translate&text=good%20morning",
            WebLinks.translate("good morning", Locale.GERMANY),
        )
    }

    @Test
    fun `Umlaute werden als UTF-8 kodiert`() {
        assertEquals("https://www.google.com/search?q=Stra%C3%9Fe%20%C3%BCber", WebLinks.search("Straße über"))
    }

    @Test
    fun `Sonderzeichen und Zeilenumbrüche bleiben Teil des Textes`() {
        val text = "Müller & Söhne #1: 100% = 1+1?\n„Neue Zeile“ 📚"

        val url = WebLinks.translate(text, Locale.GERMAN)

        assertEquals(null, URI(url).fragment)
        assertEquals(setOf("sl", "tl", "op", "text"), parameters(url).keys)
        assertEquals(text, parameters(url)["text"])
        assertEquals(text, parameters(WebLinks.search(text))["q"])
    }

    @Test
    fun `Suchbegriff ist einzeilig`() {
        assertEquals("erste zweite dritte", WebLinks.searchQuery("  erste\n\nzweite \t dritte\n"))
    }

    @Test
    fun `kurzer Text wird nicht gekürzt`() {
        assertEquals("über uns", WebLinks.shorten("über uns", WebLinks.MAX_TRANSLATE_LENGTH))
    }

    @Test
    fun `langer Text wird an einer Wortgrenze gekürzt`() {
        assertEquals("eins zwei", WebLinks.shorten("eins zwei drei", 14))
        // Die Grenze liegt genau am Wortende: Das letzte Wort bleibt erhalten.
        assertEquals("eins zwei", WebLinks.shorten("eins zwei drei", 11))
    }

    @Test
    fun `Grenze zählt kodierte Zeichen`() {
        val result = WebLinks.shorten("ä".repeat(5_000), WebLinks.MAX_TRANSLATE_LENGTH)

        assertEquals(WebLinks.MAX_TRANSLATE_LENGTH / 6, result.length)
    }

    @Test
    fun `sehr langer Text ergibt eine begrenzte Adresse`() {
        val text = "Größe & Länge\n".repeat(50_000)

        val url = WebLinks.translate(WebLinks.shorten(text, WebLinks.MAX_TRANSLATE_LENGTH), Locale.GERMAN)

        assertTrue(url.length < WebLinks.MAX_TRANSLATE_LENGTH + 100)
        assertTrue(WebLinks.search(WebLinks.searchQuery(text)).length < WebLinks.MAX_SEARCH_LENGTH + 100)
    }

    @Test
    fun `Emojis werden beim Kürzen nicht zerschnitten`() {
        // Ein Emoji belegt kodiert zwölf Zeichen.
        assertEquals("📚", WebLinks.shorten("📚📚", 20))
    }

    @Test
    fun `Zielsprache nutzt die Kürzel von Google`() {
        fun language(tag: String) = WebLinks.translateLanguage(Locale.forLanguageTag(tag))

        assertEquals("de", language("de-AT"))
        assertEquals("id", language("id-ID"))
        assertEquals("no", language("nb-NO"))
        assertEquals("zh-CN", language("zh-CN"))
        assertEquals("zh-TW", language("zh-HK"))
        assertEquals("zh-TW", language("zh-Hant-TW"))
        assertEquals("zh-CN", language("zh-Hans-HK"))
    }
}
