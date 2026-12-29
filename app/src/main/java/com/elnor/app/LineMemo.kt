package com.elnor.app

/**
 * Runs [find] line by line and remembers the result of every line, so that after a key press only
 * the line that changed is searched again, not the whole note.
 *
 * Only for a [find] whose results never reach over a line break. [shift] moves a result that was
 * found in one line to its place in the whole text.
 */
internal class LineMemo<T>(
    private val find: (String) -> List<T>,
    private val shift: (T, Int) -> T
) {
    /** The lines of the last text only, so the memory never grows beyond one note. */
    private var known = HashMap<String, List<T>>()

    fun findAll(text: String): List<T> {
        val next = HashMap<String, List<T>>()
        val result = ArrayList<T>()
        var start = 0
        while (start <= text.length) {
            var end = text.indexOf('\n', start)
            if (end < 0) end = text.length
            val line = text.substring(start, end)
            val found = next[line] ?: known[line] ?: find(line)
            next[line] = found
            for (item in found) result.add(shift(item, start))
            start = end + 1
        }
        known = next
        return result
    }
}
