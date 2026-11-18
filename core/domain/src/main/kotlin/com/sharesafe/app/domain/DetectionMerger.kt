package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.SensitiveType

/**
 * Several engines often find the same thing (ML Kit says "payment card", the Luhn detector agrees).
 * Users should see ONE box with the strongest label, and all the reasons behind it.
 */
object DetectionMerger {

    private val visualTypes = setOf(
        SensitiveType.FACE, SensitiveType.PAYMENT_QR, SensitiveType.QR_CODE, SensitiveType.BARCODE,
    )

    private fun isVisual(d: Detection) = d.type in visualTypes

    /** Overlap test: IoU ≥ 0.3, or the smaller box is mostly inside the bigger one. */
    fun overlaps(a: Detection, b: Detection): Boolean {
        if (isVisual(a) != isVisual(b)) return false
        val ba = a.bounds; val bb = b.bounds
        if (ba.iou(bb) >= 0.3f) return true
        val small = if (ba.area <= bb.area) ba else bb
        val big = if (small === ba) bb else ba
        return small.coveredBy(big) >= 0.6f
    }

    fun merge(detections: List<Detection>): List<Detection> {
        // Strongest first, so the survivor of each group carries the best label.
        val sorted = detections.sortedWith(
            compareByDescending<Detection> { it.strength }.thenBy { it.confidence.ordinal },
        )
        val out = ArrayList<Detection>()
        for (d in sorted) {
            val i = out.indexOfFirst { overlaps(it, d) }
            if (i < 0) {
                out += d
            } else {
                out[i] = combine(out[i], d)
            }
        }
        return out
    }

    private fun combine(strong: Detection, weak: Detection): Detection {
        val sb = strong.bounds
        // Keep extra geometry only if the weaker detection covers something the strong one doesn't
        // (e.g. ML Kit's address spans three lines, a detector found one of them).
        val extraQuads = weak.quads.filter { it.bounds.coveredBy(sb) < 0.8f }
        return strong.copy(
            quads = strong.quads + extraQuads,
            reasons = (strong.reasons + weak.reasons).distinct(),
            sources = strong.sources + weak.sources,
            confidence = minOf(strong.confidence, weak.confidence), // enum order: HIGH first
            masked = strong.masked || weak.masked,
            text = strong.text ?: weak.text,
        )
    }
}
