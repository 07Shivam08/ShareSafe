package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * US Social Security number.
 * - "AAA-GG-SSSS" (dashes) on its own → FORMAT, HIGH.
 * - "AAA GG SSSS" (spaces) on its own → FORMAT, MEDIUM (spaces are weaker evidence).
 * - Either form, or 9 bare digits, next to "SSN" / "Social Security" → KEYWORD, HIGH.
 * Always enforces: area not 000/666/900–999, group not 00, serial not 0000.
 */
class SsnDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = Region.US

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (chain in DigitChains.find(text)) {
            if (!DigitChains.isIsolated(text, chain.start, chain.end)) continue
            val gs = chain.groups
            // Look for 3-2-4 group runs, or single 9-digit groups.
            for (i in gs.indices) {
                if (i + 2 <= gs.lastIndex && gs[i].length == 3 && gs[i + 1].length == 2 && gs[i + 2].length == 4) {
                    val s = gs[i].start
                    val e = gs[i + 2].end
                    val sep1 = text[gs[i].end]
                    val sep2 = text[gs[i + 1].end]
                    if (sep1 != sep2) continue
                    val wholeChain = i == 0 && i + 2 == gs.lastIndex
                    val digits = chain.digits(text, i, i + 2)
                    if (!validParts(digits)) continue
                    val kw = proximity.findNear(index, s, e, KEYWORDS)
                    when {
                        kw != null -> out += TextMatch(s, e, SensitiveType.SSN, DetectionSource.KEYWORD, "SSN · near '$kw'")
                        // Without a label, accept only a stand-alone number, never a slice of a longer one.
                        !wholeChain -> Unit
                        sep1 == '-' -> out += TextMatch(s, e, SensitiveType.SSN, DetectionSource.FORMAT, "SSN format (AAA-GG-SSSS)")
                        else -> out += TextMatch(
                            s, e, SensitiveType.SSN, DetectionSource.FORMAT, "SSN format (AAA GG SSSS)", Confidence.MEDIUM,
                        )
                    }
                } else if (gs[i].length == 9 && gs.size == 1) {
                    val g = gs[i]
                    val digits = text.substring(g.start, g.end)
                    if (!validParts(digits)) continue
                    val kw = proximity.findNear(index, g.start, g.end, KEYWORDS) ?: continue
                    out += TextMatch(g.start, g.end, SensitiveType.SSN, DetectionSource.KEYWORD, "SSN · near '$kw'")
                }
            }
        }
        return out
    }

    companion object {
        val KEYWORDS = listOf("ssn", "social security", "social security number", "social security no", "ss#", "ss no")

        /** [digits] is 9 digits AAAGGSSSS. */
        fun validParts(digits: String): Boolean {
            if (digits.length != 9) return false
            val area = digits.substring(0, 3).toInt()
            val group = digits.substring(3, 5).toInt()
            val serial = digits.substring(5, 9).toInt()
            if (area == 0 || area == 666 || area >= 900) return false
            if (group == 0 || serial == 0) return false
            return true
        }
    }
}
