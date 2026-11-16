package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/**
 * US ABA routing number: a stand-alone group of exactly 9 digits, next to a routing label,
 * passing the 3-7-1 checksum. Without a label, 1 in 10 random 9-digit numbers would pass,
 * so the label is required.
 */
class AbaRoutingDetector(private val proximity: KeywordProximity = KeywordProximity()) : TextDetector {

    override val region: Region? = Region.US

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = LookAlikes.normalize(index.text)
        val out = ArrayList<TextMatch>()
        for (chain in DigitChains.find(text)) {
            for (g in chain.groups) {
                if (g.length != 9) continue
                if (!DigitChains.isIsolated(text, g.start, g.end)) continue
                val digits = text.substring(g.start, g.end)
                if (!Checksums.abaRouting(digits)) continue
                val kw = proximity.findNear(index, g.start, g.end, KEYWORDS) ?: continue
                out += TextMatch(
                    g.start, g.end, SensitiveType.ROUTING_NUMBER, DetectionSource.CHECKSUM,
                    "Routing number · passed ABA check (near '$kw')",
                )
            }
        }
        return out
    }

    companion object {
        val KEYWORDS = listOf(
            "routing number", "routing no", "routing", "aba", "rtn", "transit", "transit number", "ach routing",
        )
    }
}
