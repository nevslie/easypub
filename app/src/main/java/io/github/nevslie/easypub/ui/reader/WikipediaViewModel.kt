package io.github.nevslie.easypub.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.nevslie.easypub.data.wikipedia.WikipediaRepository
import io.github.nevslie.easypub.data.wikipedia.WikipediaResult
import io.github.nevslie.easypub.ui.util.appContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [result] ist null, solange geladen wird. Das [image] kommt nach dem Text. */
class WikipediaPanelState(
    val term: String,
    val result: WikipediaResult? = null,
    val image: ByteArray? = null,
)

class WikipediaViewModel(private val repository: WikipediaRepository) : ViewModel() {

    private val _state = MutableStateFlow<WikipediaPanelState?>(null)

    /** Null, wenn das Panel geschlossen ist. */
    val state: StateFlow<WikipediaPanelState?> = _state.asStateFlow()

    private var job: Job? = null
    private var retryRequest: () -> Unit = {}

    fun lookUp(selection: String) = load(selection) { repository.lookUp(selection) }

    fun open(title: String) = load(title) { repository.open(title) }

    fun retry() = retryRequest()

    fun close() {
        job?.cancel()
        _state.value = null
    }

    private fun load(term: String, request: suspend () -> WikipediaResult) {
        job?.cancel()
        retryRequest = { load(term, request) }
        _state.value = WikipediaPanelState(term)
        job = viewModelScope.launch {
            val result = request()
            _state.value = WikipediaPanelState(term, result)

            val imageUrl = (result as? WikipediaResult.Article)?.imageUrl ?: return@launch
            val image = repository.loadImage(imageUrl) ?: return@launch
            _state.value = WikipediaPanelState(term, result, image)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { WikipediaViewModel(appContainer().wikipediaRepository) }
        }
    }
}
