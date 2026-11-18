package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorRegistryTest {

    @Test fun `no regions gives only global detectors`() {
        val ds = DetectorRegistry.detectorsFor(emptySet())
        assertTrue(ds.all { it.region == null })
        assertTrue(ds.any { it is CardNumberDetector })
        assertTrue(ds.any { it is EmailDetector })
        assertFalse(ds.any { it is IbanDetector })
    }

    @Test fun `regions add their own detectors`() {
        val ds = DetectorRegistry.detectorsFor(setOf(Region.IN))
        assertTrue(ds.any { it is AadhaarDetector })
        assertTrue(ds.any { it is UpiIdDetector })
        assertFalse(ds.any { it is SsnDetector })
        val all = DetectorRegistry.detectorsFor(Region.entries.toSet())
        assertEquals(DetectorRegistry.all().size, all.size)
    }

    @Test fun `identical ranges keep the stronger source`() {
        val a = TextMatch(0, 10, SensitiveType.PHONE, DetectionSource.FORMAT, "p")
        val b = TextMatch(0, 10, SensitiveType.ACCOUNT_NUMBER, DetectionSource.KEYWORD, "a")
        assertEquals(listOf(b), DetectorRegistry.dedupe(listOf(a, b)))
        assertEquals(listOf(b), DetectorRegistry.dedupe(listOf(b, a)))
    }

    @Test fun `account number labelled with A-c wins over phone format`() {
        val idx = Fixtures.index("A/c no 9876543210")
        val m = DetectorRegistry.runAll(idx, emptySet()).single()
        assertEquals(SensitiveType.ACCOUNT_NUMBER, m.type)
    }

    @Test fun `IBAN suppresses weaker matches inside it`() {
        val idx = Fixtures.index("IBAN GB82 WEST 1234 5698 7654 32")
        val ms = DetectorRegistry.runAll(idx, setOf(Region.EU))
        assertEquals(listOf(SensitiveType.IBAN), ms.map { it.type })
    }

    @Test fun `UPI ID suppresses the phone number inside it`() {
        val idx = Fixtures.index("Pay 9876543210@ybl")
        val ms = DetectorRegistry.runAll(idx, setOf(Region.IN))
        assertEquals(listOf(SensitiveType.UPI_ID), ms.map { it.type })
    }

    @Test fun `airgapped build still finds email without ML`() {
        val idx = Fixtures.index("Receipt sent to jane@example.com")
        val ms = DetectorRegistry.runAll(idx, emptySet())
        assertEquals(listOf(SensitiveType.EMAIL), ms.map { it.type })
    }

    @Test fun `full bank screen`() {
        val idx = Fixtures.index(
            "HDFC Bank",
            "Account Number",
            "50100123456789",
            "IFSC: HDFC0001234",
            "Card 4111 1111 1111 1111",
            "Your OTP is 482913",
            "Pin code 560001",
            "Balance ₹1,23,456.00",
        )
        val ms = DetectorRegistry.runAll(idx, setOf(Region.IN))
        val types = ms.map { idx.text.substring(it.start, it.end) to it.type }
        val balanceLine = idx.lines.last()
        assertTrue(types.toString(), ("50100123456789" to SensitiveType.ACCOUNT_NUMBER) in types)
        assertTrue(types.toString(), ("HDFC0001234" to SensitiveType.IFSC) in types)
        assertTrue(types.toString(), ("4111 1111 1111 1111" to SensitiveType.CARD_NUMBER) in types)
        assertTrue(types.toString(), ("482913" to SensitiveType.OTP) in types)
        assertFalse(types.toString(), types.any { it.first.contains("560001") })
        assertFalse(types.toString(), ms.any { it.end > balanceLine.start }) // the amount is never masked
        assertEquals(types.toString(), 4, types.size)
    }

    @Test(timeout = 5000)
    fun `long runs of small numbers do not blow up`() {
        val line = (1..2000).joinToString(" ") { (it % 10).toString() }
        val idx = Fixtures.index(line, line)
        DetectorRegistry.runAll(idx, Region.entries.toSet())
    }

    @Test fun `results are sorted by position`() {
        val idx = Fixtures.index("b@x.com a@y.com")
        val ms = DetectorRegistry.runAll(idx, emptySet())
        assertEquals(listOf(0, 8), ms.map { it.start })
    }
}
