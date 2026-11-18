package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * Bank account numbers have no checksum we can rely on, so a 9–18 digit number is flagged ONLY
 * when an account label sits on the same row or just above it. Amounts (currency symbol before,
 * decimals) and numbers glued to letters (e.g. "XXXXXX1234", already masked) are skipped.
 */
class AccountNumberDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = null

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (chain in DigitChains.find(text)) {
            if (!DigitChains.isIsolated(text, chain.start, chain.end)) continue
            if (DigitChains.looksLikeAmount(text, chain.start, chain.end)) continue
            val candidates = if (chain.digitCount() in 9..18) {
                listOf(chain.start to chain.end)
            } else {
                chain.groups.filter { it.length in 9..18 }.map { it.start to it.end }
            }
            for ((s, e) in candidates) {
                val digits = text.substring(s, e).filter { it in '0'..'9' }
                if (DigitChains.allSameDigit(digits)) continue
                val kw = proximity.findNear(index, s, e, KEYWORDS) ?: continue
                out += TextMatch(s, e, SensitiveType.ACCOUNT_NUMBER, DetectionSource.KEYWORD, "Account number · near '$kw'")
            }
        }
        return out
    }

    companion object {
        val KEYWORDS = listOf(
            "a/c", "a/c no", "a/c no.", "ac no", "acc no", "acc", "account", "account no", "account number",
            "acct", "acct no", "bank account", "beneficiary account", "konto", "kontonummer", "konto-nr",
            "conto", "numero conto", "numero di conto", "compte", "numéro de compte", "cuenta",
            "número de cuenta", "rekening", "rekeningnummer",
        )
    }
}
