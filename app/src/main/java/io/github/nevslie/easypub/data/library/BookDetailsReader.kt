package io.github.nevslie.easypub.data.library

import android.net.Uri
import android.util.Log
import io.github.nevslie.easypub.data.readium.Readium
import io.github.nevslie.easypub.data.readium.ReadiumException
import io.github.nevslie.easypub.domain.BookIdentifier
import io.github.nevslie.easypub.domain.HtmlText
import io.github.nevslie.easypub.domain.HtmlTextCounter
import io.github.nevslie.easypub.domain.PageCount
import io.github.nevslie.easypub.domain.PublicationDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.encryption.encryption
import org.readium.r2.shared.publication.epub.pageList
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.resource.Resource

/** Angaben, die nicht in der Datenbank stehen. Was im EPUB fehlt, ist `null`. */
data class BookDetails(
    val pageCount: PageCount?,
    val publisher: String?,
    val published: PublicationDate?,
    /** Sprachkürzel, z. B. `de`. */
    val languages: List<String>,
    val description: String?,
    val identifier: BookIdentifier?,
    /** Falsch, wenn ein Teil des Buchs nicht gelesen werden konnte. */
    val isComplete: Boolean,
)

/** Liest die Angaben für die Eigenschaften eines Buchs aus dem EPUB. */
class BookDetailsReader(private val readium: Readium) {

    /** Lässt sich abbrechen, auch mitten in einem großen Buch. */
    suspend fun read(uri: Uri): Result<BookDetails> = withContext(Dispatchers.IO) {
        var publication: Publication? = null
        try {
            // Ein Abbruch während des Öffnens würde die Datei offen lassen, deshalb erst danach abbrechen.
            withContext(NonCancellable) { publication = readium.open(uri).getOrThrow() }
            ensureActive()
            Result.success(read(checkNotNull(publication)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Eigenschaften konnten nicht gelesen werden", e)
            Result.failure(e)
        } finally {
            publication?.close()
        }
    }

    private suspend fun read(publication: Publication): BookDetails {
        val metadata = publication.metadata
        val pageCount = try {
            Result.success(pageCount(publication))
        } catch (e: ReadiumException) {
            Log.w(TAG, "Seitenzahl konnte nicht ermittelt werden", e)
            Result.failure(e)
        }
        return BookDetails(
            pageCount = pageCount.getOrNull(),
            publisher = metadata.publishers.map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(", ")
                .ifEmpty { null },
            published = metadata.published?.let { PublicationDate.of(it.toEpochMilliseconds()) }
                ?: publicationYear(publication),
            languages = metadata.languages,
            description = metadata.description?.let(HtmlText::toPlainText),
            identifier = BookIdentifier.best(
                listOfNotNull(metadata.identifier) + values(metadata.otherMetadata[DC_IDENTIFIER]),
            ),
            isComplete = pageCount.isSuccess,
        )
    }

    private suspend fun pageCount(publication: Publication): PageCount? {
        val metadata = publication.metadata
        // Readium füllt numberOfPages bei EPUBs bisher nicht, die Angabe landet in otherMetadata.
        val stated = listOfNotNull(metadata.numberOfPages?.toString()) + values(metadata.otherMetadata[NUMBER_OF_PAGES])
        stated.firstNotNullOfOrNull(PageCount::fromMetadata)?.let { return it }

        PageCount.fromPageList(publication.pageList.flatMap(::labels))?.let { return it }
        return estimate(publication)
    }

    /** Einträge der Seitenliste können verschachtelt sein. */
    private fun labels(link: Link): List<String?> = listOf(link.title) + link.children.flatMap(::labels)

    /**
     * Readiums `positions` taugen hier nicht: Sie teilen die komprimierte Dateigröße der Kapitel
     * durch 1.024. Darin stecken Auszeichnung und eingebettete Bilder, und das Ergebnis hängt
     * davon ab, wie gut sich ein Kapitel komprimieren lässt.
     */
    private suspend fun estimate(publication: Publication): PageCount? {
        val documents = publication.readingOrder
        // Bei festem Layout (Comics, Bilderbücher) ist jedes Dokument eine Seite.
        if (publication.metadata.layout == Layout.FIXED) return PageCount.estimate(documents.map { 0L })
        // Verschlüsselter Text lässt sich nicht zählen.
        if (documents.any { it.properties.encryption != null }) return null

        val characters = documents.mapNotNull { link ->
            val resource = publication.get(link) ?: return@mapNotNull null
            try {
                countCharacters(resource)
            } finally {
                resource.close()
            }
        }
        return PageCount.estimate(characters)
    }

    /** Liest in Abschnitten, damit auch riesige Kapitel kaum Speicher brauchen und ein Abbruch sofort greift. */
    private suspend fun countCharacters(resource: Resource): Long = withContext(Dispatchers.IO) {
        val counter = HtmlTextCounter()
        val length = resource.length().getOrElse { throw ReadiumException(it.message) }
        var position = 0L
        while (position < length) {
            ensureActive()
            val end = minOf(position + CHUNK_SIZE, length)
            val bytes = resource.read(position until end).getOrElse { throw ReadiumException(it.message) }
            if (bytes.isEmpty()) break
            counter.add(bytes)
            position += bytes.size
        }
        counter.count
    }

    private suspend fun publicationYear(publication: Publication): PublicationDate? {
        val opfPath = readStart(publication, "META-INF/container.xml")
            ?.let { OPF_PATH.find(it) }?.groupValues?.get(1)
            ?: return null
        // Die Metadaten stehen immer am Anfang der Datei.
        return readStart(publication, opfPath)?.let(PublicationDate::yearFromOpf)
    }

    private suspend fun readStart(publication: Publication, path: String): String? {
        val resource = Url.fromDecodedPath(path)?.let(publication::get) ?: return null
        return try {
            val length = resource.length().getOrNull() ?: return null
            resource.read(0 until minOf(length, CHUNK_SIZE)).getOrNull()?.decodeToString()
        } finally {
            resource.close()
        }
    }

    /** Readium legt weitere Metadaten als Text, als Objekt mit `@value` oder als Liste davon ab. */
    private fun values(metadata: Any?): List<String> = when (metadata) {
        is String -> listOf(metadata)
        is Map<*, *> -> values(metadata["@value"])
        is List<*> -> metadata.flatMap(::values)
        else -> emptyList()
    }

    private companion object {
        const val TAG = "BookDetailsReader"
        const val CHUNK_SIZE = 64 * 1024L
        val OPF_PATH = Regex("""full-path\s*=\s*["']([^"']+)["']""")
        const val DC_IDENTIFIER = "http://purl.org/dc/terms/identifier"
        const val NUMBER_OF_PAGES = "http://schema.org/numberOfPages"
    }
}
