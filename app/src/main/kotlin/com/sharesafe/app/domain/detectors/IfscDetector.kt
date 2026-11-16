package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * Indian IFSC: 4 letters (bank), a literal 0, then 6 alphanumerics (branch), e.g. SBIN0001234.
 *
 * OCR noise: the 0s are often read as 'O' or, with serif old-style figures, as a lowercase 'o'
 * ("UTIBo261041", "ICICoo61303"). Those variants are accepted only when the branch part also
 * contains a digit, so 11-letter capitalised words are never flagged.
 * If OCR drops or adds a character, a bank-code-shaped token right next to an "IFSC" label is
 * still masked, marked UNCERTAIN.
 */
class IfscDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = Region.IN

    private val pattern = Regex("(?<![A-Za-z0-9])[A-Z]{4}([0Oo])([A-Z0-9o]{6})(?![A-Za-z0-9])")
    private val loose = Regex("(?<![A-Za-z0-9])[A-Z]{4}[A-Za-z0-9]{5,8}(?![A-Za-z0-9])")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        val out = ArrayList<TextMatch>()
        for (m in pattern.findAll(text)) {
            val branchHasDigit = m.groupValues[2].any { it in '0'..'9' }
            if (m.groupValues[1] != "0" && !branchHasDigit) continue
            if (m.groupValues[2].contains('o') && !branchHasDigit) continue
            out += TextMatch(m.range.first, m.range.last + 1, SensitiveType.IFSC, DetectionSource.FORMAT, "IFSC code format (ABCD0XXXXXX)")
        }
        for (m in loose.findAll(text)) {
            val s = m.range.first; val e = m.range.last + 1
            if (out.any { it.start < e && it.end > s }) continue
            if (m.value.count { it in '0'..'9' } < 3) continue // needs to look like a code, not a word
            val kw = proximity.findNear(index, s, e, KEYWORDS) ?: continue
            out += TextMatch(
                s, e, SensitiveType.IFSC, DetectionSource.KEYWORD,
                "IFSC-like code (OCR may have misread it) · next to '$kw'", Confidence.UNCERTAIN,
            )
        }
        return out
    }

    companion object {
        val KEYWORDS = listOf("ifsc", "ifsc code", "ifs code")
    }
}
