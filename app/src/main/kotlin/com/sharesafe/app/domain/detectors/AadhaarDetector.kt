package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * Aadhaar: 12 digits written as "2345 6789 0124", "2345-6789-0124" or compact, first digit 2–9,
 * Verhoeff-valid. Masked forms ("XXXX XXXX 1234") never have 12 digits, so they are skipped.
 * A Verhoeff failure next to an "Aadhaar" label is still masked as UNCERTAIN.
 */
class AadhaarDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = Region.IN

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (chain in DigitChains.find(text)) {
            if (!DigitChains.isIsolated(text, chain.start, chain.end)) continue
            val gs = chain.groups
            for (i in gs.indices) {
                val last = when {
                    gs[i].length == 12 -> i
                    i + 2 <= gs.lastIndex && gs[i].length == 4 && gs[i + 1].length == 4 && gs[i + 2].length == 4 -> i + 2
                    else -> continue
                }
                val s = gs[i].start
                val e = gs[last].end
                val digits = chain.digits(text, i, last)
                if (digits[0] < '2') continue
                if (DigitChains.allSameDigit(digits)) continue
                // "UPI/226126187573/…" or "Ref 2261 2618 7573": a transaction number that passed by chance.
                val looksLikeReference = ReferenceContext.insidePath(text, s, e) || ReferenceContext.labelledAsReference(index, text, s)
                if (looksLikeReference && proximity.findNear(index, s, e, KEYWORDS) == null) continue
                if (Checksums.verhoeff(digits)) {
                    out += TextMatch(s, e, SensitiveType.AADHAAR, DetectionSource.CHECKSUM, "Aadhaar number · passed Verhoeff check")
                } else {
                    val kw = proximity.findNear(index, s, e, KEYWORDS) ?: continue
                    out += TextMatch(
                        s, e, SensitiveType.AADHAAR, DetectionSource.KEYWORD,
                        "Aadhaar-like number failed Verhoeff — masked because of nearby '$kw'", Confidence.UNCERTAIN,
                    )
                }
            }
        }
        return out
    }

    companion object {
        val KEYWORDS = listOf("aadhaar", "aadhar", "aadhaar no", "aadhaar number", "uid", "uidai", "आधार")
    }
}
