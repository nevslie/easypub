package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateBooksTest {

    private val book = BookKey("Der Hobbit", "J. R. R. Tolkien", "isbn:1")

    @Test
    fun `gleicher Titel und Autor sind dasselbe Buch, auch bei anderer Kennung`() {
        assertTrue(DuplicateBooks.isSame(book, book))
        assertTrue(DuplicateBooks.isSame(book, book.copy(identifier = "isbn:2")))
        assertTrue(DuplicateBooks.isSame(book, BookKey(" der  HOBBIT ", "j. r. r. tolkien", null)))
    }

    @Test
    fun `gleicher Titel und gleiche Kennung genügen bei abweichendem Autor`() {
        assertTrue(DuplicateBooks.isSame(book, book.copy(author = "Tolkien, J. R. R.")))
        assertTrue(DuplicateBooks.isSame(book, book.copy(author = null)))
    }

    @Test
    fun `anderer Titel ist trotz gleicher Kennung ein anderes Buch`() {
        assertFalse(DuplicateBooks.isSame(book, book.copy(title = "Das Silmarillion")))
    }

    @Test
    fun `gleicher Titel von anderem Autor ist ein anderes Buch`() {
        assertFalse(DuplicateBooks.isSame(book, BookKey("Der Hobbit", "Jemand anderes", "isbn:2")))
        // Zwei fehlende Kennungen gelten nicht als gleich.
        assertFalse(DuplicateBooks.isSame(BookKey("Werke", "A", null), BookKey("Werke", "B", null)))
        assertFalse(DuplicateBooks.isSame(BookKey("Werke", "A", ""), BookKey("Werke", "B", "")))
    }

    @Test
    fun `ohne Autor zählt der Titel`() {
        assertTrue(DuplicateBooks.isSame(BookKey("Notizen", null, null), BookKey("Notizen", "", null)))
    }

    @Test
    fun `findet Doppelte in der Library und innerhalb der Auswahl`() {
        val new = BookKey("Neu", "A", null)
        val found = DuplicateBooks.find(
            candidates = listOf("a" to book, "b" to new, "c" to new),
            existing = listOf(book),
        )
        assertEquals(listOf("a", "c"), found.map { it.first })
    }
}
