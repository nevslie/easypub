package io.github.nevslie.easypub.domain

/** Seitenzahl eines Buchs. [isEstimate] trennt die Schätzung von Angaben aus dem EPUB. */
data class PageCount(val pages: Int, val isEstimate: Boolean) {

    companion object {

        /**
         * Zeichen je geschätzter Seite, Leerzeichen eingeschlossen. Das ist die Normseite der
         * VG Wort. Die Normseite im Lektorat fasst 1.800 Zeichen, aber nur bei vollen Zeilen.
         * Durch Absätze und Dialoge steht auf einer gedruckten Romanseite eher weniger.
         */
        private const val CHARACTERS_PER_PAGE = 1_500

        /** So viele Seiten dürfen in der Seitenliste fehlen, z. B. Leerseiten oder Bildtafeln. */
        private const val MAX_GAP = 20

        private const val MIN_LABELS = 5
        private const val MAX_PAGES = 100_000

        /** Genau eine Zahl, z. B. „12“ oder „Seite 12“, aber nicht „3-12“ (Kapitel und Seite). */
        private val PAGE_NUMBER = Regex("""^\D*(\d{1,5})\D*$""")

        /** Ausdrückliche Angabe in den Metadaten. */
        fun fromMetadata(value: String?): PageCount? =
            value?.trim()?.toIntOrNull()?.takeIf { it in 1 until MAX_PAGES }?.let { PageCount(it, isEstimate = false) }

        /**
         * Seitenzahl der gedruckten Ausgabe aus den Einträgen der `page-list`, in Lesereihenfolge.
         * Null, wenn sich daraus keine glaubwürdige Zahl ergibt.
         *
         * Die Einträge zu zählen reicht nicht, weil Leerseiten oft fehlen. Die höchste Zahl allein
         * reicht auch nicht: Ein Ausreißer wie „2019“ oder ein Sammelband, der mehrmals bei 1
         * beginnt, ergäbe Unsinn. Deshalb zählen zusammenhängende Abschnitte. Römische Ziffern
         * (Vorspann) bleiben wie bei Verlagsangaben üblich außen vor.
         */
        fun fromPageList(labels: List<String?>): PageCount? {
            val numbers = labels.mapNotNull { label ->
                label?.let(PAGE_NUMBER::find)?.groupValues?.get(1)?.toIntOrNull()
            }
            if (numbers.size < MIN_LABELS) return null

            var pages = 0
            var sections = 0
            var previous: Int? = null
            for (number in numbers) {
                val last = previous
                pages += when {
                    last != null && number in last..last + MAX_GAP -> number - last
                    else -> {
                        sections++
                        // Am Anfang fehlen oft Titelei und Impressum. Fängt das Buch viel weiter
                        // hinten an (z. B. Band 2 ab Seite 401), zählen die Seiten davor nicht mit.
                        if (last == null && number in 1..MAX_GAP) number else 1
                    }
                }
                previous = number
            }
            // Viele kurze Abschnitte: Die Liste nennt nur einzelne Seiten, etwa die Kapitelanfänge.
            if (sections > 1 && sections * 10 > numbers.size) return null
            return PageCount(pages, isEstimate = false)
        }

        /**
         * Schätzung aus den Textzeichen der einzelnen Dokumente (meist ein Kapitel je Dokument).
         *
         * Jedes Dokument beginnt eine neue Seite, wie Kapitel im Druck. Ein Dokument nur mit einem
         * Bild zählt dadurch als eine Seite, egal wie groß das Bild ist.
         */
        fun estimate(charactersPerDocument: List<Long>): PageCount? {
            if (charactersPerDocument.isEmpty()) return null
            val pages = charactersPerDocument.sumOf { characters ->
                ((characters + CHARACTERS_PER_PAGE - 1) / CHARACTERS_PER_PAGE).coerceAtLeast(1)
            }
            return PageCount(pages.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), isEstimate = true)
        }
    }
}
