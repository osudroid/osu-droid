package com.reco1l.andengine.text

/**
 * Splits [line] into lines no wider than [maxWidth], after the last space that fits where there is one.
 * No character is dropped, so the lines joined give [line] again.
 */
internal inline fun wrapLine(line: String, maxWidth: Float, advance: (Char) -> Float): List<String> {
    if (maxWidth <= 0f) {
        return listOf(line)
    }

    val lines = ArrayList<String>()
    var start = 0
    var breakIndex = 0
    var width = 0f
    var i = 0

    while (i < line.length) {
        val character = line[i]
        val characterWidth = advance(character)

        // A space never starts a line, it stays behind the word before it.
        if (width + characterWidth > maxWidth && i > start && character != ' ') {
            val end = if (breakIndex > start) breakIndex else i

            lines += line.substring(start, end)
            start = end
            i = end
            width = 0f
            continue
        }

        width += characterWidth

        if (character == ' ') {
            breakIndex = i + 1
        }

        i++
    }

    lines += line.substring(start)
    return lines
}
