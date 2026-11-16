package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/**
 * Indian PAN: ABCDE1234F. 4th letter is the holder type (P person, C company, H HUF, F firm,
 * A AOP, T trust, B BOI, L local authority, J artificial juridical person, G government, K krish).
 * The 4 digits tolerate OCR look-alikes (O→0, I/l/|→1) as long as at least 2 are real digits.
 */
class PanDetector : TextDetector {

    override val region: Region? = Region.IN

    private val pattern = Regex("(?<![A-Za-z0-9])[A-Z]{3}[ABCFGHLJPTK][A-Z]([0-9OIl|]{4})[A-Z](?![A-Za-z0-9])")

    override fun detect(index: TextIndex): List<TextMatch> =
        pattern.findAll(index.text).mapNotNull { m ->
            val digitsPart = m.groupValues[1]
            if (digitsPart.count { it in '0'..'9' } < 2) return@mapNotNull null
            TextMatch(m.range.first, m.range.last + 1, SensitiveType.PAN, DetectionSource.FORMAT, "PAN format (ABCDE1234F)")
        }.toList()
}
