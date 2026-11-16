package com.sharesafe.app.domain.text

import com.sharesafe.app.domain.Fixtures
import com.sharesafe.app.domain.Fixtures.at
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.OcrBlock
import com.sharesafe.app.domain.model.OcrLine
import com.sharesafe.app.domain.model.OcrPage
import com.sharesafe.app.domain.model.OcrWord
import com.sharesafe.app.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextIndexTest {

    private val d = 0.01f

    private fun assertBox(expected: Box, q: Quad) {
        val b = q.bounds
        assertEquals("left", expected.left, b.left, d)
        assertEquals("top", expected.top, b.top, d)
        assertEquals("right", expected.right, b.right, d)
        assertEquals("bottom", expected.bottom, b.bottom, d)
    }

    @Test fun `words are joined by one space and lines by newline`() {
        val idx = Fixtures.index("Hello  world", "Second line")
        assertEquals("Hello world\nSecond line", idx.text)
        assertEquals(2, idx.lines.size)
        assertEquals(0, idx.lines[0].start)
        assertEquals(11, idx.lines[0].end)
        assertEquals(12, idx.lines[1].start)
        assertEquals("Second line", idx.lines[1].text)
    }

    @Test fun `blank OCR lines and blank words are dropped`() {
        val q = Box(0f, 0f, 10f, 10f).toQuad()
        val page = OcrPage(
            listOf(
                OcrBlock(listOf(OcrLine(listOf(OcrWord("  ", q))))),
                OcrBlock(listOf(OcrLine(listOf(OcrWord(" a ", q), OcrWord("", q), OcrWord("b", q))))),
            ),
            100, 100,
        )
        val idx = TextIndex(page)
        assertEquals("a b", idx.text)
        assertEquals(1, idx.lines.size)
    }

    @Test fun `whole word maps to its exact box`() {
        val idx = Fixtures.index("Pay 1234")
        val quads = idx.quadsFor(4, 8)
        assertEquals(1, quads.size)
        assertBox(Box(40f, 0f, 80f, 20f), quads[0])
    }

    @Test fun `partial word is sliced proportionally`() {
        val idx = Fixtures.index("A/c:1234567890")
        val start = idx.text.indexOf('1')
        val quads = idx.quadsFor(start, idx.text.length)
        assertEquals(1, quads.size)
        // Word spans x 0..140; digits are chars 4..14 → x 40..140.
        assertBox(Box(40f, 0f, 140f, 20f), quads[0])
    }

    @Test fun `slice inside the middle of a word`() {
        val idx = Fixtures.index("abcdefghij")
        assertBox(Box(20f, 0f, 50f, 20f), idx.quadsFor(2, 5).single())
    }

    @Test fun `multi-word span on one line gives one quad`() {
        val idx = Fixtures.index("Card 4111 1111 1111 1111 exp")
        val s = idx.text.indexOf("4111")
        val e = s + "4111 1111 1111 1111".length
        val quads = idx.quadsFor(s, e)
        assertEquals(1, quads.size)
        assertBox(Box(50f, 0f, 240f, 20f), quads[0])
    }

    @Test fun `range across two lines gives two quads`() {
        val idx = Fixtures.index("Account 12345", "67890 end")
        val s = idx.text.indexOf("12345")
        val e = idx.text.indexOf("67890") + 5
        val quads = idx.quadsFor(s, e)
        assertEquals(2, quads.size)
        assertBox(Box(80f, 0f, 130f, 20f), quads[0])
        assertBox(Box(0f, 40f, 50f, 60f), quads[1])
    }

    @Test fun `space between words is not mapped to a box of its own`() {
        val idx = Fixtures.index("ab cd")
        assertTrue(idx.quadsFor(2, 3).isEmpty())
    }

    @Test fun `lineAt maps offsets to lines and newline belongs to the line before`() {
        val idx = Fixtures.index("one", "two", "three")
        assertEquals(0, idx.lineAt(0))
        assertEquals(0, idx.lineAt(3)) // the '\n'
        assertEquals(1, idx.lineAt(4))
        assertEquals(1, idx.lineAt(6))
        assertEquals(2, idx.lineAt(8))
        assertEquals(2, idx.lineAt(idx.text.length))
    }

    @Test fun `separate OCR lines on the same row become separate text lines`() {
        val idx = Fixtures.index(at("Name", 0, 0), at("Alice", 20, 0))
        assertEquals("Name\nAlice", idx.text)
        assertBox(Box(200f, 0f, 250f, 20f), idx.quadsFor(5, 10).single())
    }

    @Test fun `line bounds cover all words`() {
        val idx = Fixtures.index(at("ab cd", 3, 2))
        val b = idx.lines[0].bounds
        assertEquals(Box(30f, 80f, 80f, 100f), b)
        assertEquals(20f, idx.lines[0].height, d)
    }

    @Test fun `empty page has empty text and no quads`() {
        val idx = TextIndex(OcrPage(emptyList(), 100, 100))
        assertEquals("", idx.text)
        assertTrue(idx.lines.isEmpty())
        assertTrue(idx.quadsFor(0, 5).isEmpty())
        assertNull(idx.boundsFor(0, 5))
    }

    @Test fun `empty or inverted range gives no quads`() {
        val idx = Fixtures.index("hello")
        assertTrue(idx.quadsFor(3, 3).isEmpty())
        assertTrue(idx.quadsFor(4, 2).isEmpty())
    }

    @Test fun `boundsFor unions quads across lines`() {
        val idx = Fixtures.index("ab", "cdef")
        assertEquals(Box(0f, 0f, 40f, 60f), idx.boundsFor(0, idx.text.length))
    }
}
