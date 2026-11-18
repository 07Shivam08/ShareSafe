package com.sharesafe.app.domain

import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.SensitiveType

enum class MaskStyle(val label: String) { BLACK("Solid black"), BRAND("Solid colour"), LABELLED("Solid with label") }

data class RedactionSettings(
    val regions: Set<Region> = Region.entries.toSet(),
    val enabledCategories: Set<Category> = DEFAULT_CATEGORIES,
    val maskStyle: MaskStyle = MaskStyle.BLACK,
    val showDetails: Boolean = false,
    val historyEnabled: Boolean = true,
    val maskAmounts: Boolean = false,
    val maskTracking: Boolean = true,
    /** Transaction / UTR / order numbers. Off by default: a payment receipt is usually shared to show them. */
    val maskReferences: Boolean = false,
    val onboardingDone: Boolean = false,
) {
    companion object {
        /** Faces are off by default (chat screenshots are full of profile photos). */
        val DEFAULT_CATEGORIES = Category.entries.toSet() - Category.FACE
    }
}

/** Decides which detections start masked. The user can still flip any box on the review screen. */
object Policy {

    fun shouldMask(type: SensitiveType, settings: RedactionSettings): Boolean = when (type) {
        SensitiveType.PAYMENT_QR -> true // always (PRD FR5)
        SensitiveType.MANUAL -> true
        SensitiveType.MONEY -> settings.maskAmounts
        SensitiveType.TRACKING_NUMBER -> settings.maskTracking
        SensitiveType.TRANSACTION_REF -> settings.maskReferences
        else -> type.category in settings.enabledCategories
    }

    fun apply(detections: List<Detection>, settings: RedactionSettings): List<Detection> =
        detections.map { it.copy(masked = shouldMask(it.type, settings)) }
}
