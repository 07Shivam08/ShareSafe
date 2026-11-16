package com.sharesafe.app.domain.bench

import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Category

/** A hand-labelled sensitive item in a test image. */
data class LabelItem(val category: Category, val box: Box)

/** A box the app decided to mask. */
data class MaskItem(val category: Category, val box: Box)

data class StageTimings(
    val decodeMs: Long = 0, val ocrMs: Long = 0, val entityMs: Long = 0,
    val detectorsMs: Long = 0, val visualMs: Long = 0, val totalMs: Long = 0,
)

data class ImageResult(
    val name: String,
    val holdout: Boolean,
    val labels: List<LabelItem>,
    val masks: List<MaskItem>,
    val timings: StageTimings,
)

data class CategoryScore(val category: Category, val labels: Int, val found: Int, val masks: Int, val correctMasks: Int) {
    val recall get() = if (labels == 0) Double.NaN else found.toDouble() / labels
    val precision get() = if (masks == 0) Double.NaN else correctMasks.toDouble() / masks
}

data class Summary(
    val images: Int,
    val labels: Int,
    val leaked: Int,
    val masks: Int,
    val falseMasks: Int,
    val perCategory: List<CategoryScore>,
    val avgTimings: StageTimings,
) {
    val recall get() = if (labels == 0) Double.NaN else (labels - leaked).toDouble() / labels
    val leakRate get() = if (labels == 0) Double.NaN else leaked.toDouble() / labels
    val precision get() = if (masks == 0) Double.NaN else (masks - falseMasks).toDouble() / masks
    val falseMasksPerImage get() = if (images == 0) Double.NaN else falseMasks.toDouble() / images
}

/**
 * PRD section 8 matching rules:
 *  - a label counts as found when the masks together cover ≥ 90% of its box (any mask category:
 *    what matters for a leak is whether the pixels are hidden);
 *  - a mask is correct when ≥ 50% of its area lies on labelled items.
 * Coverage is measured on a sample grid, which handles overlapping masks without double counting.
 */
object Metrics {
    const val FOUND_COVERAGE = 0.9
    const val CORRECT_MASK_OVERLAP = 0.5
    private const val GRID = 24

    fun coverage(target: Box, by: List<Box>): Double {
        if (target.isEmpty) return 0.0
        val relevant = by.filter { it.intersectionArea(target) > 0f }
        if (relevant.isEmpty()) return 0.0
        var hit = 0
        for (i in 0 until GRID) for (j in 0 until GRID) {
            val x = target.left + (i + 0.5f) * target.width / GRID
            val y = target.top + (j + 0.5f) * target.height / GRID
            if (relevant.any { x >= it.left && x <= it.right && y >= it.top && y <= it.bottom }) hit++
        }
        return hit.toDouble() / (GRID * GRID)
    }

    fun isFound(label: LabelItem, masks: List<MaskItem>) = coverage(label.box, masks.map { it.box }) >= FOUND_COVERAGE

    /**
     * A mask is correct when most of it lies on labelled items, OR when it hides most of one labelled
     * item. The second rule matters for short items (a 4-digit OTP): the safety padding makes the
     * mask much bigger than the digits, yet it is clearly hiding something real.
     */
    fun isCorrect(mask: MaskItem, labels: List<LabelItem>) =
        coverage(mask.box, labels.map { it.box }) >= CORRECT_MASK_OVERLAP ||
            labels.any { coverage(it.box, listOf(mask.box)) >= CORRECT_MASK_OVERLAP }

    fun summarize(results: List<ImageResult>): Summary {
        var labels = 0; var leaked = 0; var masks = 0; var falseMasks = 0
        val lab = HashMap<Category, Int>(); val fnd = HashMap<Category, Int>()
        val msk = HashMap<Category, Int>(); val cor = HashMap<Category, Int>()
        for (r in results) {
            for (l in r.labels) {
                labels++; lab.merge(l.category, 1, Int::plus)
                if (isFound(l, r.masks)) fnd.merge(l.category, 1, Int::plus) else leaked++
            }
            for (m in r.masks) {
                masks++; msk.merge(m.category, 1, Int::plus)
                if (isCorrect(m, r.labels)) cor.merge(m.category, 1, Int::plus) else falseMasks++
            }
        }
        val cats = (lab.keys + msk.keys).sortedBy { it.ordinal }
        val n = results.size.coerceAtLeast(1)
        return Summary(
            images = results.size, labels = labels, leaked = leaked, masks = masks, falseMasks = falseMasks,
            perCategory = cats.map { CategoryScore(it, lab[it] ?: 0, fnd[it] ?: 0, msk[it] ?: 0, cor[it] ?: 0) },
            avgTimings = StageTimings(
                decodeMs = results.sumOf { it.timings.decodeMs } / n,
                ocrMs = results.sumOf { it.timings.ocrMs } / n,
                entityMs = results.sumOf { it.timings.entityMs } / n,
                detectorsMs = results.sumOf { it.timings.detectorsMs } / n,
                visualMs = results.sumOf { it.timings.visualMs } / n,
                totalMs = results.sumOf { it.timings.totalMs } / n,
            ),
        )
    }
}
