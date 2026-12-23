package io.github.nevslie.easypub

import android.content.Context
import android.content.res.Resources
import io.github.nevslie.easypub.data.db.AppDatabase
import io.github.nevslie.easypub.data.library.BookDetailsReader
import io.github.nevslie.easypub.data.library.BookImporter
import io.github.nevslie.easypub.data.library.BookMetadataReader
import io.github.nevslie.easypub.data.library.BookTrash
import io.github.nevslie.easypub.data.library.LibraryRepository
import io.github.nevslie.easypub.data.library.LibraryScanner
import io.github.nevslie.easypub.data.readium.Readium
import io.github.nevslie.easypub.data.readium.ReaderSessions
import io.github.nevslie.easypub.data.settings.SettingsRepository
import io.github.nevslie.easypub.data.wikipedia.UrlConnectionHttpClient
import io.github.nevslie.easypub.data.wikipedia.WikipediaApi
import io.github.nevslie.easypub.data.wikipedia.WikipediaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * Einfache manuelle Dependency Injection: Hier werden alle app-weiten Objekte einmal erzeugt.
 * ViewModels und Activities holen sich ihre Abhängigkeiten von hier.
 */
class AppContainer(context: Context) {

    /** Scope für Arbeit, die nicht abbrechen soll, wenn ein Screen geschlossen wird (z. B. Speichern). */
    val appScope = CoroutineScope(SupervisorJob())

    private val database = AppDatabase.create(context)

    private val readium = Readium(context)

    private val metadataReader = BookMetadataReader(readium)

    val bookDetailsReader = BookDetailsReader(readium)

    val settingsRepository = SettingsRepository(context)

    val libraryRepository = LibraryRepository(
        contentResolver = context.contentResolver,
        libraryDao = database.libraryDao(),
        bookDao = database.bookDao(),
        scanner = LibraryScanner(context, database.bookDao(), metadataReader),
    )

    val bookImporter = BookImporter(context.contentResolver, libraryRepository, metadataReader)

    val bookTrash = BookTrash(context.contentResolver, database.bookDao(), libraryRepository)

    val wikipediaRepository = WikipediaRepository(
        // Wikipedia verlangt einen User-Agent, der die App und eine Anlaufstelle nennt.
        http = UrlConnectionHttpClient(userAgent = "easypub (https://github.com/nevslie/easypub)"),
        // Bei jeder Anfrage neu, weil sich die Gerätesprache ändern kann, während die App läuft.
        language = { WikipediaApi.languageFor(Resources.getSystem().configuration.locales[0]) },
    )

    val readerSessions = ReaderSessions(readium)
}
