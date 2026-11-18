package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/** Region packs from the PRD. A detector with region == null runs everywhere. */
enum class Region(val label: String) { US("United States"), EU("Europe"), IN("India") }

/** Plain-code detector over OCR text. Must be pure Kotlin and must not match across '\n'. */
interface TextDetector {
    val region: Region?
    fun detect(index: TextIndex): List<TextMatch>
}
