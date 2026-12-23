package io.github.nevslie.easypub.domain

import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Kennung eines Buchs ohne technische Vorsilbe wie `urn:isbn:`. */
data class BookIdentifier(val value: String, val isIsbn: Boolean) {

    companion object {
        private val PREFIX = Regex("""^(urn:)?(isbn|uuid):\s*""", RegexOption.IGNORE_CASE)
        private val ISBN_13 = Regex("""97[89]\d{10}""")

        /** Ein EPUB kann mehrere Kennungen haben. Die ISBN sagt am meisten aus, sonst gilt die erste. */
        fun best(identifiers: List<String>): BookIdentifier? {
            val all = identifiers.mapNotNull(::of)
            return all.firstOrNull { it.isIsbn } ?: all.firstOrNull()
        }

        private fun of(raw: String): BookIdentifier? {
            val prefix = PREFIX.find(raw.trim())
            val value = raw.trim().removePrefix(prefix?.value.orEmpty()).ifEmpty { return null }
            val isIsbn = prefix?.groupValues?.get(2).equals("isbn", ignoreCase = true) ||
                ISBN_13.matches(value.replace("-", "").replace(" ", ""))
            return BookIdentifier(value, isIsbn)
        }
    }
}

/** Erscheinungsdatum. Ohne [date] ist nur das Jahr bekannt. */
data class PublicationDate(val year: Int, val date: LocalDate? = null) {

    fun format(locale: Locale): String =
        date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)) ?: year.toString()

    companion object {
        private val OPF_DATE = Regex("""<(?:\w+:)?date\b([^<>]*)>\s*(\d{4})\b""")

        fun of(epochMillis: Long): PublicationDate? {
            // UTC, weil Readium ein Datum ohne Uhrzeit so ablegt. In der Zeitzone des Geräts wäre es oft der Vortag.
            val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneOffset.UTC).toLocalDate()
            return when {
                !isPlausible(date.year) -> null
                // Der 1. Januar steht fast immer für „nur das Jahr ist bekannt“.
                date.dayOfYear == 1 -> PublicationDate(date.year)
                else -> PublicationDate(date.year, date)
            }
        }

        /** Readium verwirft Angaben wie `2012` oder `2012-05`. Hier wird das Jahr aus der OPF-Datei gelesen. */
        fun yearFromOpf(opf: String): PublicationDate? =
            OPF_DATE.findAll(opf)
                .filterNot { "modification" in it.groupValues[1] }
                .map { it.groupValues[2].toInt() }
                .firstOrNull(::isPlausible)
                ?.let { PublicationDate(it) }

        /** Calibre schreibt für „unbekannt“ das Jahr 101. */
        private fun isPlausible(year: Int): Boolean = year in 1000..Year.now().value + 5
    }
}

object Languages {

    /** Sprachnamen zu den Kürzeln aus dem EPUB in der Sprache [locale], z. B. „Deutsch, Englisch“. */
    fun names(tags: List<String>, locale: Locale): String? =
        tags.mapNotNull { name(it.trim(), locale) }.distinct().joinToString(", ").ifEmpty { null }

    private fun name(tag: String, locale: Locale): String? {
        val language = Locale.forLanguageTag(tag.replace('_', '-'))
        return when {
            tag.isEmpty() || tag.equals("und", ignoreCase = true) -> null
            // Kein gültiges Kürzel, z. B. „English“: lieber unverändert zeigen als gar nicht.
            language.language.length !in 2..3 -> tag
            else -> language.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
        }
    }
}
