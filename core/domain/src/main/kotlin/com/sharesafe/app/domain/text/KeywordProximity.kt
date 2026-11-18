package com.sharesafe.app.domain.text

import com.sharesafe.app.domain.model.Box
import kotlin.math.max
import kotlin.math.min

/**
 * "Is one of these labels near this value?" Screens put labels either on the same row
 * ("A/c no: 1234…", or a label on the left and the value on the right as separate OCR lines)
 * or on the line just above the value. We check geometry, not just OCR order, because ML Kit
 * often puts a label and its value in different blocks.
 *
 * @param linesAbove how many text lines above the value still count (configurable, default 1).
 */
class KeywordProximity(private val linesAbove: Int = 1) {

    fun isNear(index: TextIndex, start: Int, end: Int, keywords: List<String>): Boolean =
        findNear(index, start, end, keywords) != null

    /** Returns the keyword that was found, or null. */
    fun findNear(index: TextIndex, start: Int, end: Int, keywords: List<String>): String? {
        if (index.lines.isEmpty()) return null
        val li = index.lineAt(start)
        val line = index.lines[li]

        // 1) Same OCR line, text before the value (and a little after, e.g. "1234 is your OTP").
        val before = index.text.substring(line.start, start.coerceIn(line.start, line.end))
        val after = index.text.substring(end.coerceIn(line.start, line.end), line.end)
        firstKeyword(before, keywords)?.let { return it }
        firstKeyword(after, keywords)?.let { return it }

        val valueBox = index.boundsFor(start, end) ?: line.bounds
        val h = max(valueBox.height, 1f)

        for (other in index.lines) {
            if (other.index == li) continue
            val ob = other.bounds
            val hit = sameRow(valueBox, ob) || isAbove(valueBox, ob, h)
            if (hit) firstKeyword(other.text, keywords)?.let { return it }
        }
        return null
    }

    /** Vertical overlap of at least half the smaller height: label and value side by side. */
    private fun sameRow(v: Box, o: Box): Boolean {
        val overlap = min(v.bottom, o.bottom) - max(v.top, o.top)
        return overlap >= 0.5f * min(v.height, o.height)
    }

    /** Label sits above the value, within [linesAbove] line heights, and horizontally close. */
    private fun isAbove(v: Box, o: Box, lineHeight: Float): Boolean {
        if (o.bottom > v.top + lineHeight * 0.3f) return false // not above
        val gap = v.top - o.bottom
        if (gap > lineHeight * (0.8f + 1.6f * linesAbove)) return false
        // Horizontally overlapping, or left edges roughly aligned.
        val hOverlap = min(v.right, o.right) - max(v.left, o.left)
        val leftAligned = kotlin.math.abs(v.left - o.left) < max(v.width, o.width)
        return hOverlap > 0f || leftAligned
    }

    private fun firstKeyword(s: String, keywords: List<String>): String? {
        if (s.isEmpty()) return null
        val lower = s.lowercase()
        return keywords.firstOrNull { kw -> containsWord(lower, kw.lowercase()) }
    }

    /** Keyword match on word boundaries so "code" doesn't match "barcode"... but "otp" matches "OTP:". */
    private fun containsWord(haystack: String, kw: String): Boolean {
        var from = 0
        while (true) {
            val i = haystack.indexOf(kw, from)
            if (i < 0) return false
            val okLeft = i == 0 || !haystack[i - 1].isLetterOrDigit()
            val j = i + kw.length
            val okRight = j >= haystack.length || !haystack[j].isLetterOrDigit()
            if (okLeft && okRight) return true
            from = i + 1
        }
    }
}
