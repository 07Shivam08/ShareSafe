package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * Payment card numbers: 13–19 digits with optional single space/dash separators, Luhn-valid,
 * starting with a payment-card industry digit (2–6 or 8).
 * Already-masked numbers ("**** **** **** 1234", "XXXX 1234", "•••• 1234") never have enough
 * digits in one chain, so they are skipped naturally.
 *
 * If Luhn fails (e.g. an OCR misread) but a 15/16-digit number sits next to a card label,
 * it is still masked with UNCERTAIN confidence.
 */
class CardNumberDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = null

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (chain in DigitChains.find(text)) {
            if (!DigitChains.isIsolated(text, chain.start, chain.end)) continue
            if (chain.digitCount() < 13) continue
            val taken = ArrayList<IntRange>()
            for ((from, to) in chain.subRanges(13, 19)) {
                val count = chain.digitCount(from, to)
                val s = chain.groups[from].start
                val e = chain.groups[to].end
                if (taken.any { s < it.last && e > it.first }) continue
                val digits = chain.digits(text, from, to)
                if (DigitChains.allSameDigit(digits)) continue
                if (digits[0] !in CARD_FIRST_DIGITS) continue
                if (Checksums.luhn(digits)) {
                    // 1 in 10 bank account numbers pass Luhn too. For lengths other than the common
                    // 15/16, an account label (and no card label) means it's an account number.
                    if (count !in 15..16 &&
                        proximity.isNear(index, s, e, AccountNumberDetector.KEYWORDS) &&
                        !proximity.isNear(index, s, e, KEYWORDS)
                    ) continue
                    taken += s..e
                    out += TextMatch(s, e, SensitiveType.CARD_NUMBER, DetectionSource.CHECKSUM, "Card number · passed Luhn check")
                }
            }
            if (taken.isEmpty() && chain.digitCount() in 15..16 && !DigitChains.allSameDigit(chain.digits(text))) {
                val kw = proximity.findNear(index, chain.start, chain.end, KEYWORDS)
                if (kw != null) {
                    out += TextMatch(
                        chain.start, chain.end, SensitiveType.CARD_NUMBER, DetectionSource.KEYWORD,
                        "Card-like number failed Luhn — masked because of nearby '$kw'", Confidence.UNCERTAIN,
                    )
                }
            }
        }
        return out
    }

    companion object {
        /**
         * Major industry identifier: payment cards start with 2 (Mastercard 2-series), 3 (Amex, Diners, JCB),
         * 4 (Visa), 5 (Mastercard, Maestro), 6 (Discover, RuPay, UnionPay, Maestro) or 8 (RuPay 81/82).
         */
        private const val CARD_FIRST_DIGITS = "234568"

        val KEYWORDS = listOf(
            "card no", "card number", "card", "debit", "credit", "visa", "mastercard", "master card",
            "amex", "american express", "rupay", "maestro", "discover", "karte", "carte", "tarjeta",
        )
    }
}
