package com.sharesafe.app.domain.text

import kotlin.math.abs

/**
 * Finds where a value starts after a label, the way forms and receipts are laid out:
 *  - same line:  "Login ID : 22233344455", "Student Name : RAHUL VERMA", "Roll No. 1234"
 *  - line below: a label alone on its line ("Deliver to", "Name") with the value directly under it.
 *
 * The label must sit right before the value. A label elsewhere on the same row does not count: on a
 * receipt "Date : 19-Aug-2026" shares a row with "Scholar No.", and the date is not an ID.
 * A label never starts in the middle of a phrase: in "Bank Name: HDFC" the word before "Name" is a
 * letter, so "Name" is not a person-name label there.
 *
 * @param labels alternatives, lower case, regex syntax allowed (e.g. "father(?:'s)? name").
 */
class LabelledValues(labels: List<String>) {

    data class Hit(
        /** The label as written in the text. */
        val label: String,
        /** Offset in TextIndex.text where the value starts. */
        val valueStart: Int,
        /** End of the line holding the value. */
        val lineEnd: Int,
        /** True for "Label : value" on one line; false when the value is on the line below the label. */
        val sameLine: Boolean,
        /** The line holding the value. */
        val line: TextIndex.Line,
    )

    // Longest first, so "student name" wins over "name".
    private val alternatives = labels.sortedByDescending { it.length }.joinToString("|")
    private val inline = Regex(
        "(?iu)(?<![\\p{L}\\d])($alternatives)(?:\\s*(?:no|number)\\b\\.?)?(?:\\s*[:\\-–#]+\\s*|(?<=\\.)\\s+)",
    )
    private val alone = Regex("(?iu)^\\s*($alternatives)(?:\\s*(?:no|number)\\b\\.?)?\\s*[:\\-–#]?\\s*$")

    fun find(index: TextIndex): List<Hit> {
        val out = ArrayList<Hit>()
        for (line in index.lines) {
            // Same line.
            for (m in inline.findAll(line.text)) {
                if (!startsPhrase(line.text, m.range.first)) continue
                val v = m.range.last + 1
                if (v < line.text.length) out += Hit(m.groupValues[1], line.start + v, line.end, sameLine = true, line = line)
            }
            // Label alone on its OCR line: the value is the piece right of it on the same row
            // ("Father Name :" | "PETER BECKER"), or else the line directly below.
            val a = alone.find(line.text) ?: continue
            val right = lineRightOf(index, line)
            if (right != null) {
                out += Hit(a.groupValues[1], right.start, right.end, sameLine = true, line = right)
                continue
            }
            val below = lineBelow(index, line) ?: continue
            out += Hit(a.groupValues[1], below.start, below.end, sameLine = false, line = below)
        }
        return out
    }

    /**
     * The line a wrapped "Label : value" continues on: directly below, starting at the label line's
     * left edge, not a "Label :" line itself, and closer than the document's normal row spacing:
     * wrapped lines of one value sit tighter than separate rows ("Student Name : TOM" / "BECKER",
     * but not "Father Name : SURESH KUMAR VERMA" / "TUITION FEE").
     */
    fun continuation(index: TextIndex, hit: Hit): TextIndex.Line? {
        if (!hit.sameLine) return null
        val next = lineBelow(index, hit.line) ?: return null
        if (':' in next.text) return null
        val v = hit.line.bounds
        val gapBelow = next.bounds.top - v.bottom
        val rowGap = lineAbove(index, hit.line)?.let { v.top - it.bounds.bottom }?.takeIf { it > 0f }
        val tight = if (rowGap != null) gapBelow <= 0.75f * rowGap else gapBelow <= 1.0f * v.height
        return next.takeIf { tight }
    }

    /** The nearest line above, overlapping horizontally: tells this document's row spacing. */
    private fun lineAbove(index: TextIndex, line: TextIndex.Line): TextIndex.Line? {
        val b = line.bounds
        return index.lines.filter { o ->
            val ob = o.bounds
            o.index != line.index && ob.bottom <= b.top + 0.3f * b.height &&
                minOf(b.right, ob.right) - maxOf(b.left, ob.left) > 0f
        }.maxByOrNull { it.bounds.bottom }
    }

    /** The label is the start of the line, or follows a non-letter (a value like "…231158 Login ID"). */
    private fun startsPhrase(text: String, at: Int): Boolean {
        var i = at - 1
        while (i >= 0 && text[i] == ' ') i--
        return i < 0 || !text[i].isLetter()
    }

    private fun lineRightOf(index: TextIndex, label: TextIndex.Line): TextIndex.Line? {
        val b = label.bounds
        val h = maxOf(b.height, 1f)
        return index.lines.filter { o ->
            val ob = o.bounds
            val overlap = minOf(b.bottom, ob.bottom) - maxOf(b.top, ob.top)
            o.index != label.index && overlap >= 0.5f * minOf(b.height, ob.height) &&
                ob.left >= b.right - 0.5f * h && ob.left <= b.right + 4f * h
        }.minByOrNull { it.bounds.left }
    }

    private fun lineBelow(index: TextIndex, label: TextIndex.Line): TextIndex.Line? {
        val b = label.bounds
        val h = maxOf(b.height, 1f)
        return index.lines.filter { o ->
            val gap = o.bounds.top - b.bottom
            o.index != label.index && gap >= -0.3f * h && gap <= 1.6f * h && abs(o.bounds.left - b.left) <= 2f * h
        }.minByOrNull { it.bounds.top }
    }
}
