package io.github.nevslie.easypub.domain

/**
 * Markierter Text mit den Angaben zum Buch, die beim Teilen mitgeschickt werden.
 * Was unbekannt ist, ist `null` und wird weggelassen.
 */
data class Quote(
    val text: String,
    val title: String?,
    val author: String?,
    val chapter: String?,
    /** Fortschritt im ganzen Buch in Prozent, 0 bis 100. */
    val progress: Int?,
) {
    companion object {
        fun of(
            text: String,
            title: String?,
            author: String?,
            chapter: String?,
            progression: Double?,
        ) = Quote(
            text = text,
            title = title.clean(),
            author = author.clean(),
            chapter = chapter.clean(),
            // Progress.percent() macht aus unbekannt 0 %. Das wäre hier eine falsche Angabe.
            progress = progression?.takeUnless { it.isNaN() }?.let(Progress::percent),
        )

        private fun String?.clean(): String? = this?.trim()?.ifEmpty { null }
    }
}
