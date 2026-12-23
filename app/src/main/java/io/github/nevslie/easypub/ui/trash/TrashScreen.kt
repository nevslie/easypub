package io.github.nevslie.easypub.ui.trash

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.data.db.BookEntity
import io.github.nevslie.easypub.ui.components.BookCover
import io.github.nevslie.easypub.ui.components.EmptyState
import io.github.nevslie.easypub.ui.components.LargeTitle

@Composable
fun TrashScreen(
    onBack: () -> Unit,
    viewModel: TrashViewModel = viewModel(factory = TrashViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var bookToDelete by remember { mutableStateOf<BookEntity?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(context.getString(it)) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                LargeTitle(
                    title = stringResource(R.string.trash_title),
                    navigation = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    },
                    actions = {
                        if (uiState.isBusy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(20.dp),
                            )
                        } else if (uiState.books.isNotEmpty()) {
                            TextButton(onClick = { confirmEmpty = true }) { Text(stringResource(R.string.trash_empty)) }
                        }
                    },
                )
            }
            if (uiState.books.isEmpty() && !uiState.isLoading) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.DeleteOutline,
                        title = stringResource(R.string.trash_nothing_title),
                        message = stringResource(R.string.trash_nothing_message),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(uiState.books, key = { it.id }) { book ->
                TrashedBook(
                    book = book,
                    enabled = !uiState.isBusy,
                    onRestore = { viewModel.restore(book) },
                    onDelete = { bookToDelete = book },
                )
            }
        }
    }

    bookToDelete?.let { book ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.trash_delete_title, book.title),
            onConfirm = { viewModel.deleteForever(book) },
            onDismiss = { bookToDelete = null },
        )
    }
    if (confirmEmpty) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.trash_empty_title),
            onConfirm = viewModel::empty,
            onDismiss = { confirmEmpty = false },
        )
    }
}

@Composable
private fun ConfirmDeleteDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(stringResource(R.string.trash_delete_message)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text(stringResource(R.string.trash_delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun TrashedBook(book: BookEntity, enabled: Boolean, onRestore: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        BookCover(
            bookId = book.id,
            title = book.title,
            coverPath = book.coverPath,
            progression = book.furthestProgression,
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(2f / 3f),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.trash_deleted_on,
                    DateUtils.formatDateTime(context, book.trashedAt ?: 0, DateUtils.FORMAT_SHOW_DATE),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row {
            IconButton(onClick = onRestore, enabled = enabled) {
                Icon(Icons.Outlined.RestoreFromTrash, contentDescription = stringResource(R.string.trash_restore))
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(Icons.Outlined.DeleteForever, contentDescription = stringResource(R.string.trash_delete_confirm))
            }
        }
    }
}
