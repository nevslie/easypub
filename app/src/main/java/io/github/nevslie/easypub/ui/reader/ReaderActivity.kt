package io.github.nevslie.easypub.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.ActionMode
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.core.view.descendants
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import io.github.nevslie.easypub.appContainer
import io.github.nevslie.easypub.data.readium.ReaderSession
import io.github.nevslie.easypub.data.settings.ReaderSettings
import kotlinx.coroutines.launch
import org.readium.r2.navigator.Selection
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment

/**
 * Zeigt ein Buch an. Der Buchinhalt selbst wird vom Readium-Navigator dargestellt
 * (ein Fragment mit WebView), die Leiste darüber ist Compose.
 *
 * Das Buch wird vorher von der Library-Ansicht geöffnet und hier über die
 * [io.github.nevslie.easypub.data.readium.ReaderSessions] abgeholt.
 */
class ReaderActivity : FragmentActivity() {

    private val bookId: Long by lazy { intent.getLongExtra(EXTRA_BOOK_ID, -1L) }

    private val session: ReaderSession? by lazy { appContainer.readerSessions.get(bookId) }

    private val viewModel: ReaderViewModel by viewModels {
        ReaderViewModel.factory(bookId, session?.initialSettings ?: ReaderSettings())
    }

    /** Läuft, solange im Buch Text markiert ist. */
    private var selectionMode by mutableStateOf<SelectionActionMode?>(null)

    private val wikipediaViewModel: WikipediaViewModel by viewModels { WikipediaViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        val session = session

        // Die FragmentFactory muss vor super.onCreate() gesetzt werden, weil Android dort
        // ein bestehendes Navigator-Fragment wiederherstellt (z. B. nach einer Konfigurationsänderung).
        supportFragmentManager.fragmentFactory = session
            ?.let {
                EpubNavigatorFactory(it.publication).createFragmentFactory(
                    initialLocator = it.initialLocator,
                    initialPreferences = it.initialSettings.toEpubPreferences(),
                    configuration = EpubNavigatorFragment.Configuration {
                        selectionActionModeCallback = SelectionCallback
                        // Seitliches Wischen löst zu leicht aus, dafür gibt es Buttons in der Leiste.
                        disablePageTurnsWhileScrolling = true
                    },
                )
            }
            // Das Buch ist nicht mehr geöffnet (z. B. weil Android die App beendet hatte).
            // Die Dummy-Factory verhindert einen Absturz beim Wiederherstellen, danach wird beendet.
            ?: EpubNavigatorFragment.createDummyFactory()

        // Rekursiv, weil die WebViews in den Unter-Fragmenten des Navigators liegen.
        supportFragmentManager.registerFragmentLifecycleCallbacks(BlockBookNetworkAccess, true)

        super.onCreate(savedInstanceState)

        if (session == null) {
            finish()
            return
        }

        enableEdgeToEdge()
        setContent {
            ReaderScreen(
                title = session.book.title,
                publication = session.publication,
                viewModel = viewModel,
                wikipediaViewModel = wikipediaViewModel,
                selectionActions = selectionMode?.actions,
                onSelectionAction = { action -> selectionMode?.let { onSelectionAction(action, it) } },
                onBack = ::finish,
            )
        }
    }

    /**
     * Android fragt hier, bevor es sein schwebendes Menü für markierten Text zeigt. Stattdessen
     * erscheint das eigene Menü im [ReaderScreen]. Markieren lässt sich in diesem Fenster nur der
     * Buchtext, das Wikipedia-Panel hat ein eigenes.
     */
    override fun onWindowStartingActionMode(callback: ActionMode.Callback, type: Int): ActionMode? {
        if (type != ActionMode.TYPE_FLOATING) return super.onWindowStartingActionMode(callback, type)

        val mode = SelectionActionMode(
            context = this,
            anchor = window.decorView,
            callback = callback,
            actions = SelectionAction.entries.filter { it != SelectionAction.EASY_ADD || isEasyAddInstalled() },
            // Eine neue Markierung kann beginnen, bevor die alte beendet ist.
            onFinished = { if (selectionMode === it) selectionMode = null },
        )
        mode.type = type
        callback.onCreateActionMode(mode, mode.menu)
        selectionMode = mode
        return mode
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        // Vor super, weil der Text danach für die neue Breite neu umbrochen wird.
        if (session != null) viewModel.onBeforeRelayout()
        super.onConfigurationChanged(newConfig)
    }

    override fun onPause() {
        super.onPause()
        if (session != null) viewModel.saveNow()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) appContainer.readerSessions.close(bookId)
    }

    private fun onSelectionAction(action: SelectionAction, mode: ActionMode) {
        val navigator = supportFragmentManager.fragments
            .filterIsInstance<EpubNavigatorFragment>()
            .firstOrNull() ?: return

        lifecycleScope.launch {
            // Erst lesen, dann schließen: Mit dem Menü verschwindet auch die Markierung.
            val selection = navigator.currentSelection()
            mode.finish()
            navigator.clearSelection()

            val text = selection?.locator?.text?.highlight?.trim()
            if (!text.isNullOrEmpty()) handleSelection(action, text, selection)
        }
    }

    private fun handleSelection(action: SelectionAction, text: String, selection: Selection) {
        when (action) {
            SelectionAction.EASY_ADD ->
                session?.let { sendToEasyAdd(it.quote(text, selection.locator)) }
            SelectionAction.WIKIPEDIA -> wikipediaViewModel.lookUp(text)
            SelectionAction.TRANSLATE -> translateText(text)
            SelectionAction.SEARCH -> searchText(text)
            SelectionAction.COPY ->
                getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(null, text))
            SelectionAction.SHARE ->
                session?.let { startActivity(it.quote(text, selection.locator).toShareIntent()) }
        }
    }

    /**
     * Die INTERNET-Berechtigung ist nur für Wikipedia da. Ohne diese Sperre könnten damit auch
     * Bücher Inhalte aus dem Netz nachladen und so zum Beispiel das Lesen nachverfolgen.
     */
    private object BlockBookNetworkAccess : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, state: Bundle?) {
            (sequenceOf(v) + ((v as? ViewGroup)?.descendants ?: emptySequence()))
                .filterIsInstance<WebView>()
                .forEach { it.settings.blockNetworkLoads = true }
        }
    }

    companion object {
        private const val EXTRA_BOOK_ID = "bookId"

        fun intent(context: Context, bookId: Long): Intent =
            Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId)
    }
}
