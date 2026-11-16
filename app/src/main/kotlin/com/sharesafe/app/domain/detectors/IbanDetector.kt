package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * IBAN: 2-letter country + 2 check digits + BBAN, written compact or in groups of 4.
 * We consume exactly the country's registered length (single spaces between characters
 * allowed), then require mod-97 == 1. If the shape is right but mod-97 fails and an
 * "IBAN" label is nearby, mask it as UNCERTAIN (likely an OCR misread).
 */
class IbanDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = Region.EU

    private val start = Regex("(?<![A-Za-z0-9])[A-Z]{2}[0-9]{2}")

    override fun detect(index: TextIndex): List<TextMatch> {
        val raw = index.text
        val norm = LookAlikes.normalize(raw)
        val out = ArrayList<TextMatch>()
        val seen = HashSet<Int>()
        for (m in start.findAll(raw)) {
            val s = m.range.first
            if (!seen.add(s)) continue
            val cc = raw.substring(s, s + 2).uppercase()
            val len = Checksums.IBAN_LENGTHS[cc] ?: continue
            val e = consume(raw, s, len) ?: continue
            val compact = raw.substring(s, e).filter { it != ' ' }
            val compactNorm = norm.substring(s, e).filter { it != ' ' }
            if (Checksums.ibanMod97(compact) || Checksums.ibanMod97(compactNorm)) {
                out += TextMatch(s, e, SensitiveType.IBAN, DetectionSource.CHECKSUM, "IBAN · passed mod-97 check")
            } else {
                val kw = proximity.findNear(index, s, e, KEYWORDS)
                if (kw != null) {
                    out += TextMatch(
                        s, e, SensitiveType.IBAN, DetectionSource.KEYWORD,
                        "IBAN-like number failed mod-97 — masked because of nearby '$kw'", Confidence.UNCERTAIN,
                    )
                }
            }
        }
        return out
    }

    /**
     * Collects exactly [len] alphanumerics starting at [s], allowing one space between characters.
     * Returns the exclusive end offset, or null if the text ends early or the IBAN runs on longer.
     */
    private fun consume(t: String, s: Int, len: Int): Int? {
        var p = s
        var count = 0
        while (count < len) {
            if (p >= t.length) return null
            val c = t[p]
            if (c.isLetterOrDigit() && c.code < 128) {
                count++; p++
            } else if (c == ' ' && count > 0 && p + 1 < t.length && t[p + 1].isLetterOrDigit()) {
                p++
            } else {
                return null
            }
        }
        if (p < t.length && t[p].isLetterOrDigit()) return null // longer than the country allows
        return p
    }

    companion object {
        val KEYWORDS = listOf("iban", "iban no", "iban number")
    }
}
