package io.github.nevslie.easypub.data.wikipedia

import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Baut die Adressen der Wikipedia-API und liest ihre Antworten. */
object WikipediaApi {

    private const val MAX_SEARCH_RESULTS = 10
    private const val MAX_OPTIONS = 100

    data class Summary(val article: WikipediaResult.Article, val isDisambiguation: Boolean)

    data class SearchHit(val title: String, val redirectTitle: String?, val snippet: String)

    /** Bei einigen Sprachen weicht die Subdomain der Wikipedia vom Sprachcode des Geräts ab. */
    fun languageFor(locale: Locale): String =
        // toLanguageTag() liefert anders als getLanguage() immer die aktuellen Codes (he statt iw).
        when (val language = locale.toLanguageTag().substringBefore('-')) {
            "und", "" -> "en"
            "nb" -> "no"
            "fil" -> "tl"
            "gsw" -> "als"
            else -> language
        }

    fun summaryUrl(language: String, title: String): String =
        "https://$language.wikipedia.org/api/rest_v1/page/summary/${encode(title.replace(' ', '_'))}"

    fun searchUrl(language: String, term: String): String =
        apiUrl(language, "query", "list" to "search", "srprop" to "snippet|redirecttitle",
            "srlimit" to "$MAX_SEARCH_RESULTS", "srsearch" to term)

    fun wikitextUrl(language: String, title: String): String =
        apiUrl(language, "parse", "prop" to "wikitext", "redirects" to "1", "page" to title)

    private fun apiUrl(language: String, action: String, vararg parameters: Pair<String, String>): String =
        "https://$language.wikipedia.org/w/api.php?action=$action&format=json&formatversion=2" +
            parameters.joinToString("") { (name, value) -> "&$name=${encode(value)}" }

    // URLEncoder kodiert für Formulare, im Pfad wäre „+“ aber ein echtes Plus.
    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun parseSummary(language: String, json: String): Summary {
        val root = JSONObject(json)
        val title = root.getString("title")
        val urls = root.optJSONObject("content_urls")
        val pageUrl = listOf("mobile", "desktop")
            .firstNotNullOfOrNull { urls?.optJSONObject(it)?.optString("page")?.takeIf(::isHttps) }
            ?: "https://$language.wikipedia.org/wiki/${encode(title.replace(' ', '_'))}"
        return Summary(
            article = WikipediaResult.Article(
                title = title,
                extract = root.optString("extract").trim(),
                pageUrl = pageUrl,
                imageUrl = root.optJSONObject("thumbnail")?.optString("source")?.takeIf(::isHttps),
            ),
            isDisambiguation = root.optString("type") == "disambiguation",
        )
    }

    private fun isHttps(url: String) = url.startsWith("https://")

    fun parseSearch(json: String): List<SearchHit> {
        val hits = JSONObject(json).getJSONObject("query").getJSONArray("search")
        return List(hits.length()) { index ->
            val hit = hits.getJSONObject(index)
            SearchHit(
                title = hit.getString("title"),
                redirectTitle = hit.optString("redirecttitle").ifEmpty { null },
                snippet = plainText(hit.optString("snippet")),
            )
        }
    }

    /**
     * Liest die möglichen Artikel aus dem Quelltext einer Begriffsklärungsseite. Dort steht je
     * Bedeutung ein Listenpunkt mit Link und kurzer Erklärung. Die Linkliste der API wäre
     * alphabetisch, ohne Erklärungen und voller Links, die nichts mit dem Begriff zu tun haben.
     */
    fun parseDisambiguation(json: String): List<WikipediaResult.Option> =
        JSONObject(json).getJSONObject("parse").getString("wikitext")
            .replace(comment, "")
            .lineSequence()
            .filter { it.startsWith("*") }
            .mapNotNull(::parseOption)
            .distinctBy { it.title }
            .take(MAX_OPTIONS)
            .toList()

    private fun parseOption(line: String): WikipediaResult.Option? {
        val title = link.findAll(line)
            .map { plainText(it.groupValues[1].replace('_', ' ')).substringBefore('#').trim() }
            // Dateien und Schwesterprojekte überspringen. Titel wie „Star Wars: Episode I“ bleiben.
            .firstOrNull { it.isNotEmpty() && !namespaceLink.containsMatchIn(it) }
            ?: return null

        val description = plainText(
            line.trimStart('*', ':', '#', ' ')
                .replace(reference, "")
                .replace(template, "")
                .replace(link) { it.groupValues[2].ifEmpty { it.groupValues[1] } }
                .replace(boldOrItalic, "")
        )
        return WikipediaResult.Option(title, description.takeIf { it != title }.orEmpty())
    }

    private fun plainText(html: String): String =
        html.replace(tag, "")
            .replace("&nbsp;", " ")
            .replace("&shy;", "")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&ndash;", "–")
            .replace("&amp;", "&")
            .replace(whitespace, " ")
            .trim()

    // Alle Klammern sind maskiert, weil die Regex-Engine von Android strenger ist als die der JVM,
    // auf der die Unit-Tests laufen.
    private val comment = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val link = Regex("\\[\\[([^\\[\\]|]+)(?:\\|([^\\[\\]]*))?\\]\\]")
    private val namespaceLink = Regex("^:|^[^\\s:]+:\\S")
    private val reference = Regex("<ref[^>/]*/>|<ref.*?</ref>")
    private val template = Regex("\\{\\{[^\\{\\}]*\\}\\}")
    private val boldOrItalic = Regex("'{2,}")
    private val tag = Regex("<[^>]*>")
    private val whitespace = Regex("[\\s\\u00A0]+")
}
