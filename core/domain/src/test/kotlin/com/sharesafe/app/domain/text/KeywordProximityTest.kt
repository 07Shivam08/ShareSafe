package com.sharesafe.app.domain.text

import com.sharesafe.app.domain.Fixtures
import com.sharesafe.app.domain.Fixtures.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordProximityTest {

    private val kws = listOf("account", "a/c")

    private fun valueRange(idx: TextIndex, value: String): Pair<Int, Int> {
        val s = idx.text.indexOf(value)
        return s to s + value.length
    }

    private fun near(idx: TextIndex, value: String, p: KeywordProximity = KeywordProximity()): String? {
        val (s, e) = valueRange(idx, value)
        return p.findNear(idx, s, e, kws)
    }

    @Test fun `label before value on the same line`() {
        assertEquals("a/c", near(Fixtures.index("A/c:1234567890"), "1234567890"))
    }

    @Test fun `label after value on the same line`() {
        val p = KeywordProximity()
        val idx = Fixtures.index("482913 is your OTP")
        assertTrue(p.isNear(idx, 0, 6, listOf("otp")))
    }

    @Test fun `label on a separate OCR line in the same row`() {
        val idx = Fixtures.index(at("Account", 0, 3), at("1234567890", 30, 3))
        assertEquals("account", near(idx, "1234567890"))
    }

    @Test fun `label directly above the value`() {
        val idx = Fixtures.index(at("Account", 0, 0), at("1234567890", 0, 1))
        assertEquals("account", near(idx, "1234567890"))
    }

    @Test fun `label two rows above is not counted by default`() {
        val idx = Fixtures.index(at("Account", 0, 0), at("Something else", 40, 1), at("1234567890", 0, 2))
        assertNull(near(idx, "1234567890"))
    }

    @Test fun `label far above is not counted`() {
        val idx = Fixtures.index(at("Account", 0, 0), at("1234567890", 0, 6))
        assertNull(near(idx, "1234567890"))
    }

    @Test fun `linesAbove is configurable`() {
        val idx = Fixtures.index(at("Account", 0, 0), at("1234567890", 0, 2))
        assertNull(near(idx, "1234567890", KeywordProximity(linesAbove = 1)))
        assertEquals("account", near(idx, "1234567890", KeywordProximity(linesAbove = 2)))
        val idx3 = Fixtures.index(at("Account", 0, 0), at("1234567890", 0, 3))
        assertNull(near(idx3, "1234567890", KeywordProximity(linesAbove = 2)))
    }

    @Test fun `label below the value is not counted`() {
        val idx = Fixtures.index(at("1234567890", 0, 0), at("Account", 0, 1))
        assertNull(near(idx, "1234567890"))
    }

    @Test fun `label above but far to the side is not counted`() {
        val idx = Fixtures.index(at("Account", 80, 0), at("1234567890", 0, 1))
        assertNull(near(idx, "1234567890"))
    }

    @Test fun `keywords match on word boundaries only`() {
        val p = KeywordProximity()
        val idx = Fixtures.index("barcode 123456")
        assertFalse(p.isNear(idx, 8, 14, listOf("code")))
        val idx2 = Fixtures.index("Code: 123456")
        assertTrue(p.isNear(idx2, 6, 12, listOf("code")))
    }

    @Test fun `empty index finds nothing`() {
        val idx = TextIndex(com.sharesafe.app.domain.model.OcrPage(emptyList(), 10, 10))
        assertNull(KeywordProximity().findNear(idx, 0, 0, kws))
    }
}
