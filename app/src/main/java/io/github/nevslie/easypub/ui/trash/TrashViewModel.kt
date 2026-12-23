package io.github.nevslie.easypub.ui.trash

import androidx.annotation.StringRes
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
import io.github.nevslie.easypub.ui.util.appContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrashUiState(
    val isLoading: Boolean = true,
    val books: List<BookEntity> = emptyList(),
    /** Während einer Änderung sind die Buttons gesperrt. */
    val isBusy: Boolean = false,
)

class TrashViewModel(
    private val container: AppContainer,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val libraryId: Long = checkNotNull(savedStateHandle[ARG_LIBRARY_ID])

    private val trash = container.bookTrash

    private val isBusy = MutableStateFlow(false)

    private val _messages = Channel<Int>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    val uiState: StateFlow<TrashUiState> = combine(trash.observe(libraryId), isBusy) { books, busy ->
        TrashUiState(isLoading = false, books = books, isBusy = busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrashUiState())

    fun restore(book: BookEntity) = change(R.string.trash_restore_failed) { trash.restore(book.id).isSuccess }

    fun deleteForever(book: BookEntity) =
        change(R.string.trash_delete_failed) { trash.deleteForever(book.id).isSuccess }

    fun empty() = change(R.string.trash_delete_failed) { trash.empty(libraryId) }

    private fun change(@StringRes errorMessage: Int, block: suspend () -> Boolean) {
        if (!isBusy.compareAndSet(expect = false, update = true)) return
        // appScope: Soll zu Ende laufen, auch wenn man die Ansicht verlässt.
        container.appScope.launch {
            try {
                if (!block()) _messages.send(errorMessage)
            } finally {
                isBusy.value = false
            }
        }
    }

    companion object {
        const val ARG_LIBRARY_ID = "libraryId"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { TrashViewModel(appContainer(), createSavedStateHandle()) }
        }
    }
}
