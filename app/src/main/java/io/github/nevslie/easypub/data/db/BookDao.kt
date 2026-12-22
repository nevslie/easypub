package io.github.nevslie.easypub.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    // „Bücher einer Library“ meint immer die Bücher außerhalb des Papierkorbs.

    @Query("SELECT * FROM books WHERE libraryId = :libraryId AND trashedAt IS NULL ORDER BY title COLLATE NOCASE")
    fun observeByLibrary(libraryId: Long): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE libraryId = :libraryId AND trashedAt IS NULL")
    suspend fun getByLibrary(libraryId: Long): List<BookEntity>

    @Query("SELECT * FROM books WHERE libraryId = :libraryId AND trashedAt IS NOT NULL ORDER BY trashedAt DESC")
    fun observeTrash(libraryId: Long): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE libraryId = :libraryId AND trashedAt IS NOT NULL")
    suspend fun getTrash(libraryId: Long): List<BookEntity>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: Long): BookEntity?

    @Insert
    suspend fun insert(book: BookEntity): Long

    // Der Scan ändert nur die Spalten, die er selbst ermittelt. Ein Update der ganzen Zeile würde
    // einen Lesefortschritt überschreiben, der während eines laufenden Scans gespeichert wurde.

    @Query("UPDATE books SET documentUri = :documentUri WHERE id = :id")
    suspend fun updateDocumentUri(id: Long, documentUri: String)

    @Query("UPDATE books SET coverPath = :coverPath WHERE id = :id")
    suspend fun updateCover(id: Long, coverPath: String)

    @Query(
        """
        UPDATE books
        SET documentUri = :documentUri, title = :title, author = :author, identifier = :identifier,
            coverPath = :coverPath, fileSize = :fileSize, lastModified = :lastModified
        WHERE id = :id
        """
    )
    suspend fun updateFile(
        id: Long,
        documentUri: String,
        title: String,
        author: String?,
        identifier: String?,
        coverPath: String?,
        fileSize: Long,
        lastModified: Long,
    )

    /** Nach dem Verschieben in den Papierkorb oder zurück. */
    @Query(
        """
        UPDATE books
        SET documentUri = :documentUri, relativePath = :relativePath,
            trashedAt = :trashedAt, trashedFrom = :trashedFrom
        WHERE id = :id
        """
    )
    suspend fun updateLocation(
        id: Long,
        documentUri: String,
        relativePath: String,
        trashedAt: Long?,
        trashedFrom: String?,
    )

    @Query("DELETE FROM books WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    /**
     * Speichert die aktuelle Stelle. Die weiteste Stelle rückt nur vor, wenn [furthestCandidate]
     * größer ist als der gespeicherte Wert; `null` lässt sie unverändert.
     */
    @Query(UPDATE_PROGRESS)
    suspend fun updateProgress(
        id: Long,
        locatorJson: String,
        progression: Double?,
        furthestCandidate: Double?,
        openedAt: Long,
    )

    companion object {
        // Der Vergleich passiert in SQL, damit sich zwei gleichzeitige Speichervorgänge nicht
        // gegenseitig zurücksetzen. Als Konstante, damit der Test genau diese Abfrage ausführt.
        const val UPDATE_PROGRESS = """
            UPDATE books
            SET locatorJson = :locatorJson,
                progression = :progression,
                furthestProgression = CASE
                    WHEN furthestProgression IS NULL OR :furthestCandidate > furthestProgression
                    THEN :furthestCandidate
                    ELSE furthestProgression
                END,
                lastOpenedAt = :openedAt
            WHERE id = :id
            """
    }
}
