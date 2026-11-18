package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Pt
import com.sharesafe.app.domain.model.Quad
import org.junit.Assert.assertEquals
import org.junit.Test

class MaskGeometryTest {

    private val eps = 0.01f

    @Test fun `masks grow more sideways than up and down`() {
        // A 40 px tall word: 20 px extra on each side (OCR boxes start inside the first glyph),
        // 7.2 px above and below (ascenders / descenders).
        val b = MaskGeometry.paddedQuad(Box(100f, 200f, 300f, 240f).toQuad()).bounds
        assertEquals(80f, b.left, eps)
        assertEquals(320f, b.right, eps)
        assertEquals(192.8f, b.top, eps)
        assertEquals(247.2f, b.bottom, eps)
    }

    @Test fun `tiny text still gets a few pixels`() {
        val b = MaskGeometry.paddedQuad(Box(0f, 0f, 20f, 6f).toQuad()).bounds
        assertEquals(-4f, b.left, eps)
        assertEquals(-3f, b.top, eps)
    }

    @Test fun `a rotated word grows along its own direction`() {
        // Word running straight down the page (90°): "sideways" for the text is vertical on the page.
        val q = Quad(tl = Pt(100f, 0f), tr = Pt(100f, 200f), br = Pt(60f, 200f), bl = Pt(60f, 0f))
        val b = MaskGeometry.paddedQuad(q).bounds
        assertEquals(-20f, b.top, eps)      // along the text: 0.5 × 40
        assertEquals(220f, b.bottom, eps)
        assertEquals(52.8f, b.left, eps)    // across the text: 0.18 × 40
        assertEquals(107.2f, b.right, eps)
    }
}
