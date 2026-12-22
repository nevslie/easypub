package io.github.nevslie.easypub.data.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import io.github.nevslie.easypub.data.db.LibraryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Kopiert ausgewählte EPUBs in den Hauptordner einer Library und liest sie danach ein.
 * Die Originaldateien bleiben unangetastet.
 */
class BookImporter(
    private val contentResolver: ContentResolver,
    private val repository: LibraryRepository,
) {

    sealed interface Outcome {
        data class Done(val result: ImportResult, val scanSucceeded: Boolean) : Outcome
        data object NoWriteAccess : Outcome
    }

    // Nacheinander importieren, damit zwei Importe nicht denselben freien Namen wählen.
    private val importMutex = Mutex()

    private val _importingLibraryIds = MutableStateFlow<Set<Long>>(emptySet())

    /** IDs der Libraries, in die gerade importiert wird. */
    val importingLibraryIds: StateFlow<Set<Long>> = _importingLibraryIds.asStateFlow()

    suspend fun import(libraryId: Long, sources: List<Uri>): Outcome {
        val library = repository.observeLibrary(libraryId).first()
        if (library == null || !repository.canWrite(library)) return Outcome.NoWriteAccess

        _importingLibraryIds.update { it + libraryId }
        return try {
            val result = importMutex.withLock {
                withContext(Dispatchers.IO) {
                    BookCopier.copyAll(sources.distinct(), DocumentFiles(library))
                }
            }
            // Auch nach Fehlern einlesen: Ein paralleler Scan könnte eine halbe Datei erfasst haben.
            Outcome.Done(result, scanSucceeded = repository.scan(libraryId).isSuccess)
        } finally {
            _importingLibraryIds.update { it - libraryId }
        }
    }

    private inner class DocumentFiles(library: LibraryEntity) : ImportFiles<Uri> {

        private val treeUri = Uri.parse(library.treeUri)
        private val folderId = DocumentsContract.getTreeDocumentId(treeUri)

        override fun describe(source: Uri): ImportFiles.Source {
            val name = contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            return ImportFiles.Source(name, contentResolver.getType(source))
        }

        override fun openSource(source: Uri): InputStream =
            contentResolver.openInputStream(source) ?: throw IOException("Quelldatei nicht lesbar")

        override fun existingNames(): List<String> {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId)
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val cursor = contentResolver.query(children, columns, null, null, null)
                ?: throw IOException("Library-Ordner nicht lesbar")
            return cursor.use {
                buildList { while (it.moveToNext()) it.getString(0)?.let(::add) }
            }
        }

        override fun createTarget(name: String): Uri {
            val folder = DocumentsContract.buildDocumentUriUsingTree(treeUri, folderId)
            return DocumentsContract.createDocument(contentResolver, folder, EpubFiles.EPUB_MIME_TYPE, name)
                ?: throw IOException("Zieldatei konnte nicht angelegt werden")
        }

        override fun openTarget(target: Uri): OutputStream =
            contentResolver.openOutputStream(target) ?: throw IOException("Zieldatei nicht beschreibbar")

        override fun deleteTarget(target: Uri) {
            if (!DocumentsContract.deleteDocument(contentResolver, target)) {
                throw IOException("Angefangene Zieldatei konnte nicht gelöscht werden")
            }
        }

        override fun onError(source: Uri, error: Exception) {
            Log.w(TAG, "Import fehlgeschlagen", error)
        }
    }

    private companion object {
        const val TAG = "BookImporter"
    }
}
