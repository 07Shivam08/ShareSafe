package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * Passport / national ID / licence numbers. Formats differ per country, so we look for an
 * alphanumeric token of 6–12 characters with at least 3 digits next to an ID label.
 * Tokens matching the Indian passport format (A1234567 — letter, non-zero digit, 5 digits,
 * non-zero digit) or mixing letters and digits get HIGH confidence; all-digit tokens MEDIUM.
 */
class PassportIdDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = null

    private val token = Regex("(?<![A-Za-z0-9])[A-Za-z0-9]{6,12}(?![A-Za-z0-9])")
    private val indianPassport = Regex("[A-PR-WY][1-9][0-9]{5}[1-9]")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        val out = ArrayList<TextMatch>()
        for (m in token.findAll(text)) {
            val v = m.value
            if (v.count { it in '0'..'9' } < 3) continue
            val s = m.range.first
            val e = m.range.last + 1
            // Part of an amount/decimal ("12,345678.00") or a date ("12.05.2025")?
            if (!DigitChains.isIsolated(text, s, e)) continue
            if (DigitChains.looksLikeAmount(text, s, e)) continue
            val isIndianPassport = indianPassport.matches(v)
            val kw = proximity.findNear(index, s, e, KEYWORDS) ?: continue
            val hasLetter = v.any { it.isLetter() }
            val confidence = if (isIndianPassport || hasLetter) Confidence.HIGH else Confidence.MEDIUM
            out += TextMatch(s, e, SensitiveType.PASSPORT_OR_ID, DetectionSource.KEYWORD, "ID number · near '$kw'", confidence)
        }
        return out
    }

    companion object {
        val KEYWORDS = listOf(
            "passport", "passport no", "passport number", "id no", "id number", "id card", "identity card",
            "document no", "document number", "doc no", "licence no", "license no", "licence number",
            "license number", "driving licence", "driver license", "driver's license", "dl no", "epic", "epic no",
            "voter id", "ausweis", "personalausweis", "ausweisnummer", "dni", "nie", "nif", "carta d'identità",
            "carte d'identité", "national id", "nin", "reisepass", "passeport", "pasaporte", "passaporto",
        )
    }
}
