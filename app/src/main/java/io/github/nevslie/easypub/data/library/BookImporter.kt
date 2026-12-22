package io.github.nevslie.easypub.data.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import io.github.nevslie.easypub.data.db.LibraryEntity
import io.github.nevslie.easypub.domain.BookKey
import io.github.nevslie.easypub.domain.DuplicateBooks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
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
    private val metadataReader: BookMetadataReader,
) {

    sealed interface Outcome {
        data class Done(val result: ImportResult, val scanSucceeded: Boolean) : Outcome
        data object NoWriteAccess : Outcome

        /** Noch nichts kopiert: Erst muss die Rückfrage in [pendingImports] beantwortet werden. */
        data object NeedsConfirmation : Outcome
    }

    /** Ein Import, der auf die Rückfrage zu doppelten Büchern wartet. */
    data class PendingImport(
        val sources: List<Uri>,
        val duplicates: List<Duplicate>,
    )

    data class Duplicate(val source: Uri, val title: String)

    // Nacheinander importieren, damit zwei Importe nicht denselben freien Namen wählen.
    private val importMutex = Mutex()

    private val _importingLibraryIds = MutableStateFlow<Set<Long>>(emptySet())

    /** IDs der Libraries, in die gerade importiert wird. */
    val importingLibraryIds: StateFlow<Set<Long>> = _importingLibraryIds.asStateFlow()

    private val _pendingImports = MutableStateFlow<Map<Long, PendingImport>>(emptyMap())

    /**
     * Offene Rückfragen je Library. Sie liegen hier statt im ViewModel, damit ein Import nicht
     * verloren geht, wenn man die Library während der Prüfung verlässt.
     */
    val pendingImports: StateFlow<Map<Long, PendingImport>> = _pendingImports.asStateFlow()

    /** Importiert [sources]. Sind Bücher dabei, die es in der Library schon gibt, wird erst nachgefragt. */
    suspend fun import(libraryId: Long, sources: List<Uri>): Outcome {
        val distinct = sources.distinct()
        val duplicates = whileImporting(libraryId) { findDuplicates(libraryId, distinct) }
        if (duplicates.isEmpty()) return copy(libraryId, distinct)

        _pendingImports.update { it + (libraryId to PendingImport(distinct, duplicates)) }
        return Outcome.NeedsConfirmation
    }

    /** Setzt den wartenden Import fort, mit oder ohne die doppelten Bücher. */
    suspend fun resume(libraryId: Long, includeDuplicates: Boolean): Outcome {
        val pending = _pendingImports.getAndUpdate { it - libraryId }[libraryId]
            ?: return Outcome.Done(ImportResult(), scanSucceeded = true)
        val skipped = if (includeDuplicates) emptySet() else pending.duplicates.mapTo(HashSet()) { it.source }
        val sources = pending.sources.filter { it !in skipped }
        if (sources.isEmpty()) return Outcome.Done(ImportResult(), scanSucceeded = true)
        return copy(libraryId, sources)
    }

    private suspend fun findDuplicates(libraryId: Long, sources: List<Uri>): List<Duplicate> =
        withContext(Dispatchers.IO) {
            val candidates = sources.mapNotNull { source ->
                try {
                    val info = describe(source)
                    val name = info.name.orEmpty()
                    if (!EpubFiles.isEpub(name, info.mimeType)) return@mapNotNull null
                    val metadata = metadataReader.read(source, name, withCover = false)
                    source to BookKey(metadata.title, metadata.author, metadata.identifier)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Nicht lesbare Dateien meldet gleich das Kopieren als Fehler.
                    null
                }
            }
            val existing = repository.observeBooks(libraryId).first()
                .map { BookKey(it.title, it.author, it.identifier) }
            DuplicateBooks.find(candidates, existing).map { (source, key) -> Duplicate(source, key.title) }
        }

    private suspend fun copy(libraryId: Long, sources: List<Uri>): Outcome {
        val library = repository.observeLibrary(libraryId).first()
        if (library == null || !repository.canWrite(library)) return Outcome.NoWriteAccess

        return whileImporting(libraryId) {
            val result = importMutex.withLock {
                withContext(Dispatchers.IO) { BookCopier.copyAll(sources, DocumentFiles(library)) }
            }
            // Auch nach Fehlern einlesen: Ein paralleler Scan könnte eine halbe Datei erfasst haben.
            Outcome.Done(result, scanSucceeded = repository.scan(libraryId).isSuccess)
        }
    }

    private suspend fun <T> whileImporting(libraryId: Long, block: suspend () -> T): T {
        _importingLibraryIds.update { it + libraryId }
        return try {
            block()
        } finally {
            _importingLibraryIds.update { it - libraryId }
        }
    }

    private fun describe(source: Uri): ImportFiles.Source {
        val name = contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        return ImportFiles.Source(name, contentResolver.getType(source))
    }

    private inner class DocumentFiles(library: LibraryEntity) : ImportFiles<Uri> {

        private val treeUri = Uri.parse(library.treeUri)
        private val folderId = DocumentsContract.getTreeDocumentId(treeUri)

        override fun describe(source: Uri): ImportFiles.Source = this@BookImporter.describe(source)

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
