package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.Quad
import kotlin.math.max

/**
 * The exact shape that gets painted for a detection. Shared by the renderer and the benchmark,
 * so the reported leak rate measures the pixels that are really hidden.
 */
object MaskGeometry {
    /** Above and below: covers ascenders/descenders OCR boxes sometimes clip. */
    fun padding(quadHeight: Float): Float = max(3f, quadHeight * 0.18f)

    /**
     * Before and after: OCR word boxes often start or end a few pixels inside the ink. Measured on a
     * Realme 12x: up to ~0.6 × text height short at the left edge (the "(" of "(845) 528-6827").
     */
    fun sidePadding(quadHeight: Float): Float = max(4f, quadHeight * 0.5f)

    fun paddedQuad(q: Quad): Quad {
        val h = q.height.takeIf { it > 0f } ?: q.bounds.height
        return q.padded(along = sidePadding(h), across = padding(h))
    }

    fun paintedBoxes(d: Detection): List<Box> = d.quads.map { paddedQuad(it).bounds }
}
