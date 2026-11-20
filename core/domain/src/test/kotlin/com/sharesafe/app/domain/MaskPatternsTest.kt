package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The decorative mask styles must never carry information from the hidden area. These tests pin
 * that down: patterns come from a seed only, and the one colour read from the image comes from a
 * ring strictly outside the mask.
 */
class MaskPatternsTest {

    private val box = Box(100f, 200f, 400f, 248f) // 300 x 48

    @Test fun `mosaic tiles cover the mask exactly`() {
        val tiles = MaskPatterns.mosaic(box, seed = 1)
        val area = tiles.sumOf { ((it.right - it.left) * (it.bottom - it.top)).toDouble() }
        assertEquals((box.width * box.height).toDouble(), area, 0.5)
        assertTrue(tiles.all { it.left >= box.left && it.top >= box.top && it.right <= box.right && it.bottom <= box.bottom })
    }

    @Test fun `mosaic squares scale with the text height`() {
        val t = MaskPatterns.mosaic(box, seed = 1).first()
        assertEquals(box.height / 3f, t.right - t.left, 0.01f)
        val tiny = MaskPatterns.mosaic(Box(0f, 0f, 20f, 6f), seed = 1).first()
        assertEquals(3f, tiny.right - tiny.left, 0.01f) // never smaller than 3 px
    }

    @Test fun `mosaic greys come from the seed only and stay mid-grey`() {
        val a = MaskPatterns.mosaic(box, seed = 7).map { it.grey }
        assertEquals(a, MaskPatterns.mosaic(box, seed = 7).map { it.grey })
        assertNotEquals(a, MaskPatterns.mosaic(box, seed = 8).map { it.grey })
        assertTrue(a.all { it in MaskPatterns.MOSAIC_MIN..MaskPatterns.MOSAIC_MAX })
    }

    @Test fun `the pattern seed depends on the position only`() {
        assertEquals(MaskPatterns.seedFor(box), MaskPatterns.seedFor(box.copy()))
        assertNotEquals(MaskPatterns.seedFor(box), MaskPatterns.seedFor(Box(101f, 200f, 401f, 248f)))
    }

    @Test fun `frost blobs are seeded and centred inside the mask`() {
        val a = MaskPatterns.frostBlobs(box, seed = 3)
        assertEquals(a, MaskPatterns.frostBlobs(box, seed = 3))
        assertTrue(a.size >= 4)
        assertTrue(a.all { it.cx in box.left..box.right && it.cy in box.top..box.bottom })
        assertTrue(a.all { it.shade in -1f..1f && it.radius > 0f })
    }

    @Test fun `ring points are all outside the mask and inside the image`() {
        val pts = MaskPatterns.ringPoints(box, imageW = 1080, imageH = 2400)
        assertTrue(pts.size >= 32)
        assertTrue(pts.none { (x, y) -> x >= box.left && x <= box.right && y >= box.top && y <= box.bottom })
        assertTrue(pts.all { (x, y) -> x in 0 until 1080 && y in 0 until 2400 })
    }

    @Test fun `surround colour never reads the hidden area`() {
        // Inside the mask: "text" pixels in red. Outside: a white page.
        val pixel = { x: Int, y: Int -> if (x >= box.left && x <= box.right && y >= box.top && y <= box.bottom) RED else WHITE }
        assertEquals(WHITE, MaskPatterns.surroundColor(box, 1080, 2400, pixel))
    }

    @Test fun `surround colour is the background even with neighbouring text`() {
        // A third of the ring lands on dark text next to the mask: the median stays the page colour.
        var n = 0
        val pixel = { _: Int, _: Int -> if (n++ % 3 == 0) BLACK else PAPER }
        assertEquals(PAPER, MaskPatterns.surroundColor(box, 1080, 2400, pixel))
    }

    @Test fun `surround colour works at the image edge and gives up when nothing is outside`() {
        val edge = Box(0f, 0f, 300f, 48f)
        assertEquals(WHITE, MaskPatterns.surroundColor(edge, 1080, 2400) { x, y -> if (x <= 300 && y <= 48) RED else WHITE })
        assertNull(MaskPatterns.surroundColor(Box(0f, 0f, 1080f, 2400f), 1080, 2400) { _, _ -> WHITE })
    }

    @Test fun `shade lightens and darkens without changing alpha`() {
        val grey = 0xFF808080.toInt()
        val lighter = MaskPatterns.shade(grey, 0.5f)
        val darker = MaskPatterns.shade(grey, -0.5f)
        assertTrue((lighter and 0xFF) > 0x80 && (darker and 0xFF) < 0x80)
        assertEquals(0xFF, lighter ushr 24)
        assertEquals(WHITE, MaskPatterns.shade(WHITE, 1f))
    }

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val RED = 0xFFFF0000.toInt()
        const val PAPER = 0xFFFAF8F3.toInt()
    }
}
