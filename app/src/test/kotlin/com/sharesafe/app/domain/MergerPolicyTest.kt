package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.Detection
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergerPolicyTest {

    private fun det(id: String, type: SensitiveType, box: Box, src: DetectionSource, conf: Confidence = Confidence.HIGH) =
        Detection(id, type, listOf(box.toQuad()), listOf("$type via $src"), setOf(src), conf)

    @Test fun `ML card and Luhn card on the same digits become one box with the checksum label`() {
        val ml = det("a", SensitiveType.PHONE, Box(10f, 10f, 200f, 30f), DetectionSource.ML_ENTITY, Confidence.MEDIUM)
        val luhn = det("b", SensitiveType.CARD_NUMBER, Box(12f, 10f, 198f, 30f), DetectionSource.CHECKSUM)
        val out = DetectionMerger.merge(listOf(ml, luhn))
        assertEquals(1, out.size)
        assertEquals(SensitiveType.CARD_NUMBER, out[0].type)
        assertEquals(2, out[0].reasons.size)
        assertTrue(DetectionSource.ML_ENTITY in out[0].sources)
    }

    @Test fun `separate items stay separate`() {
        val a = det("a", SensitiveType.EMAIL, Box(0f, 0f, 100f, 20f), DetectionSource.FORMAT)
        val b = det("b", SensitiveType.PHONE, Box(0f, 100f, 100f, 120f), DetectionSource.FORMAT)
        assertEquals(2, DetectionMerger.merge(listOf(a, b)).size)
    }

    @Test fun `a face is never merged with overlapping text`() {
        val face = det("a", SensitiveType.FACE, Box(0f, 0f, 100f, 100f), DetectionSource.ML_FACE)
        val text = det("b", SensitiveType.EMAIL, Box(10f, 40f, 90f, 60f), DetectionSource.FORMAT)
        assertEquals(2, DetectionMerger.merge(listOf(face, text)).size)
    }

    @Test fun `multi-line address keeps the extra lines when merged with a one-line hit`() {
        val addr = Detection(
            "a", SensitiveType.ADDRESS,
            listOf(Box(0f, 0f, 200f, 20f).toQuad(), Box(0f, 30f, 200f, 50f).toQuad()),
            listOf("addr"), setOf(DetectionSource.ML_ENTITY), Confidence.MEDIUM,
        )
        val phone = det("b", SensitiveType.PHONE, Box(0f, 0f, 200f, 20f), DetectionSource.KEYWORD)
        val out = DetectionMerger.merge(listOf(addr, phone))
        assertEquals(1, out.size)
        assertEquals(2, out[0].quads.size)
    }

    @Test fun `payment QR is masked even when the QR category is off`() {
        val s = RedactionSettings(enabledCategories = emptySet())
        assertTrue(Policy.shouldMask(SensitiveType.PAYMENT_QR, s))
        assertFalse(Policy.shouldMask(SensitiveType.QR_CODE, s))
    }

    @Test fun `faces are off by default, cards on`() {
        val s = RedactionSettings()
        assertFalse(Policy.shouldMask(SensitiveType.FACE, s))
        assertTrue(Policy.shouldMask(SensitiveType.CARD_NUMBER, s))
        assertTrue(Category.FACE !in s.enabledCategories)
    }

    @Test fun `amounts follow their own toggle`() {
        assertFalse(Policy.shouldMask(SensitiveType.MONEY, RedactionSettings()))
        assertTrue(Policy.shouldMask(SensitiveType.MONEY, RedactionSettings(maskAmounts = true)))
    }

    @Test fun `manual boxes are always masked`() =
        assertTrue(Policy.shouldMask(SensitiveType.MANUAL, RedactionSettings(enabledCategories = emptySet())))
}
