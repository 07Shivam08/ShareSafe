package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/**
 * Plain email regex. In the full build ML Kit entity extraction also finds emails; this is the
 * fallback for the airgapped build that ships no entity model.
 */
class EmailDetector : TextDetector {

    override val region: Region? = null

    private val pattern = Regex(
        "(?<![A-Za-z0-9._%+\\-])[A-Za-z0-9][A-Za-z0-9._%+\\-]{0,63}@[A-Za-z0-9](?:[A-Za-z0-9\\-]{0,62}[A-Za-z0-9])?" +
            "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9\\-]{0,62}[A-Za-z0-9])?)*\\.[A-Za-z]{2,24}(?![A-Za-z0-9\\-]|\\.[A-Za-z0-9])",
    )

    override fun detect(index: TextIndex): List<TextMatch> =
        pattern.findAll(index.text).map { m ->
            TextMatch(m.range.first, m.range.last + 1, SensitiveType.EMAIL, DetectionSource.FORMAT, "Email address format")
        }.toList()
}
