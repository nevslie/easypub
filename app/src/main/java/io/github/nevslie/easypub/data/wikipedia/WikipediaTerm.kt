package io.github.nevslie.easypub.data.wikipedia

import java.text.Normalizer
import java.util.Locale

/** Reine Textlogik rund um den markierten Begriff. */
object WikipediaTerm {

    /** Längere Markierungen sind Sätze und keine Begriffe. Sie werden gar nicht erst verschickt. */
    const val MAX_LENGTH = 100

    private const val EDGE_PUNCTUATION = ".,;:!?…\"'„“”‚‘’«»‹›-–—*/"

    private val invisible = Regex("[\\u00AD\\u200B-\\u200D\\u2060\\uFEFF]")
    private val whitespace = Regex("[\\s\\u00A0]+")
    private val diacritics = Regex("\\p{Mn}+")

    /** Entfernt, was beim Markieren leicht mitkommt: Satzzeichen, Umbrüche, weiche Trennzeichen. */
    fun clean(selection: String): String {
        var term = Normalizer.normalize(selection, Normalizer.Form.NFC)
            .replace(invisible, "")
            .replace(whitespace, " ")
        while (true) {
            val before = term
            term = term.trim { it == ' ' || it in EDGE_PUNCTUATION }
            // Klammern nur ohne Gegenstück entfernen, sonst ginge „Merkur (Planet)“ kaputt.
            if (term.startsWith('(') && ')' !in term) term = term.drop(1)
            if (term.endsWith(')') && '(' !in term) term = term.dropLast(1)
            if (term.startsWith('(') && term.indexOf(')') == term.lastIndex) term = term.drop(1).dropLast(1)
            if (term == before) return term
        }
    }

    /**
     * Ob [title] sehr wahrscheinlich nur eine andere Beugung von [term] ist,
     * z. B. „Alchemist“ zu „Alchemisten“ oder „Haus“ zu „Häuser“.
     */
    fun isInflection(term: String, title: String): Boolean {
        val termWords = fold(term).split(' ')
        val titleWords = fold(title).split(' ')
        if (termWords.size != titleWords.size) return false

        var matched = false
        termWords.zip(titleWords).forEach { (a, b) ->
            val (short, long) = if (a.length <= b.length) a to b else b to a
            when {
                long.length <= 3 && termWords.size > 1 -> Unit // Artikel wie „der“ und „des“
                short.length >= 3 && long.startsWith(short) && long.length - short.length <= 3 -> matched = true
                else -> return false
            }
        }
        return matched
    }

    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(diacritics, "").lowercase(Locale.ROOT)
}
