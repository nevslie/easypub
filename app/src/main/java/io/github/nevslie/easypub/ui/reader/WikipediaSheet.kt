package io.github.nevslie.easypub.ui.reader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.data.wikipedia.WikipediaResult
import io.github.nevslie.easypub.ui.components.EmptyState

/** Panel von unten mit der Wikipedia-Zusammenfassung. Das Buch dahinter bleibt an seiner Stelle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikipediaSheet(viewModel: WikipediaViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = viewModel::close,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        // Mindesthöhe, damit das Panel zwischen Laden und Ergebnis nicht stark springt.
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp),
        ) {
            when (val result = current.result) {
                null -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                is WikipediaResult.Article -> Article(
                    article = result,
                    image = current.image,
                    onOpenPage = { openInBrowser(context, Uri.parse(result.pageUrl)) },
                )

                is WikipediaResult.Choice -> Choice(
                    term = current.term,
                    options = result.options,
                    onSelect = viewModel::open,
                )

                WikipediaResult.NotFound -> EmptyState(
                    icon = Icons.Outlined.SearchOff,
                    title = stringResource(R.string.wikipedia_not_found_title),
                    message = stringResource(R.string.wikipedia_not_found_message, current.term),
                    actionLabel = stringResource(R.string.wikipedia_search_google),
                    onAction = { openInBrowser(context, googleSearch(current.term)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                WikipediaResult.TooLong -> EmptyState(
                    icon = Icons.Outlined.SearchOff,
                    title = stringResource(R.string.wikipedia_too_long_title),
                    message = stringResource(R.string.wikipedia_too_long_message),
                    modifier = Modifier.fillMaxWidth(),
                )

                WikipediaResult.Offline -> EmptyState(
                    icon = Icons.Outlined.CloudOff,
                    title = stringResource(R.string.wikipedia_offline_title),
                    message = stringResource(R.string.wikipedia_offline_message),
                    actionLabel = stringResource(R.string.wikipedia_retry),
                    onAction = viewModel::retry,
                    modifier = Modifier.fillMaxWidth(),
                )

                WikipediaResult.Failed -> EmptyState(
                    icon = Icons.Outlined.CloudOff,
                    title = stringResource(R.string.wikipedia_failed_title),
                    message = stringResource(R.string.wikipedia_failed_message),
                    actionLabel = stringResource(R.string.wikipedia_retry),
                    onAction = viewModel::retry,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Article(article: WikipediaResult.Article, image: ByteArray?, onOpenPage: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    ) {
        Text(article.title, style = MaterialTheme.typography.titleLarge)
        if (image != null) {
            Spacer(Modifier.height(16.dp))
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(max = 200.dp)
                    .clip(MaterialTheme.shapes.small),
            )
        }
        if (article.extract.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(article.extract, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(20.dp))
        FilledTonalButton(onClick = onOpenPage) { Text(stringResource(R.string.wikipedia_open_article)) }
    }
}

@Composable
private fun Choice(
    term: String,
    options: List<WikipediaResult.Option>,
    onSelect: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Text(
                text = stringResource(R.string.wikipedia_choice_title, term),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            )
        }
        items(options) { option ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option.title) }
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text(option.title, style = MaterialTheme.typography.titleSmall)
                if (option.description.isNotEmpty()) {
                    Text(
                        text = option.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun googleSearch(term: String): Uri =
    Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q", term).build()

private fun openInBrowser(context: Context, uri: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.wikipedia_no_browser, Toast.LENGTH_LONG).show()
    }
}
