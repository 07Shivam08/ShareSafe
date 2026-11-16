package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * Phone numbers (fallback for builds without ML Kit entity extraction, and a second opinion otherwise).
 *
 * Format matches (FORMAT, MEDIUM):
 *  - international: +CC followed by groups, e.g. "+49 30 123456", "+1 (415) 555-2671", "+91 98765 43210"
 *  - US: "(415) 555-2671", "415-555-2671", "415.555.2671", "415 555 2671", optional leading "1 "
 *  - India: 10 digits starting 6–9, optional "0" prefix, optional space/dash after 5 digits
 *  - EU national: trunk "0" + 9–11 more digits, grouped or compact ("030 12345678", "06 12 34 56 78")
 * Any other 8–15 digit number is flagged only next to a phone label (KEYWORD, MEDIUM).
 *
 * Every candidate has 8–15 digits, is a whole number (not a slice of a longer digit chain),
 * and is skipped when it looks like money (currency before, '%' after, decimals), a date,
 * or a Luhn-valid card number.
 */
class PhoneDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = null

    private val before = "(?<![A-Za-z0-9+])(?<![0-9][ \\-])"
    private val after = "(?![A-Za-z0-9])(?![ \\-.,][0-9])"
    private val intl = "\\+[1-9][0-9]{0,3}(?:[ \\-]?(?:\\([0-9]{1,4}\\)|[0-9]{1,6}))+"
    private val us = "(?:1[ \\-.])?(?:\\([2-9][0-9]{2}\\) ?|[2-9][0-9]{2}[ \\-.])[0-9]{3}[ \\-.][0-9]{4}"
    private val india = "0?[6-9][0-9]{4}[ \\-]?[0-9]{5}"
    private val euNational = "0[1-9][0-9]{0,4}(?:[ \\-/][0-9]{2,8}){1,4}|0[1-9][0-9]{8,10}"
    private val pattern = Regex("$before(?:$intl|$us|$india|$euNational)$after")
    private val dateLike = Regex("[0-9]{1,4}[ \\-./][0-9]{1,2}[ \\-./][0-9]{2,4}")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (m in pattern.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            if (!plausible(text, s, e)) continue
            if (m.value.startsWith("0") && m.value.count { it in '0'..'9' } < 10) continue
            // "Ref 9876543210", "UTR 7012345678": a reference label right before the number wins,
            // unless a phone label is also nearby.
            if (ReferenceContext.labelledAsReference(index, text, s) && proximity.findNear(index, s, e, KEYWORDS) == null) continue
            out += TextMatch(s, e, SensitiveType.PHONE, DetectionSource.FORMAT, "Phone number format", Confidence.MEDIUM)
        }
        // Label-gated fallback for national formats the patterns above don't know.
        for (chain in DigitChains.find(text)) {
            var s = chain.start
            if (s > 0 && text[s - 1] == '+') s--
            val e = chain.end
            if (out.any { it.start < e && it.end > s }) continue
            if (!DigitChains.isIsolated(text, s, e)) continue
            if (!plausible(text, s, e)) continue
            val kw = proximity.findNear(index, s, e, KEYWORDS) ?: continue
            out += TextMatch(s, e, SensitiveType.PHONE, DetectionSource.KEYWORD, "Phone number · near '$kw'", Confidence.MEDIUM)
        }
        return out.sortedBy { it.start }
    }

    private fun plausible(text: String, s: Int, e: Int): Boolean {
        val value = text.substring(s, e)
        val digits = value.filter { it in '0'..'9' }
        if (digits.length !in 8..15) return false
        if (DigitChains.allSameDigit(digits)) return false
        if (DigitChains.looksLikeAmount(text, s, e)) return false
        if (dateLike.matches(value)) return false
        if (!value.startsWith("+") && digits.length >= 13 && Checksums.luhn(digits)) return false
        return true
    }

    companion object {
        val KEYWORDS = listOf(
            "phone", "phone no", "mobile", "mobile no", "mob", "mob no", "tel", "tel.", "telephone", "cell",
            "contact", "contact no", "call", "whatsapp", "ph", "ph no", "handy", "telefon", "telefono",
            "teléfono", "téléphone", "tél", "portable", "cellulare", "móvil",
        )
    }
}
