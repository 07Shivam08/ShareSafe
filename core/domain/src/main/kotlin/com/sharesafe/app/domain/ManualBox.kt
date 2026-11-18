package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Pt

/**
 * A box drawn with a finger is rough: it clips the first or last letters, or the tops of a line.
 * Snapping grows it to cover every OCR word it touches, so "draw roughly over the name" hides the
 * whole name. It never shrinks what was drawn (drawing over a photo or a signature still works).
 */
object ManualBox {

    /** Share of a word that must lie inside the drawn box for the word to be pulled in. */
    private const val MIN_WORD_OVERLAP = 0.3f

    fun snap(drawn: Box, words: List<Box>): Box {
        var out = drawn
        for (w in words) {
            val cx = (w.left + w.right) / 2f
            val cy = (w.top + w.bottom) / 2f
            val touched = w.coveredBy(drawn) >= MIN_WORD_OVERLAP || drawn.contains(Pt(cx, cy))
            if (touched) out = out.union(w)
        }
        return out
    }
}
