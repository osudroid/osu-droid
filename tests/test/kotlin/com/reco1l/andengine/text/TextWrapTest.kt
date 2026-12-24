package com.reco1l.andengine.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextWrapTest {

    // Every character is 10 wide.
    private fun wrap(line: String, maxWidth: Float) = wrapLine(line, maxWidth) { 10f }

    @Test
    fun `A line that fits stays whole`() {
        assertEquals(listOf("aaa bbb"), wrap("aaa bbb", 70f))
        assertEquals(listOf(""), wrap("", 70f))
    }

    @Test
    fun `A line breaks after its last space that fits`() {
        assertEquals(listOf("aaa ", "bbb ", "ccc"), wrap("aaa bbb ccc", 60f))
        assertEquals(listOf("aaa bbb ", "ccc"), wrap("aaa bbb ccc", 70f))
    }

    @Test
    fun `A word longer than the line is cut where the line ends`() {
        assertEquals(listOf("aaaa", "aaaa", "aa"), wrap("aaaaaaaaaa", 40f))
        assertEquals(listOf("aa ", "bbbb", "bbbb"), wrap("aa bbbbbbbb", 40f))
    }

    @Test
    fun `A space at the end of a full line stays on it`() {
        assertEquals(listOf("aaaa ", "bbb"), wrap("aaaa bbb", 40f))
        assertEquals(listOf("aaaa   ", "bbb"), wrap("aaaa   bbb", 40f))
    }

    @Test
    fun `Every line holds at least one character`() {
        assertEquals(listOf("a", "b"), wrap("ab", 5f))
    }

    @Test
    fun `Nothing is wrapped without a width`() {
        assertEquals(listOf("aaa bbb"), wrap("aaa bbb", 0f))
    }

    @Test
    fun `No character is lost`() {
        val line = "the quick  brown fox jumps over the lazy dog"

        for (maxWidth in 10..400 step 10) {
            assertEquals(line, wrap(line, maxWidth.toFloat()).joinToString(""))
        }
    }
}
