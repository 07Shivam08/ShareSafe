package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/**
 * Indian IFSC: 4 letters (bank), a literal 0, then 6 alphanumerics (branch), e.g. SBIN0001234.
 * OCR often reads the 0 as 'O'; that variant is accepted only when the branch part contains a digit,
 * so 11-letter capitalised words are never flagged.
 */
class IfscDetector : TextDetector {

    override val region: Region? = Region.IN

    private val pattern = Regex("(?<![A-Za-z0-9])[A-Z]{4}([0O])([A-Z0-9]{6})(?![A-Za-z0-9])")

    override fun detect(index: TextIndex): List<TextMatch> =
        pattern.findAll(index.text).mapNotNull { m ->
            if (m.groupValues[1] == "O" && m.groupValues[2].none { it in '0'..'9' }) return@mapNotNull null
            TextMatch(m.range.first, m.range.last + 1, SensitiveType.IFSC, DetectionSource.FORMAT, "IFSC code format (ABCD0XXXXXX)")
        }.toList()
}
