package com.sharesafe.app.domain

import com.sharesafe.app.domain.bench.ImageResult
import com.sharesafe.app.domain.bench.LabelItem
import com.sharesafe.app.domain.bench.MaskItem
import com.sharesafe.app.domain.bench.Metrics
import com.sharesafe.app.domain.bench.StageTimings
import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.png.PngInspector
import com.sharesafe.app.domain.png.PngStreamInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class PngAndMetricsTest {

    private fun png(vararg chunks: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
        for (c in chunks) {
            val data = ByteArray(if (c == "IEND") 0 else 5) { 7 }
            out.write(byteArrayOf(0, 0, 0, data.size.toByte()))
            out.write(c.toByteArray(Charsets.US_ASCII))
            out.write(data)
            out.write(byteArrayOf(0, 0, 0, 0)) // CRC (not checked)
        }
        return out.toByteArray()
    }

    @Test fun `clean PNG has no metadata`() {
        val p = png("IHDR", "IDAT", "IEND")
        assertEquals(listOf("IHDR", "IDAT", "IEND"), PngInspector.chunkTypes(p))
        assertFalse(PngInspector.hasMetadata(p))
        assertFalse(PngStreamInspector.hasMetadata(p.inputStream()))
    }

    @Test fun `EXIF chunk (GPS lives here) is detected`() {
        val p = png("IHDR", "eXIf", "IDAT", "IEND")
        assertTrue(PngInspector.hasMetadata(p))
        assertTrue(PngStreamInspector.hasMetadata(p.inputStream()))
    }

    @Test fun `text and time chunks are detected`() {
        assertEquals(listOf("tEXt", "tIME"), PngInspector.metadataChunks(png("IHDR", "tEXt", "tIME", "IDAT", "IEND")))
    }

    @Test fun `colour profile chunks are not personal metadata`() =
        assertFalse(PngInspector.hasMetadata(png("IHDR", "sRGB", "gAMA", "IDAT", "IEND")))

    @Test fun `non-PNG is rejected`() {
        assertFalse(PngInspector.isPng(byteArrayOf(1, 2, 3)))
    }

    private val label = LabelItem(Category.CARD, Box(0f, 0f, 100f, 20f))

    @Test fun `label covered 95 percent is found, 80 percent is a leak`() {
        assertTrue(Metrics.isFound(label, listOf(MaskItem(Category.CARD, Box(0f, 0f, 95f, 20f)))))
        assertFalse(Metrics.isFound(label, listOf(MaskItem(Category.CARD, Box(0f, 0f, 80f, 20f)))))
    }

    @Test fun `padded mask over a short OTP still counts as correct`() {
        val otp = LabelItem(Category.OTP, Box(522f, 262f, 615f, 293f))
        val padded = MaskItem(Category.OTP, Box(510f, 250f, 627f, 305f)) // label is only ~45% of this
        assertTrue(Metrics.isCorrect(padded, listOf(otp)))
        assertFalse(Metrics.isCorrect(MaskItem(Category.OTP, Box(700f, 250f, 800f, 300f)), listOf(otp)))
    }

    @Test fun `two overlapping masks together can cover a label`() =
        assertTrue(Metrics.isFound(label, listOf(MaskItem(Category.CARD, Box(0f, 0f, 60f, 20f)), MaskItem(Category.CARD, Box(50f, 0f, 100f, 20f)))))

    @Test fun `summary counts leaks, false masks and per-category recall`() {
        val r = ImageResult(
            "a.png", false,
            labels = listOf(label, LabelItem(Category.OTP, Box(0f, 100f, 50f, 120f))),
            masks = listOf(MaskItem(Category.CARD, Box(-2f, -2f, 102f, 22f)), MaskItem(Category.CONTACT, Box(300f, 300f, 400f, 320f))),
            timings = StageTimings(totalMs = 800),
        )
        val s = Metrics.summarize(listOf(r))
        assertEquals(2, s.labels)
        assertEquals(1, s.leaked)
        assertEquals(0.5, s.leakRate, 1e-9)
        assertEquals(1, s.falseMasks)
        assertEquals(0.5, s.precision, 1e-9)
        assertEquals(1.0, s.perCategory.first { it.category == Category.CARD }.recall, 1e-9)
        assertEquals(800, s.avgTimings.totalMs)
    }
}
