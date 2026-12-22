package io.github.nevslie.easypub.ui.reader

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.descendants
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nevslie.easypub.R
import io.github.nevslie.easypub.domain.ChapterEdges
import io.github.nevslie.easypub.domain.ChapterNavigation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Publication

/**
 * Lässt am Anfang und Ende jedes Kapitels Platz, damit die Buttons dort keinen Text verdecken.
 * Ein CSS-Pixel entspricht im Reader einem dp.
 */
val ChapterButtonSpacing = RsProperties(
    overrides = mapOf("padding-top" to "80px", "padding-bottom" to "80px"),
)

/**
 * Buttons zum vorherigen Kapitel (am Kapitelanfang) und zum nächsten (am Kapitelende).
 *
 * Das ist der einzige Weg von Kapitel zu Kapitel: Das seitliche Wischen ist abgeschaltet, weil es
 * beim Scrollen zu leicht versehentlich ausgelöst wurde.
 */
@Composable
fun ChapterButtons(
    navigator: EpubNavigatorFragment,
    publication: Publication,
    showPrevious: Boolean,
    modifier: Modifier = Modifier,
) {
    // In Büchern mit festem Layout blättert Readium weiterhin selbst.
    if (publication.metadata.layout == Layout.FIXED) return

    val links = publication.readingOrder
    val hrefs = remember(publication) { links.map { it.url().toString() } }
    val locator by navigator.currentLocator.collectAsStateWithLifecycle()
    val edges = visibleChapterEdges(navigator)
    val targets = ChapterNavigation.targets(hrefs, locator.href.toString(), edges)

    Box(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(vertical = 16.dp),
    ) {
        ChapterButton(
            text = stringResource(R.string.reader_previous_chapter),
            visible = showPrevious && targets.previous != null,
            // Ein Link führt immer an den Anfang des Kapitels.
            onClick = { targets.previous?.let { navigator.go(links[it]) } },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        ChapterButton(
            text = stringResource(R.string.reader_next_chapter),
            visible = targets.next != null,
            onClick = { targets.next?.let { navigator.go(links[it]) } },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun ChapterButton(
    text: String,
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Surface(
            onClick = onClick,
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

/**
 * Beobachtet, ob Anfang oder Ende des sichtbaren Kapitels zu sehen ist.
 *
 * Geprüft wird vor jedem Zeichnen des Fensters. Eine neue Leseposition meldet Readium nämlich nur
 * beim Scrollen, die Ränder ändern sich aber auch durch eine andere Schriftgröße, nachgeladene
 * Bilder oder eine Drehung des Geräts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun visibleChapterEdges(navigator: EpubNavigatorFragment): ChapterEdges {
    val view = LocalView.current
    val tolerance = with(LocalDensity.current) { 8.dp.roundToPx() }
    var shown by remember(navigator) { mutableStateOf(ChapterEdges.NONE) }

    LaunchedEffect(navigator, view, tolerance) {
        view.preDraws()
            .transformLatest {
                emit(navigator.chapterEdges(tolerance))
                // Die WebView übernimmt eine neue Inhaltshöhe teils erst während des Zeichnens.
                delay(200)
                emit(navigator.chapterEdges(tolerance))
            }
            .distinctUntilChanged()
            .collectLatest { edges ->
                // Ausblenden sofort, sonst läge der Button beim Weiterscrollen auf dem Text.
                // Einblenden erst, wenn der Rand kurz stehen bleibt, damit beim Laden und
                // Springen nichts aufblitzt.
                shown = shown and edges
                delay(200)
                shown = edges
            }
    }
    return shown
}

private fun View.preDraws(): Flow<Unit> = callbackFlow {
    val listener = ViewTreeObserver.OnPreDrawListener {
        trySend(Unit)
        true
    }
    viewTreeObserver.addOnPreDrawListener(listener)
    awaitClose { viewTreeObserver.removeOnPreDrawListener(listener) }
}.conflate()

private fun EpubNavigatorFragment.chapterEdges(tolerance: Int): ChapterEdges {
    // Readium hält die Nachbarkapitel vorgeladen neben dem Bildschirm und zeigt
    // eine WebView erst, wenn ihr Kapitel geladen ist.
    val webView = (view as? ViewGroup)?.descendants
        ?.filterIsInstance<WebView>()
        ?.firstOrNull { it.isShown && it.getGlobalVisibleRect(Rect()) }
        ?: return ChapterEdges.NONE

    return if (settings.value.verticalText) {
        // Vertikal gesetzte Bücher (z. B. japanische) laufen von rechts nach links.
        ChapterEdges(
            atStart = !webView.canScrollHorizontally(1),
            atEnd = !webView.canScrollHorizontally(-1),
        )
    } else {
        // Readiums WebView gibt die contentHeight in Bildschirmpixeln an, passend zu scrollY.
        ChapterEdges.of(webView.scrollY, webView.height, webView.contentHeight, tolerance)
    }
}
