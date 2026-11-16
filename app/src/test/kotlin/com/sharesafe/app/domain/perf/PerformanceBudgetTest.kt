package com.sharesafe.app.domain.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceBudgetTest {

    private fun specs(gib: Double, lowRam: Boolean = false, cores: Int = 8) =
        DeviceSpecs((gib * 1024 * 1024 * 1024).toLong(), lowRam, cores)

    @Test fun `4 GB phone reporting 3_7 GiB is LOW tier`() =
        assertEquals(DeviceTier.LOW, PerformanceBudget.tierFor(specs(3.7)))

    @Test fun `3 GB phone is LOW tier`() =
        assertEquals(DeviceTier.LOW, PerformanceBudget.tierFor(specs(2.8)))

    @Test fun `6 GB phone reporting 5_6 GiB is MID tier`() =
        assertEquals(DeviceTier.MID, PerformanceBudget.tierFor(specs(5.6)))

    @Test fun `8 GB phone reporting 7_4 GiB is HIGH tier`() =
        assertEquals(DeviceTier.HIGH, PerformanceBudget.tierFor(specs(7.4)))

    @Test fun `Android Go flag forces LOW even with more RAM`() =
        assertEquals(DeviceTier.LOW, PerformanceBudget.tierFor(specs(6.0, lowRam = true)))

    @Test fun `unknown RAM is treated as LOW`() =
        assertEquals(DeviceTier.LOW, PerformanceBudget.tierFor(DeviceSpecs(0, false, 8)))

    @Test fun `LOW tier runs one ML model at a time and never the LLM`() {
        val b = PerformanceBudget.forDevice(specs(3.7))
        assertEquals(1, b.mlParallelism)
        assertFalse(b.llmAllowed)
        assertTrue(b.previewUseRgb565)
    }

    @Test fun `every tier can detect on a full 1440x3200 screenshot without downscaling`() {
        for (gib in listOf(2.0, 3.7, 5.6, 11.0)) {
            val b = PerformanceBudget.forDevice(specs(gib))
            assertTrue("tier ${b.tier}", b.detectionMaxPixels >= 1440L * 3200L)
            assertTrue("tier ${b.tier}", b.outputMaxPixels >= 1440L * 3200L)
        }
    }

    @Test fun `parallelism never exceeds core count`() {
        val b = PerformanceBudget.forDevice(specs(11.0, cores = 2))
        assertEquals(2, b.mlParallelism)
    }
}
