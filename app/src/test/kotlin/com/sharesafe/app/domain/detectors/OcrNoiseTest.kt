package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.index
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Exact OCR strings from the on-device benchmark (LowRam4G emulator, ML Kit, serif and monospace
 * fonts). Each one leaked or was wrongly masked before; these keep the fixes in place.
 */
class OcrNoiseTest {

    private fun all(vararg lines: String) =
        index(*lines).let { idx -> DetectorRegistry.runAll(idx, Region.entries.toSet()).map { it.type to idx.text.substring(it.start, it.end) } }

    // ---- email ----
    @Test fun `perfectly read email with long TLD`() =
        assertTrue(all("rahul.s88@inbox.example").contains(SensitiveType.EMAIL to "rahul.s88@inbox.example"))

    @Test fun `space after the dot before the TLD`() =
        assertEquals(listOf("jcarter@example. com"), found(EmailDetector(), "jcarter@example. com"))

    @Test fun `space before the at sign`() =
        assertEquals(listOf("m.rossi @mail.test"), found(EmailDetector(), "m.rossi @mail.test"))

    @Test fun `dropped underscore splits the local part`() =
        assertEquals(listOf("lena f@mail.test"), found(EmailDetector(), "lena f@mail.test"))

    @Test fun `label word before an email is not swallowed`() {
        assertEquals(listOf("m.rossi @inbox.example"), found(EmailDetector(), "or mail m.rossi @inbox.example"))
        assertEquals(listOf("asha@x.com"), found(EmailDetector(), "email asha@x.com"))
    }

    @Test fun `next sentence after an email is not swallowed`() =
        assertEquals(listOf("asha@x.com"), found(EmailDetector(), "Write to asha@x.com. Next time call"))

    @Test fun `capitalised word before an email is not swallowed`() =
        assertEquals(listOf("asha@x.com"), found(EmailDetector(), "Hi asha@x.com"))

    // ---- IFSC ----
    @Test fun `IFSC with lowercase o zeros in the branch code`() =
        assertTrue(found(IfscDetector(), "IFSC ICICoo61303").isNotEmpty())

    @Test fun `IFSC with a dropped character is still masked next to its label`() =
        assertEquals(listOf("UTIBO61041"), found(IfscDetector(), "IFSC UTIBO61041"))

    @Test fun `ten letter-digit word without IFSC label is left alone`() =
        assertTrue(found(IfscDetector(), "Code UTIBO61041").isEmpty())

    // ---- IBAN ----
    @Test fun `IBAN with check digits read as o`() =
        assertTrue(found(IbanDetector(), "FRo2 2690 0829 3720 7042 6506 130").isNotEmpty())

    // ---- Aadhaar ----
    @Test fun `12-digit UPI reference is not an Aadhaar`() =
        assertTrue(all("UPI/226126187573/Grocery").none { it.first == SensitiveType.AADHAAR })

    @Test fun `phone number written as a UPI handle stays masked`() =
        assertTrue(all("UPI: 9876543210").any { it.first == SensitiveType.PHONE })

    @Test fun `real Aadhaar next to its label is still found`() =
        assertTrue(all("Aadhaar No.", "2345 6789 0124").any { it.first == SensitiveType.AADHAAR })
}
