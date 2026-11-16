package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.matches
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndiaDetectorsTest {

    private val aadhaar = AadhaarDetector()
    private val pan = PanDetector()
    private val ifsc = IfscDetector()
    private val upi = UpiIdDetector()

    // --- Aadhaar (valid numbers computed with Checksums.verhoeffCheckDigit and a Python reference) ---
    @Test fun `spaced Aadhaar passing Verhoeff is flagged`() {
        val m = matches(aadhaar, "2345 6789 0124").single()
        assertEquals(SensitiveType.AADHAAR, m.type)
        assertEquals(DetectionSource.CHECKSUM, m.source)
        assertEquals("Aadhaar number · passed Verhoeff check", m.reason)
    }

    @Test fun `compact and dashed Aadhaar are flagged`() {
        assertEquals(listOf("498765432102"), found(aadhaar, "UID 498765432102"))
        assertEquals(listOf("8765-4321-0988"), found(aadhaar, "8765-4321-0988"))
    }

    @Test fun `Aadhaar failing Verhoeff without label is not flagged`() =
        assertTrue(found(aadhaar, "2345 6789 0125").isEmpty())

    @Test fun `Aadhaar failing Verhoeff next to label is uncertain`() =
        assertEquals(Confidence.UNCERTAIN, matches(aadhaar, "Aadhaar No.", "2345 6789 0125").single().confidence)

    @Test fun `Aadhaar starting with 0 or 1 is rejected`() {
        val payload = "12345678901"
        val n = payload + Checksums.verhoeffCheckDigit(payload)
        assertTrue(Checksums.verhoeff(n))
        assertTrue(found(aadhaar, n).isEmpty())
    }

    @Test fun `masked Aadhaar is not flagged`() {
        assertTrue(found(aadhaar, "XXXX XXXX 1234").isEmpty())
        assertTrue(found(aadhaar, "Aadhaar XXXX XXXX 0124").isEmpty())
    }

    @Test fun `wrong grouping is not Aadhaar`() =
        assertTrue(found(aadhaar, "234 5678 90124").isEmpty())

    // --- PAN ---
    @Test fun `PAN is flagged`() {
        val m = matches(pan, "PAN: ABCPE1234F").single()
        assertEquals(SensitiveType.PAN, m.type)
        assertEquals(DetectionSource.FORMAT, m.source)
        assertEquals(Confidence.HIGH, m.confidence)
    }

    @Test fun `PAN with invalid holder type letter is rejected`() =
        assertTrue(found(pan, "ABCDE1234F").isEmpty())

    @Test fun `PAN inside a longer token is rejected`() =
        assertTrue(found(pan, "XABCPE1234F ABCPE1234FG").isEmpty())

    @Test fun `PAN with OCR O in digits is accepted`() =
        assertEquals(listOf("AAACB12O4K"), found(pan, "AAACB12O4K"))

    // --- IFSC ---
    @Test fun `IFSC is flagged`() {
        assertEquals(listOf("SBIN0001234"), found(ifsc, "IFSC: SBIN0001234"))
        assertEquals(listOf("KKBK0RTGSMI"), found(ifsc, "KKBK0RTGSMI"))
    }

    @Test fun `IFSC without the fifth-char zero is rejected`() =
        assertTrue(found(ifsc, "SBIN1001234").isEmpty())

    @Test fun `IFSC with O misread is accepted only with digits`() {
        assertEquals(listOf("HDFCO000123"), found(ifsc, "HDFCO000123"))
        assertTrue(found(ifsc, "ABCDOEFGHIJ").isEmpty())
    }

    // --- UPI ---
    @Test fun `UPI IDs with known handles are flagged`() {
        assertEquals(listOf("ravi.kumar@okaxis"), found(upi, "Pay to ravi.kumar@okaxis"))
        assertEquals(listOf("9876543210@ybl"), found(upi, "9876543210@ybl"))
        assertEquals(listOf("shop@paytm"), found(upi, "UPI: shop@paytm."))
    }

    @Test fun `email domain is not a UPI ID`() =
        assertTrue(found(upi, "mail ravi@sbi.co.in or ravi@okaxis.com").isEmpty())

    @Test fun `unknown handle is not a UPI ID`() =
        assertTrue(found(upi, "follow @twitter or name@randombank").isEmpty())
}
