package io.github.nevslie.easypub.data.wikipedia

import kotlinx.coroutines.CancellationException
import org.json.JSONException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

sealed interface WikipediaResult {

    data class Article(
        val title: String,
        val extract: String,
        val pageUrl: String,
        val imageUrl: String?,
    ) : WikipediaResult

    /** Der Begriff ist mehrdeutig oder die Suche hat keinen eindeutigen Treffer. */
    data class Choice(val options: List<Option>) : WikipediaResult

    data class Option(val title: String, val description: String)

    data object NotFound : WikipediaResult

    data object TooLong : WikipediaResult

    data object Offline : WikipediaResult

    data object Failed : WikipediaResult
}

class WikipediaRepository(
    private val http: HttpClient,
    private val language: () -> String,
) {

    /** Sucht den Artikel zu einem im Buch markierten Text. */
    suspend fun lookUp(selection: String): WikipediaResult {
        val term = WikipediaTerm.clean(selection)
        return when {
            term.isEmpty() -> WikipediaResult.NotFound
            term.length > WikipediaTerm.MAX_LENGTH -> WikipediaResult.TooLong
            else -> open(term)
        }
    }

    /** Lädt den Artikel mit diesem Titel. Gibt es ihn nicht, wird danach gesucht. */
    suspend fun open(title: String): WikipediaResult =
        try {
            val language = language()
            summary(language, title) ?: search(language, title)
        } catch (e: IOException) {
            when (e) {
                is UnknownHostException, is ConnectException, is NoRouteToHostException -> WikipediaResult.Offline
                else -> WikipediaResult.Failed
            }
        } catch (_: JSONException) {
            // Zum Beispiel die Anmeldeseite eines öffentlichen WLANs statt der API-Antwort.
            WikipediaResult.Failed
        }

    /** Das Bild ist nur Beiwerk: Klappt es nicht, wird der Artikel ohne Bild angezeigt. */
    suspend fun loadImage(url: String): ByteArray? =
        try {
            http.get(url).takeIf { it.code == 200 }?.body
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun summary(language: String, title: String): WikipediaResult? {
        val response = http.get(WikipediaApi.summaryUrl(language, title))
        // 400 kommt bei Zeichen, die in Titeln nicht erlaubt sind. Die Suche verträgt sie.
        if (response.code == 404 || response.code == 400) return null

        val summary = WikipediaApi.parseSummary(language, response.requireText())
        if (!summary.isDisambiguation) return summary.article

        val page = http.get(WikipediaApi.wikitextUrl(language, summary.article.title))
        val options = WikipediaApi.parseDisambiguation(page.requireText())
        // Ohne lesbare Liste bleibt immerhin die Seite selbst mit ihrem Link.
        return if (options.isEmpty()) summary.article else WikipediaResult.Choice(options)
    }

    private suspend fun search(language: String, term: String): WikipediaResult {
        val hits = WikipediaApi.parseSearch(http.get(WikipediaApi.searchUrl(language, term)).requireText())
        val inflected = hits.firstOrNull { hit ->
            WikipediaTerm.isInflection(term, hit.title) ||
                hit.redirectTitle?.let { WikipediaTerm.isInflection(term, it) } == true
        }
        // Nur bei gebeugten Formen direkt öffnen. Sonst enthält der erste Treffer das Wort
        // vielleicht nur zufällig, und die Wahl bleibt beim Nutzer.
        return inflected?.let { summary(language, it.title) }
            ?: hits.map { WikipediaResult.Option(it.title, it.snippet) }
                .takeIf { it.isNotEmpty() }
                ?.let(WikipediaResult::Choice)
            ?: WikipediaResult.NotFound
    }

    private fun HttpResponse.requireText(): String =
        if (code == 200) text else throw IOException("Wikipedia antwortet mit $code")
}
