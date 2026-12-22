package io.github.nevslie.easypub.domain

/** Ob gerade der Anfang und/oder das Ende eines Kapitels zu sehen ist. */
data class ChapterEdges(val atStart: Boolean, val atEnd: Boolean) {

    infix fun and(other: ChapterEdges) =
        ChapterEdges(atStart = atStart && other.atStart, atEnd = atEnd && other.atEnd)

    companion object {
        val NONE = ChapterEdges(atStart = false, atEnd = false)

        /**
         * Bestimmt die Ränder aus der Scrollposition. Alle Werte in Pixeln.
         *
         * Die `progression` von Readium taugt dafür nicht: Sie beschreibt den oberen Bildrand und
         * bleibt am Kapitelende deshalb unter 1.0. Bei Kapiteln, die ganz auf den Bildschirm
         * passen, ist sie immer 0. Solche Kapitel sind hier Anfang und Ende zugleich.
         */
        fun of(scrollY: Int, viewportHeight: Int, contentHeight: Int, tolerance: Int): ChapterEdges {
            // Noch nicht geladen oder ausgemessen.
            if (viewportHeight <= 0 || contentHeight <= 0) return NONE
            return ChapterEdges(
                atStart = scrollY <= tolerance,
                atEnd = scrollY + viewportHeight >= contentHeight - tolerance,
            )
        }
    }
}

/** Ziele der Kapitel-Buttons als Index in der Lesereihenfolge. `null` heißt: kein Button. */
data class ChapterTargets(val previous: Int?, val next: Int?)

object ChapterNavigation {

    /**
     * @param readingOrder Dateien des Buchs in Lesereihenfolge
     * @param href aktuelle Datei, Fragmente (`#abschnitt`) werden ignoriert
     */
    fun targets(readingOrder: List<String>, href: String, edges: ChapterEdges): ChapterTargets {
        val file = href.withoutFragment()
        val index = readingOrder.indexOfFirst { it.withoutFragment() == file }
        if (index == -1) return ChapterTargets(previous = null, next = null)

        return ChapterTargets(
            previous = (index - 1).takeIf { edges.atStart && it >= 0 },
            next = (index + 1).takeIf { edges.atEnd && it <= readingOrder.lastIndex },
        )
    }

    private fun String.withoutFragment(): String = substringBefore('#')
}
