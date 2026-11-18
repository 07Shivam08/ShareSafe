package com.sharesafe.app.domain.text

import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.OcrPage
import com.sharesafe.app.domain.model.Quad

/**
 * The core mapping of the project: OCR words → one searchable string, with every character
 * offset traceable back to pixels.
 *
 * - Words in a line are joined with ONE space; lines are joined with '\n'.
 *   Detector regexes must never cross '\n' (use `[ -]`, not `\s`).
 * - [quadsFor] turns any [start, end) range of [text] into pixel quads, one per line touched,
 *   cutting partial words proportionally (e.g. "A/c:1234567890" → only the digits).
 */
class TextIndex(page: OcrPage) {

    data class Line(val index: Int, val start: Int, val end: Int, val text: String, val bounds: Box) {
        val height get() = bounds.height
    }

    private data class Word(val start: Int, val end: Int, val line: Int, val quad: Quad)

    val text: String
    val lines: List<Line>
    private val words: List<Word>

    /** Every OCR word's box, in image pixels (used to snap hand-drawn boxes to whole words). */
    val wordBoxes: List<Box> get() = words.map { it.quad.bounds }

    init {
        val sb = StringBuilder()
        val lineList = ArrayList<Line>()
        val wordList = ArrayList<Word>()
        val ocrLines = page.lines.filter { l -> l.words.any { it.text.isNotBlank() } }
        ocrLines.forEachIndexed { li, line ->
            if (li > 0) sb.append('\n')
            val lineStart = sb.length
            var first = true
            for (w in line.words) {
                val t = w.text.trim()
                if (t.isEmpty()) continue
                if (!first) sb.append(' ')
                first = false
                val ws = sb.length
                sb.append(t)
                wordList += Word(ws, sb.length, li, w.quad)
            }
            val bounds = line.words.filter { it.text.isNotBlank() }
                .map { it.quad.bounds }.reduce { a, b -> a.union(b) }
            lineList += Line(li, lineStart, sb.length, sb.substring(lineStart, sb.length), bounds)
        }
        text = sb.toString()
        lines = lineList
        words = wordList
    }

    /** Index of the line containing [offset] (a '\n' belongs to the line before it). */
    fun lineAt(offset: Int): Int {
        var lo = 0; var hi = lines.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val l = lines[mid]
            when {
                offset < l.start -> hi = mid - 1
                offset > l.end -> lo = mid + 1
                else -> return mid
            }
        }
        return lo.coerceIn(0, lines.lastIndex.coerceAtLeast(0))
    }

    /** Pixel quads covering text[start, end). One quad per line the range touches. */
    fun quadsFor(start: Int, end: Int): List<Quad> {
        if (end <= start) return emptyList()
        val byLine = LinkedHashMap<Int, MutableList<Quad>>()
        for (w in words) {
            if (w.end <= start || w.start >= end) continue
            val len = (w.end - w.start).toFloat()
            val a = maxOf(start, w.start); val b = minOf(end, w.end)
            val slice = if (a == w.start && b == w.end) w.quad
            else w.quad.slice((a - w.start) / len, (b - w.start) / len)
            byLine.getOrPut(w.line) { ArrayList() } += slice
        }
        return byLine.values.map { qs -> if (qs.size == 1) qs[0] else Quad.span(qs.first(), qs.last()) }
    }

    fun boundsFor(start: Int, end: Int): Box? =
        quadsFor(start, end).map { it.bounds }.reduceOrNull { a, b -> a.union(b) }
}
