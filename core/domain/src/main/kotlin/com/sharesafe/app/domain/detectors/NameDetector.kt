package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.LabelledValues
import com.sharesafe.app.domain.text.TextIndex

/**
 * People's names, only where a label says it is a person's name: "Student Name : RAHUL VERMA",
 * "Father Name", "Account holder", "Beneficiary", or the first line under "Deliver to".
 * Code cannot tell a name from any other words without such a label (PRD FR6 leaves that to an
 * optional on-device LLM); unlabelled names, like a chat title, are for "Draw box".
 *
 * The value is 1–5 capitalised words (letters, initials, ' . -). It stops at the next "Label :",
 * at '/', ',', '|', or at anything with a digit, so "Bank Name: HDFC" or a date never qualifies.
 */
class NameDetector : TextDetector {

    override val region: Region? = null

    private val values = LabelledValues(LABELS)
    private val word = Regex("\\p{L}[\\p{L}'.\\-]*")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        val out = ArrayList<TextMatch>()
        for (hit in values.find(index)) {
            val end = nameEnd(text, hit.valueStart, hit.lineEnd) ?: continue
            val reason = "Name · after '${hit.label.trim()}'"
            out += TextMatch(hit.valueStart, end, SensitiveType.PERSON_NAME, DetectionSource.KEYWORD, reason, Confidence.MEDIUM)
            // Wrapped: "Student Name : TOM" / "BECKER". The whole next line must be name-shaped.
            if (text.substring(end, hit.lineEnd).isNotBlank()) continue
            val next = values.continuation(index, hit) ?: continue
            val nEnd = nameEnd(text, next.start, next.end, strict = true) ?: continue
            if (text.substring(nEnd, next.end).isBlank()) {
                out += TextMatch(next.start, nEnd, SensitiveType.PERSON_NAME, DetectionSource.KEYWORD, reason, Confidence.MEDIUM)
            }
        }
        return out.distinctBy { it.start }
    }

    /**
     * End offset of a name starting at [s], or null if the text there isn't name-shaped.
     * [strict]: every word must be capitalised (used for a wrapped second line, where a sentence like
     * "Maria will call you" must not pass as the rest of a name).
     */
    private fun nameEnd(text: String, s: Int, lineEnd: Int, strict: Boolean = false): Int? {
        var i = s
        var end = -1
        var capEnd = -1 // end of the leading run of capitalised words
        var words = 0
        var letters = 0
        while (i < lineEnd && words < MAX_WORDS) {
            while (i < lineEnd && text[i] == ' ') i++
            val m = word.matchAt(text, i) ?: break
            // The first word must look like a name ("Rahul", "RAHUL", or OCR's "sURESH"); after it,
            // OCR sometimes lowercases a word ("Rahul sharma"), so any letters-only word continues it.
            if ((words == 0 || strict) && !looksCapitalised(m.value)) break
            val wEnd = m.range.last + 1
            if (wEnd < lineEnd && !text[wEnd].isWhitespace()) break // "Ravi:" / "Ravi2" / "A/c"
            // "SHEKHAR Class : …": the next "Label :" is not part of the name.
            var j = wEnd
            while (j < lineEnd && text[j] == ' ') j++
            if (j < lineEnd && text[j] == ':') break
            words++
            letters += m.value.count(Char::isLetter)
            if (capEnd == end && looksCapitalised(m.value)) capEnd = wEnd
            end = wEnd
            i = wEnd
        }
        if (words == 0 || letters < 3) return null
        // Something name-unlike right after (a digit, '@'): either a sentence ran on ("Maria will call
        // at 5": keep the capitalised "Maria"), or it is not a name line at all ("97 Hauptstrasse").
        if (!nameUnlikeAfter(text, end, lineEnd)) return end
        return if (capEnd in (s + 1) until end) capEnd else null
    }

    private fun nameUnlikeAfter(text: String, from: Int, lineEnd: Int): Boolean {
        var k = from
        while (k < lineEnd && text[k] == ' ') k++
        return k < lineEnd && (text[k].isDigit() || text[k] == '@')
    }

    private fun looksCapitalised(w: String): Boolean {
        val letters = w.filter(Char::isLetter)
        return letters.isNotEmpty() && (letters[0].isUpperCase() || letters.count(Char::isUpperCase) * 10 >= letters.length * 6)
    }

    companion object {
        private const val MAX_WORDS = 5
        private const val PERSON = "(?:student|father|mother|husband|wife|spouse|guardian|parent|applicant|" +
            "candidate|customer|patient|employee|member|insured|nominee|payee|payer|sender|receiver|" +
            "account holder|card ?holder|holder|beneficiary|full|first|last|your|account|depositor|passenger|guest)" +
            "(?:'s)? name"
        val LABELS = listOf(
            "name", PERSON, "account holder", "card ?holder", "beneficiary", "nominee", "payee",
            "deliver(?:ing)? to", "ship to", "bill to", "s/o", "d/o", "w/o", "c/o",
        )
    }
}
