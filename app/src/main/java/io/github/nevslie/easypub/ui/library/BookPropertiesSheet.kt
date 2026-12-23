package io.github.nevslie.easypub.ui.library

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.data.db.BookEntity
import io.github.nevslie.easypub.domain.BookIdentifier
import io.github.nevslie.easypub.domain.Languages
import io.github.nevslie.easypub.domain.PageCount
import io.github.nevslie.easypub.domain.Progress
import io.github.nevslie.easypub.ui.components.BookCover

/** Panel von unten mit den Angaben zu einem Buch. Fehlende Angaben werden weggelassen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookPropertiesSheet(viewModel: BookPropertiesViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return

    ModalBottomSheet(
        onDismissRequest = viewModel::close,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Header(current.book)
            Spacer(Modifier.height(4.dp))
            Properties(current)
            when {
                current.isLoading -> LoadingHint()
                current.details?.isComplete != true -> Text(
                    text = stringResource(R.string.properties_incomplete),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            current.details?.description?.let { description ->
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.properties_description), style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Header(book: BookEntity) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(
            bookId = book.id,
            title = book.title,
            coverPath = book.coverPath,
            // Der Fortschritt steht unten als Zahl.
            progression = null,
            modifier = Modifier
                .width(88.dp)
                .aspectRatio(2f / 3f),
        )
        Column {
            Text(book.title, style = MaterialTheme.typography.titleLarge)
            if (book.author != null) {
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Properties(state: BookPropertiesState) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val book = state.book
    val details = state.details

    Property(
        label = stringResource(R.string.properties_pages),
        value = if (state.isLoading) stringResource(R.string.properties_pages_loading) else details?.pageCount?.label(),
    )
    Property(
        label = stringResource(R.string.properties_progress),
        value = book.furthestProgression?.let {
            stringResource(R.string.properties_progress_percent, Progress.percent(it))
        },
    )
    Property(stringResource(R.string.properties_last_opened), book.lastOpenedAt?.let { formatDate(it) })
    Property(stringResource(R.string.properties_added), formatDate(book.addedAt))

    Property(stringResource(R.string.properties_publisher), details?.publisher)
    Property(stringResource(R.string.properties_published), details?.published?.format(locale))
    Property(stringResource(R.string.properties_language), details?.let { Languages.names(it.languages, locale) })
    // Lässt sich die Datei nicht lesen, hilft noch die Kennung vom letzten Scan.
    val identifier = when {
        state.isLoading -> null
        details != null -> details.identifier
        else -> BookIdentifier.best(listOfNotNull(book.identifier))
    }
    if (identifier != null) {
        Property(
            label = stringResource(if (identifier.isIsbn) R.string.properties_isbn else R.string.properties_identifier),
            value = identifier.value,
        )
    }

    Property(stringResource(R.string.properties_file), book.relativePath.substringAfterLast('/'))
    Property(
        label = stringResource(R.string.properties_folder),
        value = book.relativePath.substringBeforeLast('/', missingDelimiterValue = "").ifEmpty { null },
    )
    Property(
        label = stringResource(R.string.properties_size),
        // 0 heißt: Der Speicheranbieter hat beim Scan keine Größe genannt.
        value = book.fileSize.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
    )
}

@Composable
private fun Property(label: String, value: String?) {
    if (value == null) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        // Vorlesen als eine Angabe statt Bezeichnung und Wert getrennt.
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
    }
}

@Composable
private fun LoadingHint() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Text(
            text = stringResource(R.string.properties_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PageCount.label(): String =
    pluralStringResource(
        if (isEstimate) R.plurals.properties_pages_estimated else R.plurals.properties_pages_exact,
        pages,
        pages,
    )

@Composable
private fun formatDate(millis: Long): String =
    DateUtils.formatDateTime(
        LocalContext.current,
        millis,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR,
    )
