package io.github.nevslie.easypub.domain

/** Ein Eintrag im Inhaltsverzeichnis, unabhängig von Readium, damit die Suche testbar bleibt. */
data class TocEntry(
    val href: String,
    val title: String?,
    val children: List<TocEntry> = emptyList(),
)

object TableOfContents {

    /**
     * Sucht den Kapitelnamen zu einer Datei im Buch. Fragmente (`#abschnitt`) werden ignoriert,
     * weil die Lesestelle nur die Datei kennt. Ein Kapitel geht seinen Unterkapiteln vor.
     *
     * Verweisen mehrere gleichrangige Kapitel auf dieselbe Datei, ist nicht erkennbar, welches
     * gemeint ist. Dann gibt es `null`, denn eine falsche Quellenangabe wäre schlechter als keine.
     */
    fun chapterTitle(entries: List<TocEntry>, href: String): String? =
        matches(entries, href.withoutFragment()).distinct().singleOrNull()

    private fun matches(entries: List<TocEntry>, file: String): List<String> =
        entries.flatMap { entry ->
            val title = entry.title?.trim()
            if (!title.isNullOrEmpty() && entry.href.withoutFragment() == file) {
                listOf(title)
            } else {
                matches(entry.children, file)
            }
        }

    private fun String.withoutFragment(): String = substringBefore('#')
}
