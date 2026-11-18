package com.sharesafe.app.domain

import com.sharesafe.app.domain.detectors.TextDetector
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.OcrBlock
import com.sharesafe.app.domain.model.OcrLine
import com.sharesafe.app.domain.model.OcrPage
import com.sharesafe.app.domain.model.OcrWord
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/**
 * Builds OCR pages on a monospace grid so pixel assertions are exact:
 * every character is [CHAR_W] px wide, glyphs are [GLYPH_H] px tall, rows are [ROW_PITCH] px apart
 * (row r spans y = r*ROW_PITCH .. r*ROW_PITCH + GLYPH_H, like a typical app screen with line spacing).
 */
object Fixtures {
    const val CHAR_W = 10f
    const val GLYPH_H = 20f
    const val ROW_PITCH = 40f

    data class Placed(val text: String, val col: Int, val row: Float)

    fun at(text: String, col: Int, row: Int) = Placed(text, col, row.toFloat())

    /** Fractional rows: e.g. 1.6 puts a wrapped line closer than a normal row. */
    fun at(text: String, col: Int, row: Double) = Placed(text, col, row.toFloat())

    /** Each [Placed] becomes one OCR line in its own block; words keep their exact grid columns. */
    fun page(vararg lines: Placed): OcrPage {
        val blocks = lines.map { p ->
            val words = ArrayList<OcrWord>()
            var i = 0
            while (i < p.text.length) {
                if (p.text[i] == ' ') { i++; continue }
                val s = i
                while (i < p.text.length && p.text[i] != ' ') i++
                val left = (p.col + s) * CHAR_W
                val right = (p.col + i) * CHAR_W
                val top = p.row * ROW_PITCH
                words += OcrWord(p.text.substring(s, i), Box(left, top, right, top + GLYPH_H).toQuad())
            }
            OcrBlock(listOf(OcrLine(words)))
        }
        return OcrPage(blocks, 1080, 2400)
    }

    /** One OCR line per string, row = position in the list, starting at column 0. */
    fun page(vararg lines: String): OcrPage =
        page(*lines.mapIndexed { i, s -> Placed(s, 0, i.toFloat()) }.toTypedArray())

    fun index(vararg lines: String) = TextIndex(page(*lines))

    fun index(vararg lines: Placed) = TextIndex(page(*lines))

    /** Runs [detector] and returns the matched substrings. */
    fun found(detector: TextDetector, vararg lines: String): List<String> {
        val idx = index(*lines)
        return detector.detect(idx).map { idx.text.substring(it.start, it.end) }
    }

    fun matches(detector: TextDetector, vararg lines: String): List<TextMatch> = detector.detect(index(*lines))
}
