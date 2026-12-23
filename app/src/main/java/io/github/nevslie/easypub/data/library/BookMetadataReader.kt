package io.github.nevslie.easypub.data.library

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.Size
import io.github.nevslie.easypub.data.readium.Readium
import org.readium.r2.shared.publication.services.coverFitting

/** Angaben aus einem EPUB. Ohne Titel im EPUB steht in [title] der Dateiname. */
data class BookMetadata(
    val title: String,
    val author: String?,
    val identifier: String?,
    val cover: Bitmap? = null,
)

/** Liest Titel, Autor und Cover aus einem EPUB. Beim Scan und beim Import gelten so dieselben Regeln. */
class BookMetadataReader(private val readium: Readium) {

    suspend fun read(uri: Uri, fileName: String, withCover: Boolean): BookMetadata {
        val fallbackTitle = EpubFiles.titleFromFileName(fileName)
        val publication = readium.open(uri).getOrElse { error ->
            Log.w(TAG, "EPUB konnte nicht gelesen werden: $fileName", error)
            return BookMetadata(title = fallbackTitle, author = null, identifier = null)
        }
        return try {
            val metadata = publication.metadata
            BookMetadata(
                title = metadata.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                author = metadata.authors
                    .map { it.name }
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                    .ifBlank { null },
                identifier = metadata.identifier,
                cover = if (withCover) publication.coverFitting(COVER_SIZE) else null,
            )
        } finally {
            publication.close()
        }
    }

    private companion object {
        const val TAG = "BookMetadataReader"
        val COVER_SIZE = Size(480, 720)
    }
}
