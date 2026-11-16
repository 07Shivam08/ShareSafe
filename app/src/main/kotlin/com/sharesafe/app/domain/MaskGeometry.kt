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
    /** Padding around each text quad: covers ascenders/descenders OCR boxes sometimes clip. */
    fun padding(quadHeight: Float): Float = max(3f, quadHeight * 0.18f)

    fun paddedQuad(q: Quad): Quad = q.padded(padding(q.bounds.height))

    fun paintedBoxes(d: Detection): List<Box> = d.quads.map { paddedQuad(it).bounds }
}
