package io.github.nevslie.easypub.domain

/** Ziele der Kapitel-Buttons als Index in der Lesereihenfolge. `null` heißt: kein Ziel. */
data class ChapterTargets(val previous: Int?, val next: Int?)

object ChapterNavigation {

    /**
     * @param readingOrder Dateien des Buchs in Lesereihenfolge
     * @param href aktuelle Datei, Fragmente (`#abschnitt`) werden ignoriert
     */
    fun targets(readingOrder: List<String>, href: String): ChapterTargets {
        val file = href.withoutFragment()
        val index = readingOrder.indexOfFirst { it.withoutFragment() == file }
        if (index == -1) return ChapterTargets(previous = null, next = null)

        return ChapterTargets(
            previous = (index - 1).takeIf { it >= 0 },
            next = (index + 1).takeIf { it <= readingOrder.lastIndex },
        )
    }

    private fun String.withoutFragment(): String = substringBefore('#')
}
