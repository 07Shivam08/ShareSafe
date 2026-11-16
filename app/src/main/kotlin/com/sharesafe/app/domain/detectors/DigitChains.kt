package com.sharesafe.app.domain.detectors

/**
 * Shared number scanning for the detectors.
 *
 * A [DigitChain] is a maximal sequence of digit groups joined by exactly one space or dash,
 * e.g. "4111 1111 1111 1111" or "2345-6789-0124". Chains never cross '\n'. Working on whole
 * chains (instead of free regexes) is what keeps a 16-digit window from being cut out of a
 * 20-digit number: candidates are either the whole chain or a run of whole groups.
 */
internal data class DigitGroup(val start: Int, val end: Int) {
    val length get() = end - start
}

internal class DigitChain(val groups: List<DigitGroup>) {
    val start get() = groups.first().start
    val end get() = groups.last().end

    fun digitCount(from: Int = 0, to: Int = groups.lastIndex): Int =
        (from..to).sumOf { groups[it].length }

    /** Digits only of groups [from]..[to] (inclusive). */
    fun digits(text: String, from: Int = 0, to: Int = groups.lastIndex): String {
        val sb = StringBuilder()
        for (g in from..to) sb.append(text, groups[g].start, groups[g].end)
        return sb.toString()
    }

    /**
     * Runs of whole groups holding [minDigits]..[maxDigits] digits, as (from, to) index pairs,
     * most digits first, then leftmost first. Linear in chain length for bounded [maxDigits].
     */
    fun subRanges(minDigits: Int, maxDigits: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Triple<Int, Int, Int>>()
        for (i in groups.indices) {
            var count = 0
            for (j in i..groups.lastIndex) {
                count += groups[j].length
                if (count > maxDigits) break
                if (count >= minDigits) out += Triple(i, j, count)
            }
        }
        return out.sortedWith(compareByDescending<Triple<Int, Int, Int>> { it.third }.thenBy { it.first })
            .map { it.first to it.second }
    }
}

internal object DigitChains {

    private fun isDigit(c: Char) = c in '0'..'9'

    fun find(text: String): List<DigitChain> {
        val chains = ArrayList<DigitChain>()
        var current = ArrayList<DigitGroup>()
        var i = 0
        val n = text.length
        while (i < n) {
            if (!isDigit(text[i])) { i++; continue }
            val s = i
            while (i < n && isDigit(text[i])) i++
            val g = DigitGroup(s, i)
            val prev = current.lastOrNull()
            if (prev != null && g.start - prev.end == 1 && (text[prev.end] == ' ' || text[prev.end] == '-')) {
                current.add(g)
            } else {
                if (current.isNotEmpty()) chains += DigitChain(current)
                current = arrayListOf(g)
            }
        }
        if (current.isNotEmpty()) chains += DigitChain(current)
        return chains
    }

    /**
     * True when [start, end) is a free-standing number: not glued to a letter or digit,
     * and not part of a decimal / thousands-separated amount ("1,234.56", "12.50").
     */
    fun isIsolated(text: String, start: Int, end: Int): Boolean {
        if (start > 0) {
            val b = text[start - 1]
            if (b.isLetterOrDigit()) return false
            if ((b == '.' || b == ',') && start >= 2 && isDigit(text[start - 2])) return false
        }
        if (end < text.length) {
            val a = text[end]
            if (a.isLetterOrDigit()) return false
            if ((a == '.' || a == ',') && end + 1 < text.length && isDigit(text[end + 1])) return false
        }
        return true
    }

    private val CURRENCY_SYMBOLS = setOf('₹', '$', '€', '£', '¥')
    private val CURRENCY_WORDS = listOf("rs", "rs.", "inr", "usd", "eur", "gbp")

    /** A currency symbol/word directly before [start] (spaces allowed) or a '%' right after [end]. */
    fun looksLikeAmount(text: String, start: Int, end: Int): Boolean {
        var p = start - 1
        while (p >= 0 && text[p] == ' ') p--
        if (p >= 0 && text[p] in CURRENCY_SYMBOLS) return true
        if (p >= 0) {
            val lineStart = text.lastIndexOf('\n', p) + 1
            val before = text.substring(maxOf(lineStart, p - 3), p + 1).lowercase()
            for (w in CURRENCY_WORDS) {
                if (before.endsWith(w)) {
                    val wStart = p + 1 - w.length
                    if (wStart == 0 || !text[wStart - 1].isLetter()) return true
                }
            }
        }
        var q = end
        while (q < text.length && text[q] == ' ') q++
        return q < text.length && text[q] == '%'
    }

    fun allSameDigit(digits: String) = digits.isNotEmpty() && digits.all { it == digits[0] }
}
