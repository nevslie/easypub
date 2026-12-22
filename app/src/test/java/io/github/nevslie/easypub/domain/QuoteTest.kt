package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuoteTest {

    private fun quote(
        title: String? = "Der Hobbit",
        author: String? = "J. R. R. Tolkien",
        chapter: String? = "Rätsel in der Finsternis",
        progression: Double? = 0.429,
    ) = Quote.of("Zitat", title, author, chapter, progression)

    @Test
    fun `übernimmt alle vorhandenen Angaben`() {
        assertEquals(
            Quote("Zitat", "Der Hobbit", "J. R. R. Tolkien", "Rätsel in der Finsternis", 42),
            quote(),
        )
    }

    @Test
    fun `fehlende oder leere Angaben werden weggelassen`() {
        assertNull(quote(title = " ").title)
        assertNull(quote(author = null).author)
        assertNull(quote(author = "").author)
        assertNull(quote(chapter = null).chapter)
        assertNull(quote(chapter = " \n").chapter)
    }

    @Test
    fun `unbekannter Fortschritt ist nicht dasselbe wie 0 Prozent`() {
        assertNull(quote(progression = null).progress)
        assertNull(quote(progression = Double.NaN).progress)
        assertEquals(0, quote(progression = 0.0).progress)
        assertEquals(100, quote(progression = 1.0).progress)
    }
}
