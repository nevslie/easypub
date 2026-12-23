package io.github.nevslie.easypub.data.library

/** Dateizugriffe beim Verschieben. */
interface MoveFiles<U> : CopyFiles<U> {
    fun deleteSource(source: U)
}

/**
 * Verschiebt eine Datei durch Kopieren und Löschen. Das direkte Verschieben unterstützt nicht jeder
 * Anbieter, und bei gleichem Namen im Ziel schlägt es fehl. Zu jedem Zeitpunkt gibt es mindestens
 * eine vollständige Fassung der Datei.
 */
object BookMover {

    /**
     * @param reservedNames Namen, die im Ziel zusätzlich als vergeben gelten
     * @return die neue Datei
     */
    fun <U> move(source: U, name: String, files: MoveFiles<U>, reservedNames: Collection<String> = emptyList()): U {
        val freeName = ImportNames.resolveConflict(name, files.existingNames() + reservedNames)
        val target = BookCopier.copy(source, freeName, files)
        try {
            files.deleteSource(source)
        } catch (e: Exception) {
            // Die Kopie nur verwerfen, wenn das Original sicher noch da ist.
            if (!isReadable(source, files)) return target
            files.deleteTarget(target)
            throw e
        }
        return target
    }

    fun <U> isReadable(source: U, files: CopyFiles<U>): Boolean =
        try {
            files.openSource(source).use { it.read() != -1 }
        } catch (e: Exception) {
            false
        }
}
