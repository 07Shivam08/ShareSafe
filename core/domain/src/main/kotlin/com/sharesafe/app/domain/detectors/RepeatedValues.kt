package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch

/**
 * A value found once is hidden everywhere it appears. Receipts and forms repeat details without
 * labels ("Remark : Academic Fee / RAHUL VERMA / 22233344455 /"); hiding the labelled copy
 * and leaving the repeat would leak it anyway.
 *
 * Only whole-word repeats of values with at least [MIN_LENGTH] characters count, and a person's name
 * needs two words (a lone first name like "Maria" is too common to chase across the image).
 */
object RepeatedValues {

    private const val MIN_LENGTH = 5

    fun extend(text: String, matches: List<TextMatch>): List<TextMatch> {
        val out = ArrayList(matches)
        for ((m, value) in values(text, matches)) {
            if (value.length < MIN_LENGTH) continue
            if (m.type == SensitiveType.PERSON_NAME && ' ' !in value) continue
            // Words may be split by any whitespace (a name can wrap in one place and not in another).
            val pattern = Regex(value.split(' ').joinToString("\\s+") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
            for (r in pattern.findAll(text)) {
                val i = r.range.first
                val e = r.range.last + 1
                if (!wholeWord(text, i, e) || out.any { it.start < e && it.end > i }) continue
                out += m.copy(start = i, end = e, reason = "${m.type.label} · same as found elsewhere in this image")
            }
        }
        return out.sortedWith(compareBy<TextMatch> { it.start }.thenBy { it.end })
    }

    /**
     * Each match's value, plus wrapped names joined back together: "Student Name : TOM" + "BECKER"
     * (two name matches with only a line break between them) is also looked for as "TOM BECKER".
     */
    private fun values(text: String, matches: List<TextMatch>): List<Pair<TextMatch, String>> {
        val sorted = matches.sortedBy { it.start }
        val out = sorted.mapNotNull { m ->
            text.substring(m.start, m.end).trim().takeIf { '\n' !in it }?.let { m to it }
        }.toMutableList()
        for ((a, b) in sorted.zipWithNext()) {
            if (a.type != SensitiveType.PERSON_NAME || b.type != SensitiveType.PERSON_NAME) continue
            val gap = text.substring(a.end, b.start)
            if (gap.isBlank() && gap.count { it == '\n' } == 1) {
                out += a to "${text.substring(a.start, a.end).trim()} ${text.substring(b.start, b.end).trim()}"
            }
        }
        return out
    }

    private fun wholeWord(text: String, s: Int, e: Int): Boolean =
        (s == 0 || !text[s - 1].isLetterOrDigit()) && (e == text.length || !text[e].isLetterOrDigit())
}
