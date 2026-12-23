package io.github.nevslie.easypub.ui.reader

import android.content.Intent
import io.github.nevslie.easypub.data.readium.ReaderSession
import io.github.nevslie.easypub.domain.Quote
import io.github.nevslie.easypub.domain.TableOfContents
import io.github.nevslie.easypub.domain.TocEntry
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

/**
 * Eigene Zusatzfelder beim Teilen. Die Namen sind eine feste Absprache mit easyAdd und dort im
 * Plan dokumentiert. Apps, die sie nicht kennen, ignorieren sie.
 */
object ShareExtras {
    const val TITLE = "title"
    const val AUTHOR = "author"
    const val CHAPTER = "chapter"
    const val PROGRESS = "progress"
}

fun ReaderSession.quote(text: String, locator: Locator): Quote = Quote.of(
    text = text,
    title = book.title,
    author = book.author,
    // Readium findet den Titel nicht, wenn das Inhaltsverzeichnis auf einen Abschnitt in der
    // Datei verweist (`kapitel1.xhtml#start`).
    chapter = locator.title?.takeIf { it.isNotBlank() }
        ?: TableOfContents.chapterTitle(
            entries = publication.tableOfContents.map { it.toTocEntry() },
            href = locator.href.normalize().toString(),
        ),
    progression = locator.locations.totalProgression,
)

/** Öffnet die Auswahl, an welche App das Zitat gehen soll. */
fun Quote.toShareIntent(): Intent = Intent.createChooser(toSendIntent(), null)

/** Schickt das Zitat ohne Auswahl der App direkt an das Popup von easyAdd. */
fun Quote.toEasyAddIntent(): Intent = toSendIntent().setPackage(EASY_ADD_PACKAGE)

private fun Quote.toSendIntent(): Intent {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)

    title?.let {
        send.putExtra(Intent.EXTRA_SUBJECT, it)
        send.putExtra(ShareExtras.TITLE, it)
    }
    author?.let { send.putExtra(ShareExtras.AUTHOR, it) }
    chapter?.let { send.putExtra(ShareExtras.CHAPTER, it) }
    progress?.let { send.putExtra(ShareExtras.PROGRESS, it) }

    return send
}

private fun Link.toTocEntry(): TocEntry = TocEntry(
    href = url().normalize().toString(),
    title = title,
    children = children.map { it.toTocEntry() },
)
