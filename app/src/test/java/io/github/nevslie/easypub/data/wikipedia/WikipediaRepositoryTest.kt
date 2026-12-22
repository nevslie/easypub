package io.github.nevslie.easypub.data.wikipedia

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class WikipediaRepositoryTest {

    private val requests = mutableListOf<String>()

    /** Beantwortet bekannte Adressen mit 200, alle anderen mit 404. */
    private fun repository(vararg responses: Pair<String, String>) = WikipediaRepository(
        http = { url ->
            requests += url
            responses.toMap()[url]?.let { HttpResponse(200, it.toByteArray()) } ?: HttpResponse(404, ByteArray(0))
        },
        language = { "de" },
    )

    private fun failing(error: IOException) = WikipediaRepository(http = { throw error }, language = { "de" })

    private fun summaryUrl(title: String) = WikipediaApi.summaryUrl("de", title)
    private fun searchUrl(term: String) = WikipediaApi.searchUrl("de", term)

    private val cologne = """{"type":"standard","title":"Köln","displaytitle":"<span>Köln</span>",
        "thumbnail":{"source":"https://upload.wikimedia.org/koeln.jpg","width":320,"height":213},
        "content_urls":{"desktop":{"page":"https://de.wikipedia.org/wiki/K%C3%B6ln"},
        "mobile":{"page":"https://de.m.wikipedia.org/wiki/K%C3%B6ln"}},
        "description":"Stadt in Deutschland","extract":"Köln ist eine Großstadt am Rhein."}"""

    private fun standard(title: String) = """{"type":"standard","title":"$title","extract":"Text"}"""

    @Test
    fun `exakter Treffer kommt mit Bild und Link`() = runBlocking {
        val result = repository(summaryUrl("Köln") to cologne).lookUp("Köln,")
        assertEquals(
            WikipediaResult.Article(
                title = "Köln",
                extract = "Köln ist eine Großstadt am Rhein.",
                pageUrl = "https://de.m.wikipedia.org/wiki/K%C3%B6ln",
                imageUrl = "https://upload.wikimedia.org/koeln.jpg",
            ),
            result,
        )
    }

    @Test
    fun `ohne Bild und Link wird der Link aus dem Titel gebildet`() = runBlocking {
        val result = repository(summaryUrl("Öl") to standard("Öl")).lookUp("Öl") as WikipediaResult.Article
        assertNull(result.imageUrl)
        assertEquals("https://de.wikipedia.org/wiki/%C3%96l", result.pageUrl)
    }

    @Test
    fun `gebeugte Form oeffnet den Artikel, auch ueber eine Weiterleitung`() = runBlocking {
        val search = """{"query":{"search":[{"title":"Der Alchimist","snippet":""},
            {"title":"Alchemie","redirecttitle":"Alchemist","snippet":""}]}}"""
        val result = repository(
            searchUrl("Alchemisten") to search,
            summaryUrl("Alchemie") to standard("Alchemie"),
        ).lookUp("Alchemisten")
        assertEquals("Alchemie", (result as WikipediaResult.Article).title)
    }

    @Test
    fun `unklare Suchtreffer werden zur Auswahl angeboten`() = runBlocking {
        val search = """{"query":{"search":[{"title":"Alchemie","snippet":"a"},{"title":"Nicolas Flamel","snippet":"b"}]}}"""
        assertEquals(
            WikipediaResult.Choice(
                listOf(WikipediaResult.Option("Alchemie", "a"), WikipediaResult.Option("Nicolas Flamel", "b"))
            ),
            repository(searchUrl("Goldmacher") to search).lookUp("Goldmacher"),
        )
    }

    @Test
    fun `mehrdeutiger Begriff wird zur Auswahl angeboten`() = runBlocking {
        val result = repository(
            summaryUrl("Merkur") to """{"type":"disambiguation","title":"Merkur","extract":"Merkur steht für:"}""",
            WikipediaApi.wikitextUrl("de", "Merkur") to
                """{"parse":{"title":"Merkur","wikitext":"'''Merkur''' steht für:\n* [[Merkur (Planet)]], Planet\n"}}""",
        ).lookUp("Merkur")
        assertEquals(
            WikipediaResult.Choice(listOf(WikipediaResult.Option("Merkur (Planet)", "Merkur (Planet), Planet"))),
            result,
        )
    }

    @Test
    fun `ohne Treffer`() = runBlocking {
        val result = repository(searchUrl("Xqzzt") to """{"query":{"search":[]}}""").lookUp("Xqzzt")
        assertEquals(WikipediaResult.NotFound, result)
    }

    @Test
    fun `lange Markierungen und reine Satzzeichen werden nicht verschickt`() = runBlocking {
        assertEquals(WikipediaResult.TooLong, repository().lookUp("Ein langer Satz. ".repeat(10)))
        assertEquals(WikipediaResult.NotFound, repository().lookUp("…"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `fehlendes Internet und andere Fehler werden unterschieden`() = runBlocking {
        assertEquals(WikipediaResult.Offline, failing(UnknownHostException()).lookUp("Köln"))
        assertEquals(WikipediaResult.Failed, failing(IOException()).lookUp("Köln"))
        assertEquals(WikipediaResult.Failed, repository(summaryUrl("Köln") to "<html>Login</html>").lookUp("Köln"))
    }
}
