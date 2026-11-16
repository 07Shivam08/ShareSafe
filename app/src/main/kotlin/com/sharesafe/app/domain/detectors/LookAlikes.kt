package com.sharesafe.app.domain.detectors

/**
 * Length-preserving OCR clean-up for numbers: O/o → 0, I/l/| → 1, and B → 8 when it sits
 * between two digits. The output always has exactly the same length as the input, so match
 * offsets found on the normalised text are valid offsets into TextIndex.text.
 *
 * Only "number-like runs" are touched. A run is a maximal sequence of digits and look-alike
 * characters. It is converted only when:
 *  - it is not glued to a real letter on either side (so "No", "Bill", "SBIN0001234" stay as-is), and
 *  - it already contains a digit ("4lll" → "4111", "1O5" → "105"), or, for a run made only of
 *    look-alikes, there is a digit next to it on both sides (skipping at most one space or dash),
 *    or on one side when the run is at least 3 characters long ("1234 OOOO" → "1234 0000").
 */
object LookAlikes {

    private fun isLookAlike(c: Char) = c == 'O' || c == 'o' || c == 'I' || c == 'l' || c == '|' || c == 'B'

    private fun isDigit(c: Char) = c in '0'..'9'

    private fun inRun(c: Char) = isDigit(c) || isLookAlike(c)

    private fun map(c: Char): Char = when (c) {
        'O', 'o' -> '0'
        'I', 'l', '|' -> '1'
        else -> c
    }

    fun normalize(text: String): String {
        if (text.none { isLookAlike(it) }) return text
        val out = text.toCharArray()
        val n = text.length
        var i = 0
        while (i < n) {
            if (!inRun(text[i])) { i++; continue }
            val s = i
            while (i < n && inRun(text[i])) i++
            val e = i // exclusive
            if (s > 0 && text[s - 1].isLetter()) continue
            if (e < n && text[e].isLetter()) continue
            val hasDigit = (s until e).any { isDigit(text[it]) }
            if (!hasDigit) {
                val left = digitBefore(text, s)
                val right = digitAfter(text, e)
                val ok = (left && right) || ((left || right) && e - s >= 3)
                if (!ok) continue
            }
            for (k in s until e) out[k] = map(text[k])
            // B → 8 only when both neighbours inside the run are digits after mapping.
            for (k in s until e) {
                if (text[k] == 'B' && k > s && k < e - 1 && isDigit(out[k - 1]) && isDigit(out[k + 1])) {
                    out[k] = '8'
                }
            }
        }
        return String(out)
    }

    /** A digit right before [pos], skipping at most one space or dash. */
    private fun digitBefore(t: String, pos: Int): Boolean {
        var p = pos - 1
        if (p >= 0 && (t[p] == ' ' || t[p] == '-')) p--
        return p >= 0 && isDigit(t[p])
    }

    /** A digit at/after [pos], skipping at most one space or dash. */
    private fun digitAfter(t: String, pos: Int): Boolean {
        var p = pos
        if (p < t.length && (t[p] == ' ' || t[p] == '-')) p++
        return p < t.length && isDigit(t[p])
    }
}
