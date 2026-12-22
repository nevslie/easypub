package io.github.nevslie.easypub.data.library

/**
 * Legt fest, unter welchem Namen ein importiertes Buch im Library-Ordner landet.
 */
object ImportNames {

    private const val EXTENSION = ".epub"
    private const val FALLBACK_NAME = "Buch"

    /** Dateisysteme erlauben meist 255 Bytes. Der Rest bleibt für Endung und Zähler frei. */
    private const val MAX_NAME_BYTES = 240

    /** Pfadtrenner und Zeichen, die auf SD-Karten (FAT) nicht erlaubt sind. */
    private const val FORBIDDEN_CHARS = "/\\:*?\"<>|"

    /**
     * Macht aus dem Dateinamen einer fremden App einen sicheren Namen mit der Endung `.epub`.
     * Führende Punkte fallen weg, weil der Scan versteckte Dateien überspringt.
     */
    fun sanitize(displayName: String?): String {
        val cleaned = displayName.orEmpty()
            .map { if (it in FORBIDDEN_CHARS || it.isISOControl()) '_' else it }
            .joinToString("")
            .trim()
        val base = if (cleaned.endsWith(EXTENSION, ignoreCase = true)) cleaned.dropLast(EXTENSION.length) else cleaned
        return limitBytes(base.trimStart('.', ' ')).trimEnd('.', ' ').ifEmpty { FALLBACK_NAME } + EXTENSION
    }

    /**
     * Hängt bei einem Konflikt einen Zähler an: `Buch.epub` → `Buch (2).epub`.
     * Groß- und Kleinschreibung zählt nicht, weil der Speicher von Android sie auch nicht unterscheidet.
     */
    fun resolveConflict(fileName: String, takenNames: Collection<String>): String {
        fun isTaken(name: String) = takenNames.any { it.equals(name, ignoreCase = true) }
        if (!isTaken(fileName)) return fileName
        val base = fileName.removeSuffix(EXTENSION)
        return generateSequence(2) { it + 1 }
            .map { "$base ($it)$EXTENSION" }
            .first { !isTaken(it) }
    }

    private fun limitBytes(name: String): String {
        var result = name
        while (result.toByteArray().size > MAX_NAME_BYTES) {
            // Zeichen außerhalb der BMP (z. B. Emojis) bestehen aus zwei Chars und dürfen nicht zerteilt werden.
            result = result.dropLast(if (result.last().isLowSurrogate()) 2 else 1)
        }
        return result
    }
}
