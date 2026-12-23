package io.github.nevslie.easypub.domain

/**
 * Zählt die sichtbaren Textzeichen eines (X)HTML-Dokuments, ohne es im Speicher zu halten.
 * Auszeichnung, Kommentare, Skripte, Stylesheets und eingebettete Bilder zählen nicht mit,
 * mehrere Leerzeichen gelten als eins.
 *
 * Für eine Schätzung reicht es, die Bytes direkt zu lesen, statt sie zu dekodieren: Alles, was die
 * Struktur ausmacht, ist ASCII, und von mehrteiligen UTF-8-Zeichen zählt nur das erste Byte.
 */
class HtmlTextCounter {

    private enum class State { TEXT, ENTITY, TAG, COMMENT }

    var count = 0L
        private set

    private var state = State.TEXT
    private var afterSpace = true

    /** Element, dessen Inhalt gerade übersprungen wird. */
    private var skipped: String? = null

    private val tagName = StringBuilder()
    private var tagNameComplete = false
    private var quote: Char? = null
    private var previous = ' '
    private var dashes = 0

    /** Nimmt den nächsten Abschnitt des Dokuments entgegen. Die Grenzen dürfen beliebig liegen. */
    fun add(bytes: ByteArray) {
        for (byte in bytes) add(byte.toInt() and 0xFF)
    }

    private fun add(byte: Int) {
        // Nullbytes kommen nur in UTF-16 vor, als zweite Hälfte lateinischer Zeichen.
        if (byte == 0) return
        val char = byte.toChar()
        when (state) {
            State.TEXT -> addText(byte, char)
            State.ENTITY -> when {
                char == ';' -> state = State.TEXT
                // Doch keine Entität, sondern ein einzelnes „&“.
                char == '<' || char <= ' ' -> {
                    state = State.TEXT
                    addText(byte, char)
                }
            }
            State.TAG -> addTag(char)
            State.COMMENT -> when {
                char == '-' -> dashes++
                char == '>' && dashes >= 2 -> state = State.TEXT
                else -> dashes = 0
            }
        }
    }

    private fun addText(byte: Int, char: Char) {
        when {
            char == '<' -> startTag()
            skipped != null -> Unit
            char <= ' ' -> {
                if (!afterSpace) count++
                afterSpace = true
            }
            byte and 0xC0 == 0x80 -> Unit
            else -> {
                count++
                afterSpace = false
                if (char == '&') state = State.ENTITY
            }
        }
    }

    private fun startTag() {
        state = State.TAG
        tagName.clear()
        tagNameComplete = false
        quote = null
        previous = '<'
    }

    private fun addTag(char: Char) {
        when {
            // In gültigem XHTML gibt es kein „<“ innerhalb eines Tags. Es war also keins, z. B. „a < b“ im Skript.
            char == '<' -> return startTag()
            quote != null -> if (char == quote) quote = null
            char == '>' -> return endTag(selfClosing = previous == '/')
            char == '"' || char == '\'' -> quote = char
            char <= ' ' || (char == '/' && tagName.isNotEmpty()) -> tagNameComplete = true
            !tagNameComplete && tagName.length < MAX_TAG_NAME -> {
                tagName.append(char.lowercaseChar())
                if (tagName.contentEquals("!--")) {
                    state = State.COMMENT
                    dashes = 0
                }
            }
        }
        previous = char
    }

    private fun endTag(selfClosing: Boolean) {
        state = State.TEXT
        val name = tagName.toString()
        val current = skipped
        when {
            current != null -> if (name == "/$current") skipped = null
            !selfClosing && name in SKIPPED_ELEMENTS -> skipped = name
        }
    }

    private companion object {
        const val MAX_TAG_NAME = 16
        val SKIPPED_ELEMENTS = setOf("head", "script", "style")
    }
}
