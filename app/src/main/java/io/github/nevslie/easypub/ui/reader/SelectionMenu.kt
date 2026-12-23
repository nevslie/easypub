package io.github.nevslie.easypub.ui.reader

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import androidx.annotation.StringRes
import io.github.nevslie.easypub.R

/** Einträge im Auswahlmenü. Die Reihenfolge hier ist auch die Reihenfolge im Menü. */
enum class SelectionAction(@param:StringRes val label: Int) {
    EASY_ADD(R.string.selection_easyadd),
    WIKIPEDIA(R.string.selection_wikipedia),
    TRANSLATE(R.string.selection_translate),
    SEARCH(R.string.selection_search),
    COPY(R.string.selection_copy),
    SHARE(R.string.selection_share),
}

/**
 * Ersetzt das Standardmenü von Android, das beim Markieren von Text im Buch erscheint.
 *
 * Einträge, für die [isAvailable] falsch liefert, fehlen im Menü.
 *
 * [onAction] ist dafür zuständig, das Menü über [ActionMode.finish] zu schließen. Das passiert
 * bewusst nicht hier: Der markierte Text wird asynchron aus der WebView gelesen, und mit dem
 * Schließen kann die Markierung schon weg sein.
 */
class SelectionMenuCallback(
    private val isAvailable: (SelectionAction) -> Boolean,
    private val onAction: (SelectionAction, ActionMode) -> Unit,
) : ActionMode.Callback {

    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        SelectionAction.entries.filter(isAvailable).forEach { action ->
            menu.add(Menu.NONE, action.ordinal, action.ordinal, action.label)
        }
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        val action = SelectionAction.entries.getOrNull(item.itemId) ?: return false
        onAction(action, mode)
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit
}
