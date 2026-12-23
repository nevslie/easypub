package io.github.nevslie.easypub.domain

/**
 * Entscheidet, welche gemeldeten Positionen als gelesen zählen und die weiteste Stelle
 * vorrücken dürfen.
 *
 * Bei einer neuen Schriftgröße oder beim Drehen wird der Text neu umbrochen. Die WebView kann dabei
 * an der alten Pixelposition stehen bleiben und zeigt dann eine andere, oft spätere Textstelle.
 * Weil die weiteste Stelle nie zurückgeht, bliebe so ein Sprung für immer stehen. Nach einem
 * Umbruch zählt deshalb erst wieder, was über die verrutschte Stelle hinausgeht, oder alles,
 * sobald zurückgescrollt wurde.
 *
 * @param initial Stelle, an der das Buch geöffnet wird. Das Öffnen allein ist kein Weiterlesen.
 * @param furthest bisher weiteste Stelle. Liegt sie vor [initial], war die Anzeige beim
 * letzten Schließen verrutscht.
 */
class FurthestFilter(initial: Double?, furthest: Double?) {

    private var active = true

    /** Letzte verlässliche Stelle vor dem Umbruch. */
    private var before = minOf(initial ?: 0.0, furthest ?: 0.0)

    /** Erste Stelle nach dem Umbruch, `null` solange noch keine gemeldet wurde. */
    private var shifted: Double? = initial ?: 0.0

    /** @param current letzte Stelle, die vor dem Umbruch gemeldet wurde. */
    fun onRelayout(current: Double?) {
        // Bei mehreren Umbrüchen hintereinander bleibt die erste Stelle die verlässliche.
        if (!active) before = current ?: 0.0
        active = true
        shifted = null
    }

    /** Liefert [progression], wenn sie als gelesen zählt, sonst `null`. */
    fun candidate(progression: Double?): Double? {
        if (progression == null || progression.isNaN()) return null
        if (!active) return progression

        // Die Stelle von vor dem Umbruch kann verspätet noch einmal gemeldet werden.
        if (progression == before) return null

        val shifted = shifted
        if (shifted == null && progression > before) {
            this.shifted = progression
            return null
        }
        if (progression < before || (shifted != null && progression > shifted)) {
            active = false
            return progression
        }
        return null
    }
}
