package io.github.nevslie.easypub.ui.reader

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.net.toUri
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.domain.Quote
import io.github.nevslie.easypub.domain.WebLinks
import java.util.Locale

/** Muss auch unter `<queries>` im Manifest stehen, sonst findet [isEasyAddInstalled] die App nicht. */
internal const val EASY_ADD_PACKAGE = "io.github.nevslie.easyadd"

private const val GOOGLE_TRANSLATE_PACKAGE = "com.google.android.apps.translate"

/**
 * Intents mit sehr großen Texten (ab etwa 1 MB) lassen die App abstürzen. Die Grenze liegt weit
 * darunter und trotzdem über allem, was man zum Übersetzen markiert.
 */
private const val MAX_INTENT_TEXT_LENGTH = 50_000

/** Prüft, ob es easyAdd gibt und ob die installierte Version geteilten Text annimmt. */
internal fun Context.isEasyAddInstalled(): Boolean =
    Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .setPackage(EASY_ADD_PACKAGE)
        .resolveActivity(packageManager) != null

/** Öffnet das Popup von easyAdd über dem Buch, um [quote] dort abzulegen. */
internal fun Activity.sendToEasyAdd(quote: Quote) {
    if (!tryStart(quote.toEasyAddIntent())) showHint(R.string.selection_easyadd_failed)
}

/** Übersetzt [text] mit der Google-Übersetzer-App, ohne die App auf der Webseite. */
internal fun Activity.translateText(text: String) {
    val intentText = text.take(MAX_INTENT_TEXT_LENGTH)
    // Ob die App installiert ist, wird nicht vorher abgefragt: Das bräuchte seit Android 11
    // einen <queries>-Eintrag im Manifest, das Starten selbst dagegen nicht.
    val intent = Intent(Intent.ACTION_PROCESS_TEXT)
        .setType("text/plain")
        .setPackage(GOOGLE_TRANSLATE_PACKAGE)
        .putExtra(Intent.EXTRA_PROCESS_TEXT, intentText)
        .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    if (tryStart(intent)) {
        if (intentText.length < text.length) showHint(R.string.selection_text_shortened)
        return
    }

    val webText = WebLinks.shorten(text, WebLinks.MAX_TRANSLATE_LENGTH)
    val opened = openInBrowser(WebLinks.translate(webText, Locale.getDefault()))
    if (opened && webText.length < text.length) showHint(R.string.selection_text_shortened)
}

/** Sucht mit der Such-App des Geräts nach [text], ohne eine solche mit Google im Browser. */
internal fun Activity.searchText(text: String) {
    val query = WebLinks.searchQuery(text)
    val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
    if (!tryStart(intent)) openInBrowser(WebLinks.search(query))
}

/** Öffnet [url] im Browser. Gibt es keinen, erscheint ein Hinweis und das Ergebnis ist `false`. */
private fun Activity.openInBrowser(url: String): Boolean {
    val opened = tryStart(Intent(Intent.ACTION_VIEW, url.toUri()))
    if (!opened) showHint(R.string.selection_no_browser)
    return opened
}

private fun Activity.tryStart(intent: Intent): Boolean =
    try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

private fun Activity.showHint(@StringRes message: Int) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
