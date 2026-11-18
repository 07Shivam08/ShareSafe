package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * ML Kit's entity model is a second opinion, not the judge. It reads text without the screen's
 * labels, so on the benchmark it called transaction references ("Ref 5756843843"), UPI paths and
 * order/ID numbers "phone numbers".
 *
 * - Phone: [PhoneDetector] already finds well-formatted numbers with context rules, so a phone span
 *   that comes only from ML Kit is kept just when a phone label ("Mobile", "Call", "Tel"…) is nearby.
 * - Address: on the benchmark ML Kit added no addresses beyond [AddressDetector], only false boxes on
 *   bare place names ("Koramangala" next to "Branch"). A town or area name alone isn't a private
 *   address, so a span is kept when it has a digit (house number, postcode) or an address label.
 * Other entity types (email, money…) pass through unchanged.
 */
object EntityGate {

    private val proximity = KeywordProximity()
    private val addressLabels = KeywordProximity(linesAbove = 3)

    fun keep(index: TextIndex, start: Int, end: Int, type: SensitiveType): Boolean = when (type) {
        SensitiveType.PHONE -> proximity.findNear(index, start, end, PhoneDetector.KEYWORDS) != null
        SensitiveType.ADDRESS -> index.text.substring(start, end).any(Char::isDigit) ||
            addressLabels.findNear(index, start, end, AddressDetector.LABELS) != null
        else -> true
    }
}
