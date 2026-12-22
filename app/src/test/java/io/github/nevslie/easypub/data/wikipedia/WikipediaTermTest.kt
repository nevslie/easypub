package io.github.nevslie.easypub.data.wikipedia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WikipediaTermTest {

    @Test
    fun `Satzzeichen, Umbrueche und weiche Trennzeichen werden entfernt`() {
        assertEquals("Alchemist", WikipediaTerm.clean(" „Al\u00ADche\u00ADmist“, "))
        assertEquals("Johann Wolfgang von Goethe", WikipediaTerm.clean("Johann\n  Wolfgang\u00A0von Goethe."))
        assertEquals("", WikipediaTerm.clean(" …! "))
    }

    @Test
    fun `zusammengesetzte Umlaute werden vereinheitlicht`() {
        assertEquals("K\u00F6ln", WikipediaTerm.clean("Ko\u0308ln"))
    }

    @Test
    fun `Klammern bleiben nur mit Gegenstueck im Begriff`() {
        assertEquals("Merkur (Planet)", WikipediaTerm.clean("Merkur (Planet)"))
        assertEquals("Merkur", WikipediaTerm.clean("(Merkur)"))
        assertEquals("Merkur", WikipediaTerm.clean("(Merkur,"))
        assertEquals("Merkur", WikipediaTerm.clean("Merkur)."))
    }

    @Test
    fun `gebeugte Formen werden erkannt`() {
        assertTrue(WikipediaTerm.isInflection("Alchemisten", "Alchemist"))
        assertTrue(WikipediaTerm.isInflection("Häuser", "Haus"))
        assertTrue(WikipediaTerm.isInflection("Alexander des Großen", "Alexander der Große"))
    }

    @Test
    fun `andere Begriffe gelten nicht als gebeugte Form`() {
        assertFalse(WikipediaTerm.isInflection("Alchemisten", "Der Alchemist"))
        assertFalse(WikipediaTerm.isInflection("Alchemisten", "Alchemie"))
        assertFalse(WikipediaTerm.isInflection("Rom", "Ulm"))
        assertFalse(WikipediaTerm.isInflection("Hausmeister", "Haus"))
    }
}
