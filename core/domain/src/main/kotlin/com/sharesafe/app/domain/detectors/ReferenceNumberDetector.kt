package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.LabelledValues
import com.sharesafe.app.domain.text.TextIndex

/**
 * Transaction, UTR, reference and order numbers: "Transaction No : 10733900011122", "UTR 4161…",
 * "UPI/154809068112/Grocery". Found so the user can hide them, but masked only when
 * "Hide transaction numbers" is on (Policy): a payment receipt is usually shared to prove the payment.
 */
class ReferenceNumberDetector : TextDetector {

    override val region: Region? = null

    private val values = LabelledValues(LABELS)
    private val token = Regex("[A-Za-z0-9][A-Za-z0-9\\-]*")
    private val upiPath = Regex("(?i)\\bUPI/([0-9]{8,20})(?=/|\\b)")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        val out = ArrayList<TextMatch>()
        for (hit in values.find(index)) {
            val m = token.matchAt(text, hit.valueStart) ?: continue
            val e = minOf(m.range.last + 1, hit.lineEnd)
            if (text.substring(hit.valueStart, e).count(Char::isDigit) < 6) continue
            out += TextMatch(
                hit.valueStart, e, SensitiveType.TRANSACTION_REF, DetectionSource.KEYWORD,
                "Reference number · after '${hit.label.trim()}'", Confidence.MEDIUM,
            )
        }
        for (m in upiPath.findAll(text)) {
            val g = m.groups[1]!!.range
            out += TextMatch(
                g.first, g.last + 1, SensitiveType.TRANSACTION_REF, DetectionSource.FORMAT,
                "UPI transaction number", Confidence.MEDIUM,
            )
        }
        return out.distinctBy { it.start }
    }

    companion object {
        val LABELS = listOf(
            "transaction", "txn", "transaction id", "txn id", "chqno/transaction", "utr", "rrn", "ref",
            "reference", "upi ref", "upi transaction id", "order", "order id", "invoice", "booking id", "pnr",
        )
    }
}
