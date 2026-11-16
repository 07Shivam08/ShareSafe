package com.sharesafe.app.domain.perf

/**
 * What the phone can afford. Chosen once at startup from RAM, then every memory-hungry step
 * (decoding, ML models, previews, output) reads its limits from here instead of guessing.
 *
 * Why RAM and not the Java heap: since Android 8 (our minSdk) bitmap pixels live in native
 * memory, so the real ceiling is the phone's RAM and the low-memory killer, not `memoryClass`.
 */
enum class DeviceTier { LOW, MID, HIGH }

data class DeviceSpecs(
    /** ActivityManager.MemoryInfo.totalMem: a "4 GB" phone reports about 3.5–3.8 GiB. */
    val totalRamBytes: Long,
    /** ActivityManager.isLowRamDevice(): Android Go and similar. */
    val isLowRamDevice: Boolean,
    val cpuCores: Int,
)

data class PerformanceBudget(
    val tier: DeviceTier,
    /** Max pixels of the bitmap handed to the ML models. Covers a 1440×3200 screenshot on every tier. */
    val detectionMaxPixels: Long,
    /** How many ML models may run at the same time (each holds its own native buffers). */
    val mlParallelism: Int,
    /** Long edge of the on-screen preview bitmap in the review screen. */
    val previewMaxLongEdge: Int,
    /** Use RGB_565 (half the memory) for previews. Output is always full ARGB. */
    val previewUseRgb565: Boolean,
    /** How many decoded preview bitmaps to keep around when several images are shared. */
    val previewCacheSize: Int,
    /**
     * Max pixels for the masked output. Screenshots are always far below this; only huge camera
     * photos get reduced, because masking needs one full-size mutable copy in memory.
     */
    val outputMaxPixels: Long,
    /** On-device LLM (PRD FR6, stretch) only on phones with headroom. */
    val llmAllowed: Boolean,
) {
    companion object {
        private const val GIB = 1024L * 1024L * 1024L
        private const val MP = 1_000_000L

        /** Below this reported RAM: 2, 3 and 4 GB phones. */
        const val LOW_TIER_BELOW_BYTES = 9L * GIB / 2 // 4.5 GiB
        /** Below this: 6 GB phones. At or above: 8 GB and more. */
        const val MID_TIER_BELOW_BYTES = 27L * GIB / 4 // 6.75 GiB

        fun tierFor(specs: DeviceSpecs): DeviceTier = when {
            specs.isLowRamDevice -> DeviceTier.LOW
            specs.totalRamBytes <= 0L -> DeviceTier.LOW // unknown: be careful
            specs.totalRamBytes < LOW_TIER_BELOW_BYTES -> DeviceTier.LOW
            specs.totalRamBytes < MID_TIER_BELOW_BYTES -> DeviceTier.MID
            else -> DeviceTier.HIGH
        }

        fun forDevice(specs: DeviceSpecs): PerformanceBudget {
            val cores = specs.cpuCores.coerceAtLeast(1)
            return when (tierFor(specs)) {
                DeviceTier.LOW -> PerformanceBudget(
                    tier = DeviceTier.LOW,
                    detectionMaxPixels = 5 * MP,
                    mlParallelism = 1,
                    previewMaxLongEdge = 1600,
                    previewUseRgb565 = true,
                    previewCacheSize = 1,
                    outputMaxPixels = 16 * MP,
                    llmAllowed = false,
                )
                DeviceTier.MID -> PerformanceBudget(
                    tier = DeviceTier.MID,
                    detectionMaxPixels = 6 * MP,
                    mlParallelism = minOf(2, cores),
                    previewMaxLongEdge = 2048,
                    previewUseRgb565 = false,
                    previewCacheSize = 2,
                    outputMaxPixels = 24 * MP,
                    llmAllowed = false,
                )
                DeviceTier.HIGH -> PerformanceBudget(
                    tier = DeviceTier.HIGH,
                    detectionMaxPixels = 8 * MP,
                    mlParallelism = minOf(3, cores),
                    previewMaxLongEdge = 2560,
                    previewUseRgb565 = false,
                    previewCacheSize = 3,
                    outputMaxPixels = 50 * MP,
                    llmAllowed = true,
                )
            }
        }
    }
}
