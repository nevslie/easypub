package io.github.nevslie.easypub.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.nevslie.easypub.data.db.BookEntity
import io.github.nevslie.easypub.data.library.BookDetails
import io.github.nevslie.easypub.data.library.BookDetailsReader
import io.github.nevslie.easypub.ui.util.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [details] kommen aus der Datei und sind null, solange geladen wird oder wenn das nicht geklappt hat. */
data class BookPropertiesState(
    val book: BookEntity,
    val isLoading: Boolean = true,
    val details: BookDetails? = null,
)

class BookPropertiesViewModel(private val reader: BookDetailsReader) : ViewModel() {

    private val _state = MutableStateFlow<BookPropertiesState?>(null)

    /** Null, wenn das Panel geschlossen ist. */
    val state: StateFlow<BookPropertiesState?> = _state.asStateFlow()

    private var job: Job? = null

    fun open(book: BookEntity) {
        job?.cancel()
        _state.value = BookPropertiesState(book)
        job = viewModelScope.launch {
            val details = reader.read(Uri.parse(book.documentUri)).getOrNull()
            _state.value = BookPropertiesState(book, isLoading = false, details = details)
        }
    }

    fun close() {
        job?.cancel()
        _state.value = null
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { BookPropertiesViewModel(appContainer().bookDetailsReader) }
        }
    }
}
