package io.github.nevslie.easypub.data.wikipedia

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class WikipediaApiTest {

    @Test
    fun `Titel werden fuer den Pfad kodiert`() {
        assertEquals(
            "https://de.wikipedia.org/api/rest_v1/page/summary/K%C3%B6lner_Dom",
            WikipediaApi.summaryUrl("de", "Kölner Dom"),
        )
        assertEquals(
            "https://de.wikipedia.org/api/rest_v1/page/summary/AC%2FDC%3F",
            WikipediaApi.summaryUrl("de", "AC/DC?"),
        )
    }

    @Test
    fun `Geraetesprache wird zur Wikipedia-Subdomain`() {
        assertEquals("de", WikipediaApi.languageFor(Locale.forLanguageTag("de-AT")))
        assertEquals("he", WikipediaApi.languageFor(Locale.forLanguageTag("iw-IL")))
        assertEquals("no", WikipediaApi.languageFor(Locale.forLanguageTag("nb-NO")))
        assertEquals("en", WikipediaApi.languageFor(Locale.ROOT))
    }

    @Test
    fun `Begriffsklaerung liefert Artikel mit Erklaerung in Reihenfolge der Seite`() {
        val wikitext = """
            '''Merkur''' steht für:
            * [[Merkur (Planet)]], der sonnennächste Planet<ref>Quelle [[Falsch]]</ref>
            * [[Mercurius|Merkur]], ''römischer'' Gott der Händler
            * eine Münze, siehe [[Merkur&nbsp;(Münze)#Geschichte|Merkur-Münze]] {{SortKeyName}}
            ** [[Datei:Merkur.jpg|mini]] [[Star Wars: Episode I]]
            * ohne Link
            <!-- * [[Auskommentiert]] -->
            * [[:en:Mercury|Englisch]]
            * [[Merkur (Planet)|nochmal]]

            {{Begriffsklärung}}
        """.trimIndent()
        val json = org.json.JSONObject(
            mapOf("parse" to mapOf("title" to "Merkur", "wikitext" to wikitext))
        ).toString()

        val options = WikipediaApi.parseDisambiguation(json)

        assertEquals(
            listOf("Merkur (Planet)", "Mercurius", "Merkur (Münze)", "Star Wars: Episode I"),
            options.map { it.title },
        )
        assertEquals("Merkur (Planet), der sonnennächste Planet", options[0].description)
        assertEquals("Merkur, römischer Gott der Händler", options[1].description)
        assertEquals("eine Münze, siehe Merkur-Münze", options[2].description)
    }

    @Test
    fun `Suchtreffer werden ohne HTML gelesen`() {
        val hits = WikipediaApi.parseSearch(
            """{"batchcomplete":true,"query":{"search":[{"ns":0,"title":"Alchemie","redirecttitle":"Alchemist",
            "snippet":"Die <span class=\"searchmatch\">Alchemisten</span> &amp; ihre &quot;Künste&quot;"}]}}"""
        )
        assertEquals(
            listOf(WikipediaApi.SearchHit("Alchemie", "Alchemist", "Die Alchemisten & ihre \"Künste\"")),
            hits,
        )
    }
}
