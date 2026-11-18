package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.text.TextIndex

/**
 * Transaction / order / reference numbers are not personal data, but they look like phone numbers
 * and (by chance, 1 in 10) pass the Aadhaar checksum. Found on the benchmark: "Ref 5904587889",
 * "UPI/226126187573/Grocery".
 */
object ReferenceContext {

    private val LABEL_BEFORE = Regex(
                // Not "upi": "UPI: 9876543210" is usually a phone-number UPI handle and must stay masked.
        "(?:^|[^a-z])(?:ref|reference|txn|transaction|utr|rrn|order|invoice|inv|booking|pnr|awb|tracking)" +
            "(?:[ .]*(?:no|id|number|#))?[ .:#/\\-]*$",
    )

    /** The words right before [s] on the same line are a reference/transaction label. */
    fun labelledAsReference(index: TextIndex, text: String, s: Int): Boolean {
        val line = index.lines.getOrNull(index.lineAt(s)) ?: return false
        val before = text.substring(line.start, s.coerceIn(line.start, line.end)).lowercase()
        return LABEL_BEFORE.containsMatchIn(before)
    }

    /** The number is a path segment like "UPI/123456789012/Grocery". */
    fun insidePath(text: String, s: Int, e: Int): Boolean =
        text.getOrNull(s - 1) == '/' || text.getOrNull(e) == '/'
}
