package io.github.nevslie.easypub.ui.library

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.nevslie.easypub.AppContainer
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.data.db.BookEntity
import io.github.nevslie.easypub.data.db.LibraryEntity
import io.github.nevslie.easypub.data.library.BookImporter
import io.github.nevslie.easypub.data.library.BookTrash
import io.github.nevslie.easypub.data.library.ImportResult
import io.github.nevslie.easypub.data.library.LibraryRepository.WriteAccessResult
import io.github.nevslie.easypub.domain.BookSearch
import io.github.nevslie.easypub.ui.util.appContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoading: Boolean = true,
    val library: LibraryEntity? = null,
    val hasAccess: Boolean = true,
    val isScanning: Boolean = false,
    val isImporting: Boolean = false,
    /** Alle Bücher der Library, unabhängig von der Suche. */
    val totalBookCount: Int = 0,
    /** Bücher passend zur aktuellen Suche. */
    val books: List<BookEntity> = emptyList(),
    /** Bücher, die gerade geöffnet oder gelöscht werden. */
    val busyBookIds: Set<Long> = emptySet(),
)

sealed interface LibraryEvent {
    data class OpenReader(val bookId: Long) : LibraryEvent
    data class ShowMessage(val message: Int) : LibraryEvent
    data class ShowImportResult(val result: ImportResult) : LibraryEvent

    /** Ein Buch liegt jetzt im Papierkorb, das lässt sich rückgängig machen. */
    data class BookTrashed(val bookId: Long, val title: String) : LibraryEvent

    /** Vor dem Import oder Löschen muss der Ordner erneut ausgewählt werden, weil das Schreibrecht fehlt. */
    data object AskForWriteAccess : LibraryEvent
    data object ChooseImportFiles : LibraryEvent
}

