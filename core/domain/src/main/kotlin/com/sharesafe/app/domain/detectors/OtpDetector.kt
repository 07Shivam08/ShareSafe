package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * One-time codes: a stand-alone 4–8 digit number ("482913"), optionally split ("123-456",
 * "123 456") or prefixed ("G-123456"), flagged ONLY next to an OTP-style label.
 *
 * "code" alone is a weak label: it is ignored when the label is really "pin code", "zip code",
 * "promo code" etc., unless a strong label ("OTP", "verification", ...) is also nearby.
 * Amounts ("Rs 5000", "₹5000", "50%") are never treated as codes.
 */
class OtpDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = null

    private val pattern = Regex(
        "(?<![A-Za-z0-9./:,\\-])(?<![0-9] )" +
            "((?:[A-Z]{1,3}-)?(?:[0-9]{4,8}|[0-9]{3,4}[ \\-][0-9]{3,4}))" +
            "(?![A-Za-z0-9])(?![.,/:\\- ][0-9])",
    )

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (m in pattern.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            val digits = m.value.filter { it in '0'..'9' }
            if (digits.length !in 4..8) continue
            if (DigitChains.looksLikeAmount(text, s, e)) continue
            val kw = keywordFor(index, s, e) ?: continue
            out += TextMatch(s, e, SensitiveType.OTP, DetectionSource.KEYWORD, "One-time code · near '$kw'")
        }
        return out
    }

    private fun keywordFor(index: TextIndex, s: Int, e: Int): String? {
        // "Pin code 560001" on the value's own line beats an "OTP" label on the line above.
        val own = index.lines[index.lineAt(s)].text.lowercase()
        if (EXCLUDED_LABELS.any { containsWord(own, it) }) return null
        proximity.findNear(index, s, e, STRONG_KEYWORDS)?.let { return it }
        if (proximity.isNear(index, s, e, EXCLUDED_LABELS)) return null
        return proximity.findNear(index, s, e, WEAK_KEYWORDS)
    }

    private fun containsWord(haystack: String, kw: String): Boolean {
        var from = 0
        while (true) {
            val i = haystack.indexOf(kw, from)
            if (i < 0) return false
            val j = i + kw.length
            if ((i == 0 || !haystack[i - 1].isLetterOrDigit()) && (j >= haystack.length || !haystack[j].isLetterOrDigit())) return true
            from = i + 1
        }
    }

    companion object {
        val STRONG_KEYWORDS = listOf(
            "otp", "one-time", "one time", "verification", "verify", "passcode", "do not share",
            "don't share", "don’t share", "never share", "security code", "login code", "auth code",
            "authentication code", "confirmation code", "2fa", "tan", "mtan",
        )
        val WEAK_KEYWORDS = listOf("code")
        val EXCLUDED_LABELS = listOf(
            "pin code", "pincode", "pin-code", "postal code", "postcode", "zip code", "zip", "area code",
            "country code", "promo code", "coupon code", "discount code", "referral code", "hsn code",
            "sac code", "ifsc code", "swift code", "sort code", "branch code", "product code", "item code",
        )
    }
}
