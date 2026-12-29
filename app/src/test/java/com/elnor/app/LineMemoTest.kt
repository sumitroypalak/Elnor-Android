package com.elnor.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LineMemoTest {
    private val text = """
        # Heading **bold**
        - [x] call 01712-345678 or mail a.b@example.com

        see www.example.com/#part and #work, বাংলা #কাজ
        [[Other note]] 1234
        5678 [[not
        closed]]
        1. **end**
    """.trimIndent() + "\n"

    @Test
    fun theSameResultsAsSearchingTheWholeText() {
        val links = LineMemo(LinkDetector::find) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
        val format = LineMemo(MarkdownFormat::parse) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
        val tags = LineMemo(TagDetector::find) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
        val noteLinks = LineMemo(NoteLinks::find) { it, by -> it.copy(start = it.start + by, end = it.end + by) }
        // Twice, with a change: the second time most lines come from memory
        for (value in listOf(text, "new first line\n$text$text")) {
            assertEquals(LinkDetector.find(value), links.findAll(value))
            assertEquals(MarkdownFormat.parse(value), format.findAll(value))
            assertEquals(TagDetector.find(value), tags.findAll(value))
            assertEquals(NoteLinks.find(value), noteLinks.findAll(value))
        }
    }

    @Test
    fun onlyAChangedLineIsSearchedAgain() {
        val searched = ArrayList<String>()
        val memo = LineMemo<Int>({ searched.add(it); emptyList() }) { it, by -> it + by }
        memo.findAll("one\ntwo\nthree")
        searched.clear()
        memo.findAll("one\ntwos\nthree")
        assertEquals(listOf("twos"), searched)
    }
}