class LibraryViewModel(
    private val container: AppContainer,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val libraryId: Long = checkNotNull(savedStateHandle[ARG_LIBRARY_ID])

    private val repository = container.libraryRepository

    private val importer = container.bookImporter

    private val trash = container.bookTrash

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val openingBookId = MutableStateFlow<Long?>(null)

    private val trashingBookIds = MutableStateFlow<Set<Long>>(emptySet())

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.observeLibrary(libraryId),
        repository.observeBooks(libraryId),
        // combine() nimmt höchstens fünf Flows, daher hier zusammengefasst.
        combine(repository.scanningLibraryIds, importer.importingLibraryIds) { scanning, importing ->
            (libraryId in scanning) to (libraryId in importing)
        },
        _query,
        combine(openingBookId, trashingBookIds) { opening, trashing -> trashing + listOfNotNull(opening) },
    ) { library, books, (isScanning, isImporting), query, busyBookIds ->
        LibraryUiState(
            isLoading = false,
            library = library,
            hasAccess = library != null && repository.hasAccess(library),
            isScanning = isScanning,
            isImporting = isImporting,
            totalBookCount = books.size,
            books = BookSearch.filter(books, query) { listOf(it.title, it.author) },
            busyBookIds = busyBookIds,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    val trashCount: StateFlow<Int> = trash.observe(libraryId)
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Titel ausgewählter Bücher, die es hier schon gibt. Leer, solange nichts zu fragen ist. */
    val duplicateTitles: StateFlow<List<String>> = importer.pendingImports
        .map { pending -> pending[libraryId]?.duplicates.orEmpty().map { it.title } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChange(query: String) {
        _query.value = query
    }

    fun refresh() {
        container.appScope.launch {
            repository.scan(libraryId).onFailure { _events.send(LibraryEvent.ShowMessage(R.string.message_scan_failed)) }
        }
    }

    /** Ordnet der Library einen neu gewählten Ordner zu, z. B. nachdem der Zugriff verloren ging. */
    fun relink(treeUri: Uri) {
        viewModelScope.launch {
            try {
                repository.relinkLibrary(libraryId, treeUri)
            } catch (e: SecurityException) {
                _events.send(LibraryEvent.ShowMessage(R.string.message_folder_access_failed))
                return@launch
            }
            refresh()
        }
    }

    fun startImport() {
        val library = uiState.value.library ?: return
        savedStateHandle[KEY_TRASH_AFTER_ACCESS] = null
        _events.trySend(
            if (repository.canWrite(library)) LibraryEvent.ChooseImportFiles else LibraryEvent.AskForWriteAccess
        )
    }

    /** Nach der erneuten Ordnerauswahl geht es direkt mit dem Löschen oder der Dateiauswahl weiter. */
    fun grantWriteAccess(treeUri: Uri) {
        viewModelScope.launch {
            val result = try {
                repository.requestWriteAccess(libraryId, treeUri)
            } catch (e: SecurityException) {
                _events.send(LibraryEvent.ShowMessage(R.string.message_folder_access_failed))
                return@launch
            }
            when (result) {
                WriteAccessResult.GRANTED -> {
                    val bookId = savedStateHandle.remove<Long>(KEY_TRASH_AFTER_ACCESS)
                    if (bookId != null) trashBook(bookId) else _events.send(LibraryEvent.ChooseImportFiles)
                }
                WriteAccessResult.READ_ONLY -> _events.send(LibraryEvent.ShowMessage(R.string.message_folder_read_only))
                WriteAccessResult.OTHER_FOLDER -> _events.send(LibraryEvent.ShowMessage(R.string.message_other_folder))
            }
        }
    }

    /** Verschiebt ein Buch in den Papierkorb der Library. */
    fun trashBook(bookId: Long) {
        if (bookId in trashingBookIds.value) return
        trashingBookIds.update { it + bookId }
        // appScope: Soll zu Ende laufen, auch wenn man die Library verlässt.
        container.appScope.launch {
            try {
                val title = repository.getBook(bookId)?.title ?: return@launch
                trash.moveToTrash(bookId)
                    .onSuccess { _events.send(LibraryEvent.BookTrashed(bookId, title)) }
                    .onFailure { error ->
                        if (error is BookTrash.NoWriteAccessException) {
                            savedStateHandle[KEY_TRASH_AFTER_ACCESS] = bookId
                            _events.send(LibraryEvent.AskForWriteAccess)
                        } else {
                            _events.send(LibraryEvent.ShowMessage(R.string.message_book_trash_failed))
                        }
                    }
            } finally {
                trashingBookIds.update { it - bookId }
            }
        }
    }

    fun undoTrash(bookId: Long) {
        container.appScope.launch {
            trash.restore(bookId).onFailure { _events.send(LibraryEvent.ShowMessage(R.string.trash_restore_failed)) }
        }
    }

    fun importBooks(sources: List<Uri>) {
        if (sources.isEmpty()) return
        runImport { importer.import(libraryId, sources) }
    }

    fun resumeImport(includeDuplicates: Boolean) {
        runImport { importer.resume(libraryId, includeDuplicates) }
    }

    private fun runImport(import: suspend () -> BookImporter.Outcome) {
        // appScope: Der Import soll weiterlaufen, wenn man die Library verlässt.
        container.appScope.launch {
            when (val outcome = import()) {
                BookImporter.Outcome.NoWriteAccess -> _events.send(LibraryEvent.AskForWriteAccess)
                BookImporter.Outcome.NeedsConfirmation -> Unit
                is BookImporter.Outcome.Done -> {
                    // Leer, wenn alle ausgewählten Bücher übersprungen wurden.
                    if (outcome.result.parts.isNotEmpty()) _events.send(LibraryEvent.ShowImportResult(outcome.result))
                    if (!outcome.scanSucceeded) _events.send(LibraryEvent.ShowMessage(R.string.message_scan_failed))
                }
            }
        }
    }

    fun openBook(book: BookEntity) {
        if (openingBookId.value != null) return
        openingBookId.value = book.id
        viewModelScope.launch {
            try {
                // Frisch aus der Datenbank laden, damit die zuletzt gespeicherte Lesestelle genutzt wird.
                val current = repository.getBook(book.id) ?: book
                val settings = container.settingsRepository.currentReaderSettings()
                container.readerSessions.open(current, settings)
                    .onSuccess { _events.send(LibraryEvent.OpenReader(book.id)) }
                    .onFailure { _events.send(LibraryEvent.ShowMessage(R.string.message_book_open_failed)) }
            } finally {
                openingBookId.value = null
            }
        }
    }

    companion object {
        const val ARG_LIBRARY_ID = "libraryId"

        /** Buch, das nach dem Erteilen des Schreibrechts gelöscht werden soll. Ohne Wert geht es um den Import. */
        private const val KEY_TRASH_AFTER_ACCESS = "trashAfterAccess"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(appContainer(), createSavedStateHandle()) }
        }
    }
}
