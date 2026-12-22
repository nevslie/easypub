package io.github.nevslie.easypub.domain

import java.net.URLEncoder
import java.util.Locale

/**
 * Baut die Adressen für Google-Übersetzer und Google-Suche.
 *
 * Bewusst ohne `android.net.Uri`, damit sich die Kodierung mit normalen Unit-Tests prüfen lässt.
 */
object WebLinks {

    /**
     * Zu lange Adressen lehnen die Server ab. Die Grenzen sind vorsichtig gewählt und zählen
     * kodierte Zeichen, weil z. B. ein Umlaut in der Adresse sechs Zeichen belegt.
     */
    const val MAX_TRANSLATE_LENGTH = 7_000
    const val MAX_SEARCH_LENGTH = 1_500

    fun translate(text: String, target: Locale): String =
        "https://translate.google.com/?sl=auto&tl=${translateLanguage(target)}&op=translate&text=${encode(text)}"

    fun search(query: String): String =
        "https://www.google.com/search?q=${encode(query)}"

    /** Suchbegriff aus markiertem Text: einzeilig und auf eine sinnvolle Länge gekürzt. */
    fun searchQuery(text: String): String =
        shorten(text.trim().replace(WHITESPACE, " "), MAX_SEARCH_LENGTH)

    /**
     * Kürzt [text] so, dass er kodiert höchstens [maxEncodedLength] Zeichen lang ist,
     * nach Möglichkeit an einer Wortgrenze.
     */
    fun shorten(text: String, maxEncodedLength: Int): String {
        var length = 0
        var end = 0
        while (end < text.length) {
            // Ganze Codepoints, damit z. B. ein Emoji nicht in der Mitte zerschnitten wird.
            val next = end + Character.charCount(text.codePointAt(end))
            length += encode(text.substring(end, next)).length
            if (length > maxEncodedLength) break
            end = next
        }
        if (end == text.length) return text

        val cut = text.substring(0, end)
        if (text[end].isWhitespace()) return cut.trimEnd()
        val lastSpace = cut.indexOfLast { it.isWhitespace() }
        // Sprachen ohne Leerzeichen würden sonst fast den ganzen Text verlieren.
        return if (lastSpace > end / 2) cut.substring(0, lastSpace).trimEnd() else cut
    }

    /** Google verwendet nicht für jede Sprache das Kürzel, das Android liefert. */
    internal fun translateLanguage(locale: Locale): String {
        // toLanguageTag() statt language: Das liefert je nach Version veraltete Kürzel wie "in".
        val language = locale.toLanguageTag().substringBefore('-')
        return when (language) {
            "zh" -> {
                val traditional = locale.script == "Hant" ||
                    (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
                if (traditional) "zh-TW" else "zh-CN"
            }
            "nb", "nn" -> "no"
            else -> language
        }
    }

    // URLEncoder schreibt Leerzeichen als "+", %20 ist überall eindeutig.
    // Ein echtes Plus ist zu diesem Zeitpunkt schon %2B.
    private fun encode(text: String): String =
        URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private val WHITESPACE = Regex("\\s+")
}
