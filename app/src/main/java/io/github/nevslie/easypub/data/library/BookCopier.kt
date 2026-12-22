package io.github.nevslie.easypub.data.library

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Ergebnis eines Imports, gezählt in Dateien. */
data class ImportResult(
    val imported: Int = 0,
    val failed: Int = 0,
    /** Ausgewählte Dateien, die keine EPUBs sind. */
    val rejected: Int = 0,
) {
    enum class Part { IMPORTED, FAILED, REJECTED }

    /** Die Teile der Meldung in Anzeigereihenfolge. Was nicht vorkam, wird nicht erwähnt. */
    val parts: List<Pair<Part, Int>>
        get() = listOf(Part.IMPORTED to imported, Part.FAILED to failed, Part.REJECTED to rejected)
            .filter { (_, count) -> count > 0 }
}

/** Dateizugriffe beim Kopieren, getrennt von der Ablauflogik, damit diese ohne Android testbar ist. */
interface CopyFiles<U> {
    fun openSource(source: U): InputStream

    /** Namen aller Einträge direkt im Zielordner. */
    fun existingNames(): List<String>

    /** Legt eine neue, leere Datei im Zielordner an. */
    fun createTarget(name: String): U
    fun openTarget(target: U): OutputStream
    fun deleteTarget(target: U)
}

interface ImportFiles<U> : CopyFiles<U> {
    data class Source(val name: String?, val mimeType: String?)

    fun describe(source: U): Source
    fun onError(source: U, error: Exception)
}

/** Kopiert ausgewählte EPUBs in den Zielordner. Eine fehlerhafte Datei hält die übrigen nicht auf. */
object BookCopier {

    fun <U> copyAll(sources: List<U>, files: ImportFiles<U>): ImportResult {
        // Lazy, damit ein nicht lesbarer Zielordner als Fehler der einzelnen Dateien gezählt wird.
        val takenNames by lazy { files.existingNames().toMutableSet() }
        var result = ImportResult()
        for (source in sources) {
            result = try {
                val info = files.describe(source)
                if (EpubFiles.isEpub(info.name.orEmpty(), info.mimeType)) {
                    val name = ImportNames.resolveConflict(ImportNames.sanitize(info.name), takenNames)
                    copy(source, name, files)
                    takenNames += name
                    result.copy(imported = result.imported + 1)
                } else {
                    result.copy(rejected = result.rejected + 1)
                }
            } catch (e: Exception) {
                files.onError(source, e)
                result.copy(failed = result.failed + 1)
            }
        }
        return result
    }

    /** Kopiert eine einzelne Datei und liefert die neue. Bei einem Fehler bleibt keine halbe Kopie zurück. */
    fun <U> copy(source: U, name: String, files: CopyFiles<U>): U {
        // Erst die Quelle öffnen: Ist sie nicht lesbar, entsteht gar keine Zieldatei.
        return files.openSource(source).use { input ->
            val target = files.createTarget(name)
            try {
                val copied = files.openTarget(target).use { input.copyTo(it) }
                if (copied == 0L) throw IOException("Quelldatei ist leer")
            } catch (e: Exception) {
                try {
                    files.deleteTarget(target)
                } catch (deleteError: Exception) {
                    e.addSuppressed(deleteError)
                }
                throw e
            }
            target
        }
    }
}
