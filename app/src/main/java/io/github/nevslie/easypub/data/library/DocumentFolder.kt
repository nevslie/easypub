package io.github.nevslie.easypub.data.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Ein Ordner innerhalb einer Library, angesprochen über das Storage Access Framework. */
class DocumentFolder(
    private val contentResolver: ContentResolver,
    private val treeUri: Uri,
    private val folderId: String = DocumentsContract.getTreeDocumentId(treeUri),
) : MoveFiles<Uri> {

    private data class Child(val id: String, val name: String, val isFolder: Boolean)

    /** Öffnet den Unterordner [name] und legt ihn an, falls es ihn noch nicht gibt. */
    fun subfolder(name: String): DocumentFolder {
        val id = children().firstOrNull { it.isFolder && it.name.equals(name, ignoreCase = true) }?.id
            ?: DocumentsContract.getDocumentId(create(Document.MIME_TYPE_DIR, name))
        return DocumentFolder(contentResolver, treeUri, id)
    }

    /** Name einer Datei, wie ihn der Anbieter wirklich vergeben hat. */
    fun nameOf(document: Uri): String =
        contentResolver.query(document, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?: throw IOException("Dateiname nicht lesbar")

    override fun openSource(source: Uri): InputStream =
        contentResolver.openInputStream(source) ?: throw IOException("Quelldatei nicht lesbar")

    override fun deleteSource(source: Uri) = delete(source)

    override fun existingNames(): List<String> = children().map { it.name }

    override fun createTarget(name: String): Uri = create(EpubFiles.EPUB_MIME_TYPE, name)

    override fun openTarget(target: Uri): OutputStream =
        contentResolver.openOutputStream(target) ?: throw IOException("Zieldatei nicht beschreibbar")

    override fun deleteTarget(target: Uri) = delete(target)

    private fun create(mimeType: String, name: String): Uri {
        val folder = DocumentsContract.buildDocumentUriUsingTree(treeUri, folderId)
        return DocumentsContract.createDocument(contentResolver, folder, mimeType, name)
            ?: throw IOException("$name konnte nicht angelegt werden")
    }

    private fun delete(document: Uri) {
        if (!DocumentsContract.deleteDocument(contentResolver, document)) {
            throw IOException("Datei konnte nicht gelöscht werden")
        }
    }

    private fun children(): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId)
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val cursor = contentResolver.query(uri, columns, null, null, null)
            ?: throw IOException("Ordner nicht lesbar")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val name = it.getString(1) ?: continue
                    add(Child(it.getString(0), name, it.getString(2) == Document.MIME_TYPE_DIR))
                }
            }
        }
    }
}
