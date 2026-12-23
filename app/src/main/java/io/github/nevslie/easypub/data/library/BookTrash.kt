package io.github.nevslie.easypub.data.library

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import io.github.nevslie.easypub.data.db.BookDao
import io.github.nevslie.easypub.data.db.BookEntity
import io.github.nevslie.easypub.data.db.LibraryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Papierkorb einer Library. Gelöschte Bücher wandern in den Unterordner [FOLDER], den der Scan wie
 * alle versteckten Ordner überspringt. Der Eintrag in der Datenbank bleibt bestehen, damit nach dem
 * Wiederherstellen auch der Lesefortschritt wieder da ist.
 *
 * Android selbst hat für solche Dateien keinen Papierkorb, den Apps nutzen könnten.
 */
class BookTrash(
    private val contentResolver: ContentResolver,
    private val bookDao: BookDao,
    private val repository: LibraryRepository,
) {

    class NoWriteAccessException : Exception("Kein Schreibrecht für den Library-Ordner")

    fun observe(libraryId: Long): Flow<List<BookEntity>> = bookDao.observeTrash(libraryId)

    suspend fun moveToTrash(bookId: Long): Result<Unit> = change(bookId) { library, book ->
        if (book.trashedAt != null) return@change
        val folder = DocumentFolder(contentResolver, Uri.parse(library.treeUri)).subfolder(FOLDER)
        // Auch Einträge ohne Datei belegen in der Datenbank noch ihren Pfad.
        val reserved = bookDao.getTrash(library.id).map { fileName(it.relativePath) }
        val target = BookMover.move(Uri.parse(book.documentUri), fileName(book.relativePath), folder, reserved)
        bookDao.updateLocation(
            id = book.id,
            documentUri = target.toString(),
            relativePath = EpubFiles.childPath(FOLDER, folder.nameOf(target)),
            trashedAt = System.currentTimeMillis(),
            trashedFrom = book.relativePath,
        )
    }

    /** Legt das Buch zurück an seinen alten Platz. Fehlt der Ordner inzwischen, wird er neu angelegt. */
    suspend fun restore(bookId: Long): Result<Unit> = change(bookId) { library, book ->
        if (book.trashedAt == null) return@change
        val oldPath = book.trashedFrom ?: fileName(book.relativePath)
        val parentPath = oldPath.substringBeforeLast('/', missingDelimiterValue = "")
        val root = DocumentFolder(contentResolver, Uri.parse(library.treeUri))
        val folder = parentPath.split('/').filter { it.isNotEmpty() }.fold(root) { dir, name -> dir.subfolder(name) }
        val reserved = bookDao.getByLibrary(library.id)
            .filter { it.relativePath.substringBeforeLast('/', missingDelimiterValue = "") == parentPath }
            .map { fileName(it.relativePath) }
        val target = BookMover.move(Uri.parse(book.documentUri), fileName(oldPath), folder, reserved)
        bookDao.updateLocation(
            id = book.id,
            documentUri = target.toString(),
            relativePath = EpubFiles.childPath(parentPath, folder.nameOf(target)),
            trashedAt = null,
            trashedFrom = null,
        )
    }

    /** Löscht ein Buch aus dem Papierkorb. Das lässt sich nicht rückgängig machen. */
    suspend fun deleteForever(bookId: Long): Result<Unit> = change(bookId) { library, book ->
        // Bücher außerhalb des Papierkorbs werden hier nie gelöscht.
        if (book.trashedAt == null) return@change
        val folder = DocumentFolder(contentResolver, Uri.parse(library.treeUri))
        val uri = Uri.parse(book.documentUri)
        try {
            folder.deleteSource(uri)
        } catch (e: Exception) {
            // Ist die Datei schon weg, muss nur noch der Eintrag entfernt werden.
            if (BookMover.isReadable(uri, folder)) throw e
        }
        book.coverPath?.let { File(it).delete() }
        bookDao.delete(listOf(book.id))
    }

    /** Leert den Papierkorb und meldet, ob alle Bücher gelöscht wurden. Fremde Dateien im Ordner bleiben liegen. */
    suspend fun empty(libraryId: Long): Boolean =
        bookDao.getTrash(libraryId).map { deleteForever(it.id) }.all { it.isSuccess }

    /**
     * Führt [block] aus, ohne dass ein Scan dazwischenkommt. Er sähe sonst eine verschobene Datei als
     * neu oder gelöscht an. Nicht abbrechbar, damit Datei und Datenbank zusammenpassen.
     */
    private suspend fun change(
        bookId: Long,
        block: suspend (LibraryEntity, BookEntity) -> Unit,
    ): Result<Unit> = withContext(NonCancellable + Dispatchers.IO) {
        try {
            repository.withoutScan {
                val book = bookDao.get(bookId) ?: return@withoutScan
                val library = repository.observeLibrary(book.libraryId).first() ?: return@withoutScan
                if (!repository.canWrite(library)) throw NoWriteAccessException()
                block(library, book)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Änderung am Papierkorb fehlgeschlagen", e)
            Result.failure(e)
        }
    }

    private fun fileName(relativePath: String) = relativePath.substringAfterLast('/')

    companion object {
        /** Derselbe Name wie bei Obsidian, damit eine Library in einem Vault nicht zwei Papierkörbe bekommt. */
        const val FOLDER = ".trash"
        private const val TAG = "BookTrash"
    }
}
