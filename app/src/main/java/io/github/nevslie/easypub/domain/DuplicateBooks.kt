package io.github.nevslie.easypub.domain

/** Die Angaben, an denen sich zwei Dateien als dasselbe Buch erkennen lassen. */
data class BookKey(val title: String, val author: String?, val identifier: String?)

object DuplicateBooks {

    /**
     * Der Titel muss immer passen, dazu der Autor oder die Kennung aus dem EPUB. Die Kennung allein
     * genügt nicht, weil manche Programme in jedes Buch dieselbe schreiben.
     */
    fun isSame(a: BookKey, b: BookKey): Boolean {
        if (normalize(a.title) != normalize(b.title)) return false
        val sameIdentifier = !a.identifier.isNullOrBlank() && a.identifier.trim() == b.identifier?.trim()
        return sameIdentifier || normalize(a.author) == normalize(b.author)
    }

    /**
     * Liefert die Einträge aus [candidates], die es in [existing] oder weiter vorne in
     * [candidates] schon gibt.
     */
    fun <T> find(candidates: List<Pair<T, BookKey>>, existing: List<BookKey>): List<Pair<T, BookKey>> {
        val known = existing.toMutableList()
        return candidates.filter { (_, key) ->
            known.any { isSame(it, key) }.also { known += key }
        }
    }

    private fun normalize(text: String?): String =
        text.orEmpty().trim().lowercase().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
}
