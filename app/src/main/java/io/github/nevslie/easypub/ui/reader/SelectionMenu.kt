package io.github.nevslie.easypub.ui.reader

import android.content.Context
import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import android.widget.PopupMenu
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nevslie.easypub.R
import org.readium.r2.navigator.util.BaseActionModeCallback

/** Einträge im Auswahlmenü. Die Reihenfolge hier ist auch die Reihenfolge im Menü. */
enum class SelectionAction(@param:StringRes val label: Int, val icon: ImageVector) {
    EASY_ADD(R.string.selection_easyadd, Icons.AutoMirrored.Outlined.NoteAdd),
    WIKIPEDIA(R.string.selection_wikipedia, Icons.AutoMirrored.Outlined.MenuBook),
    TRANSLATE(R.string.selection_translate, Icons.Outlined.Translate),
    SEARCH(R.string.selection_search, Icons.Outlined.Search),
    COPY(R.string.selection_copy, Icons.Outlined.ContentCopy),
    SHARE(R.string.selection_share, Icons.Outlined.Share),
}

private const val ACTIONS_PER_ROW = 3

/**
 * Menü für markierten Text, fest am oberen Rand. Das Standardmenü von Android versteckt alles,
 * was nicht in eine Zeile passt, hier sind immer alle [actions] zu sehen.
 */
@Composable
fun SelectionMenu(actions: List<SelectionAction>, onAction: (SelectionAction) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        Column(Modifier.padding(4.dp)) {
            actions.chunked(ACTIONS_PER_ROW).forEach { row ->
                Row {
                    row.forEach { action -> SelectionMenuItem(action, { onAction(action) }, Modifier.weight(1f)) }
                    // Hält die Spalten auch in einer nicht vollen Reihe gleich breit.
                    repeat(ACTIONS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SelectionMenuItem(action: SelectionAction, onClick: () -> Unit, modifier: Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(action.label),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Ersetzt die Einträge der WebView. Das Menü selbst zeichnet [SelectionMenu]. */
object SelectionCallback : BaseActionModeCallback() {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean = true
}

/**
 * Steht für eine laufende Markierung, ohne selbst etwas anzuzeigen. Die WebView beendet sie über
 * [finish], sobald die Markierung weg ist.
 */
class SelectionActionMode(
    private val context: Context,
    anchor: View,
    private val callback: Callback,
    val actions: List<SelectionAction>,
    private val onFinished: (SelectionActionMode) -> Unit,
) : ActionMode() {

    // Android verlangt ein Menü, auch wenn es hier leer bleibt.
    private val emptyMenu: Menu = PopupMenu(context, anchor).menu
    private var finished = false

    override fun finish() {
        // Der Reader und die WebView beenden dieselbe Markierung unter Umständen beide.
        if (finished) return
        finished = true
        onFinished(this)
        callback.onDestroyActionMode(this)
    }

    override fun getMenu(): Menu = emptyMenu
    override fun getMenuInflater(): MenuInflater = MenuInflater(context)
    override fun invalidate() = Unit
    override fun setTitle(title: CharSequence?) = Unit
    override fun setTitle(resId: Int) = Unit
    override fun getTitle(): CharSequence? = null
    override fun setSubtitle(subtitle: CharSequence?) = Unit
    override fun setSubtitle(resId: Int) = Unit
    override fun getSubtitle(): CharSequence? = null
    override fun setCustomView(view: View?) = Unit
    override fun getCustomView(): View? = null
}
