package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex

/** All plain-code detectors, filtered by the user's enabled region packs. */
object DetectorRegistry {

    fun all(proximity: KeywordProximity = KeywordProximity()): List<TextDetector> = listOf(
        // Global
        CardNumberDetector(proximity),
        AccountNumberDetector(proximity),
        OtpDetector(proximity),
        PassportIdDetector(proximity),
        EmailDetector(),
        PhoneDetector(proximity),
        AddressDetector(),
        // Labelled values (forms, receipts, ID cards)
        LabelledIdDetector(),
        NameDetector(),
        ReferenceNumberDetector(),
        // EU
        IbanDetector(proximity),
        // US
        AbaRoutingDetector(proximity),
        SsnDetector(proximity),
        // India
        AadhaarDetector(proximity),
        PanDetector(),
        IfscDetector(proximity),
        UpiIdDetector(),
    )

    fun detectorsFor(regions: Set<Region>, proximity: KeywordProximity = KeywordProximity()): List<TextDetector> =
        all(proximity).filter { it.region == null || it.region in regions }

    /**
     * Runs every enabled detector and cleans up the raw hits:
     *  - identical ranges collapse to one match, keeping the stronger [DetectionSource]
     *    (ties keep the higher confidence, then the detector listed first);
     *  - a match lying entirely inside a different, at-least-as-strong match is dropped
     *    (e.g. a "phone" slice inside a checksum-valid IBAN).
     * Partially overlapping matches are kept; merging their boxes is the pipeline's job.
     * Finally every repeat of a found value is added ([RepeatedValues]).
     */
    fun runAll(index: TextIndex, regions: Set<Region>, proximity: KeywordProximity = KeywordProximity()): List<TextMatch> {
        val raw = detectorsFor(regions, proximity).flatMap { it.detect(index) }
        return RepeatedValues.extend(index.text, dedupe(raw))
    }

    fun dedupe(matches: List<TextMatch>): List<TextMatch> {
        val best = LinkedHashMap<Pair<Int, Int>, TextMatch>()
        for (m in matches) {
            val key = m.start to m.end
            val cur = best[key]
            if (cur == null || stronger(m, cur)) best[key] = m
        }
        val unique = best.values.toList()
        return unique.filter { m ->
            unique.none { o ->
                o !== m && o.start <= m.start && o.end >= m.end && (o.end - o.start) > (m.end - m.start) &&
                    o.source.strength >= m.source.strength
            }
        }.sortedWith(compareBy<TextMatch> { it.start }.thenBy { it.end })
    }

    private fun stronger(a: TextMatch, b: TextMatch): Boolean {
        if (a.source.strength != b.source.strength) return a.source.strength > b.source.strength
        return a.confidence.ordinal < b.confidence.ordinal
    }
}
