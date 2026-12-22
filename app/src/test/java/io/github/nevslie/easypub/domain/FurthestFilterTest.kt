package io.github.nevslie.easypub.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FurthestFilterTest {

    /** Filter eines Buchs, in dem gerade normal gelesen wird. */
    private fun reading(at: Double) = FurthestFilter(initial = 0.1, furthest = 0.1).apply { candidate(at) }

    @Test
    fun `counts normal reading`() {
        val filter = FurthestFilter(initial = null, furthest = null)
        assertNull(filter.candidate(null))
        assertNull(filter.candidate(0.0))
        assertEquals(0.1, filter.candidate(0.1))
        assertEquals(0.3, filter.candidate(0.3))
        assertEquals(0.2, filter.candidate(0.2))
    }

    @Test
    fun `ignores unknown progression`() {
        val filter = reading(at = 0.5)
        assertNull(filter.candidate(null))
        assertNull(filter.candidate(Double.NaN))
    }

    @Test
    fun `ignores forward shift after relayout`() {
        val filter = reading(at = 0.5)
        filter.onRelayout(0.5)
        assertNull(filter.candidate(0.5)) // verspätete Meldung von vorher
        assertNull(filter.candidate(0.6)) // verrutscht
        assertNull(filter.candidate(0.55)) // Nutzer sucht seine Stelle
        assertEquals(0.49, filter.candidate(0.49))
        assertEquals(0.52, filter.candidate(0.52))
    }

    @Test
    fun `counts again when reading past the shifted position`() {
        val filter = reading(at = 0.5)
        filter.onRelayout(0.5)
        assertNull(filter.candidate(0.6))
        assertEquals(0.61, filter.candidate(0.61))
    }

    @Test
    fun `keeps first position over several relayouts`() {
        val filter = reading(at = 0.5)
        filter.onRelayout(0.5)
        assertNull(filter.candidate(0.6))
        filter.onRelayout(0.6)
        assertNull(filter.candidate(0.7))
        assertNull(filter.candidate(0.55))
        assertEquals(0.4, filter.candidate(0.4))
    }

    @Test
    fun `reopening at a shifted position does not count`() {
        val filter = FurthestFilter(initial = 0.6, furthest = 0.5)
        assertNull(filter.candidate(0.6))
        assertNull(filter.candidate(0.55))
        assertEquals(0.65, filter.candidate(0.65))
    }
}
