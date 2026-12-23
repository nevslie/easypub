package io.github.nevslie.easypub.ui.library

import android.content.res.Resources
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.data.db.BookEntity
import io.github.nevslie.easypub.data.library.EpubFiles
import io.github.nevslie.easypub.data.library.ImportResult
import io.github.nevslie.easypub.ui.components.BookCover
import io.github.nevslie.easypub.ui.components.EmptyState
import io.github.nevslie.easypub.ui.components.LargeTitle
import io.github.nevslie.easypub.ui.reader.ReaderActivity
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onOpenTrash: (libraryId: Long) -> Unit,
    viewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
    propertiesViewModel: BookPropertiesViewModel = viewModel(factory = BookPropertiesViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val trashCount by viewModel.trashCount.collectAsStateWithLifecycle()
    val duplicateTitles by viewModel.duplicateTitles.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::relink)
    }

    val pickFolderForImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::grantWriteAccess)
    }
    val pickBooks = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
        viewModel::importBooks,
    )
    var askForWriteAccess by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is LibraryEvent.OpenReader -> context.startActivity(ReaderActivity.intent(context, event.bookId))
                // Snackbars in eigenen Coroutinen, damit eine sichtbare Meldung die nächste Aktion nicht aufhält.
                is LibraryEvent.ShowMessage -> launch {
                    snackbarHostState.showSnackbar(context.getString(event.message))
                }
                is LibraryEvent.ShowImportResult -> launch {
                    snackbarHostState.showSnackbar(importMessage(context.resources, event.result))
                }
                is LibraryEvent.BookTrashed -> launch {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(R.string.message_book_trashed, event.title),
                        actionLabel = context.getString(R.string.undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoTrash(event.bookId)
                }
                LibraryEvent.AskForWriteAccess -> askForWriteAccess = true
                LibraryEvent.ChooseImportFiles -> pickBooks.launch(IMPORT_MIME_TYPES)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 108.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LargeTitle(
                    title = uiState.library?.name.orEmpty(),
                    navigation = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    },
                    actions = {
                        if (trashCount > 0) {
                            IconButton(onClick = { uiState.library?.let { onOpenTrash(it.id) } }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.trash_title),
                                )
                            }
                        }
                        if (uiState.hasAccess && uiState.library != null) {
                            IconButton(onClick = viewModel::startImport, enabled = !uiState.isImporting) {
                                Icon(
                                    Icons.Outlined.FileDownload,
                                    contentDescription = stringResource(R.string.library_import),
                                )
                            }
                        }
                        if (uiState.isScanning || uiState.isImporting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(20.dp),
                            )
                        } else if (uiState.hasAccess) {
                            IconButton(onClick = viewModel::refresh) {
                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.library_rescan))
                            }
                        }
                    },
                )
            }

            when {
                uiState.isLoading -> Unit

                !uiState.hasAccess -> fullWidthItem {
                    EmptyState(
                        icon = Icons.Outlined.FolderOff,
                        title = stringResource(R.string.library_no_access_title),
                        message = stringResource(R.string.library_no_access_message),
                        actionLabel = stringResource(R.string.library_select_folder_again),
                        onAction = { pickFolder.launch(null) },
                    )
                }

                uiState.totalBookCount == 0 -> fullWidthItem {
                    if (uiState.isScanning || uiState.isImporting) {
                        EmptyState(
                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                            title = stringResource(R.string.library_scanning_title),
                            message = stringResource(R.string.library_scanning_message),
                        )
                    } else {
                        EmptyState(
                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                            title = stringResource(R.string.library_empty_title),
                            message = stringResource(R.string.library_empty_message),
                            actionLabel = stringResource(R.string.library_import),
                            onAction = viewModel::startImport,
                        )
                    }
                }

                else -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SearchField(query = query, onQueryChange = viewModel::onQueryChange)
                    }
                    if (uiState.books.isEmpty()) {
                        fullWidthItem {
                            EmptyState(
                                icon = Icons.Outlined.SearchOff,
                                title = stringResource(R.string.search_no_results_title),
                                message = stringResource(R.string.search_no_results_message, query),
                            )
                        }
                    }
                    items(uiState.books, key = { it.id }) { book ->
                        BookItem(
                            book = book,
                            isBusy = book.id in uiState.busyBookIds,
                            onClick = { viewModel.openBook(book) },
                            onShowProperties = { propertiesViewModel.open(book) },
                            onTrash = { viewModel.trashBook(book.id) },
                        )
                    }
                }
            }
        }
    }

    BookPropertiesSheet(propertiesViewModel)

    if (duplicateTitles.isNotEmpty()) {
        DuplicatesDialog(
            titles = duplicateTitles,
            onImport = { viewModel.resumeImport(includeDuplicates = true) },
            onSkip = { viewModel.resumeImport(includeDuplicates = false) },
        )
    }

    if (askForWriteAccess) {
        AlertDialog(
            onDismissRequest = { askForWriteAccess = false },
            title = { Text(stringResource(R.string.import_no_write_access_title)) },
            text = {
                Text(stringResource(R.string.import_no_write_access_message, uiState.library?.name.orEmpty()))
            },
            confirmButton = {
                TextButton(onClick = {
                    askForWriteAccess = false
                    pickFolderForImport.launch(uiState.library?.let { folderDocumentUri(it.treeUri) })
                }) { Text(stringResource(R.string.library_select_folder_again)) }
            },
            dismissButton = {
                TextButton(onClick = { askForWriteAccess = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Fragt nach, bevor Bücher ein zweites Mal importiert werden. Alle übrigen kommen in jedem Fall dazu. */
@Composable
private fun DuplicatesDialog(titles: List<String>, onImport: () -> Unit, onSkip: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(pluralStringResource(R.plurals.import_duplicates_title, titles.size, titles.size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(titles.joinToString("\n") { "• $it" })
                Spacer(Modifier.height(12.dp))
                Text(pluralStringResource(R.plurals.import_duplicates_message, titles.size))
            }
        },
        confirmButton = {
            TextButton(onClick = onImport) { Text(stringResource(R.string.import_duplicates_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text(stringResource(R.string.import_duplicates_skip)) }
        },
    )
}

/**
 * Manche Dateimanager melden EPUBs nur als `application/octet-stream`. Was davon kein EPUB ist,
 * wird beim Import aussortiert.
 */
private val IMPORT_MIME_TYPES = arrayOf(EpubFiles.EPUB_MIME_TYPE, "application/octet-stream")

/** Öffnet die Ordnerauswahl direkt im Ordner der Library. */
private fun folderDocumentUri(treeUri: String): Uri {
    val uri = Uri.parse(treeUri)
    return DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
}

/** Z. B. „2 Bücher importiert, 1 Import fehlgeschlagen“. */
private fun importMessage(resources: Resources, result: ImportResult): String =
    result.parts.joinToString(", ") { (part, count) ->
        val text = when (part) {
            ImportResult.Part.IMPORTED -> R.plurals.import_succeeded
            ImportResult.Part.FAILED -> R.plurals.import_failed
            ImportResult.Part.REJECTED -> R.plurals.import_rejected
        }
        resources.getQuantityString(text, count, count)
    }

private fun LazyGridScope.fullWidthItem(
    content: @Composable () -> Unit,
) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.search_placeholder)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.search_clear))
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        shape = MaterialTheme.shapes.medium,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookItem(
    book: BookEntity,
    isBusy: Boolean,
    onClick: () -> Unit,
    onShowProperties: () -> Unit,
    onTrash: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .combinedClickable(enabled = !isBusy, onClick = onClick, onLongClick = { menuOpen = true }),
        ) {
            Box {
                BookCover(
                    bookId = book.id,
                    title = book.title,
                    coverPath = book.coverPath,
                    progression = book.furthestProgression,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f),
                )
                if (isBusy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = book.title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (book.author != null) {
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.book_properties)) },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onShowProperties()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.book_trash)) },
                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onTrash()
                },
            )
        }
    }
}
