package io.github.nevslie.easypub.domain

/** Macht aus einer Buchbeschreibung, die HTML enthalten kann, reinen Text mit Absätzen. */
object HtmlText {

    /** Weit mehr als ein Klappentext. Schützt die Anzeige vor Dateien, die hier ganze Kapitel ablegen. */
    private const val MAX_LENGTH = 20_000

    private val IGNORED = Regex(
        """<!--.*?-->|<(script|style)\b[^<>]*>.*?</\1\s*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    // Nach „<“ muss ein Buchstabe folgen, damit „3 < 5“ stehen bleibt.
    private val TAG = Regex("""</?([a-z][a-z0-9]*)\b[^<>]*>""", RegexOption.IGNORE_CASE)
    private val PARAGRAPHS = setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "blockquote")
    private val WHITESPACE = Regex("""\s+""")
    private val ENTITY = Regex("""&(#x[0-9a-f]{1,6}|#[0-9]{1,7}|[a-z]{2,8});""", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("""[ \t\u00A0]+""")
    private val SPACES_AT_BREAK = Regex(""" ?\n ?""")
    private val BLANK_LINES = Regex("""\n{3,}""")

    private val NAMED_ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "auml" to "ä", "ouml" to "ö", "uuml" to "ü", "Auml" to "Ä", "Ouml" to "Ö", "Uuml" to "Ü", "szlig" to "ß",
        "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "bull" to "•", "shy" to "",
        "bdquo" to "„", "ldquo" to "“", "rdquo" to "”", "sbquo" to "‚", "lsquo" to "‘", "rsquo" to "’",
        "laquo" to "«", "raquo" to "»",
    )

    /** Null, wenn kein Text übrig bleibt. */
    fun toPlainText(html: String): String? {
        val source = html.take(MAX_LENGTH).replace("\r\n", "\n")
        val withoutTags = if (TAG.containsMatchIn(source)) {
            // Zeilenumbrüche im Quelltext haben in HTML keine Bedeutung.
            source.replace(IGNORED, " ").replace(WHITESPACE, " ").replace(TAG) { tag ->
                val name = tag.groupValues[1].lowercase()
                val isClosing = tag.value.startsWith("</")
                when {
                    name in PARAGRAPHS -> "\n\n"
                    name == "br" || name == "tr" -> "\n"
                    name == "li" -> if (isClosing) "" else "\n• "
                    else -> ""
                }
            }
        } else {
            source
        }
        val text = withoutTags
            // Erst jetzt, damit ein maskiertes „&lt;“ nicht als Tag gilt.
            .replace(ENTITY) { decode(it) }
            .replace(SPACES, " ")
            .replace(SPACES_AT_BREAK, "\n")
            .replace(BLANK_LINES, "\n\n")
            .trim()
        return when {
            text.isEmpty() -> null
            html.length > MAX_LENGTH -> "$text …"
            else -> text
        }
    }

    private fun decode(entity: MatchResult): String {
        val name = entity.groupValues[1]
        if (!name.startsWith("#")) return NAMED_ENTITIES[name] ?: entity.value
        val isHex = name[1] == 'x' || name[1] == 'X'
        val code = if (isHex) name.drop(2).toInt(16) else name.drop(1).toInt()
        return if (code != 0 && Character.isValidCodePoint(code)) String(Character.toChars(code)) else ""
    }
}
