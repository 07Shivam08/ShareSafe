package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.matches
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactDetectorsTest {

    private val email = EmailDetector()
    private val phone = PhoneDetector()

    // --- Email (airgapped fallback) ---
    @Test fun `email is flagged`() {
        val m = matches(email, "Contact: jane.doe+news@example.co.uk.").single()
        assertEquals(SensitiveType.EMAIL, m.type)
        assertEquals(DetectionSource.FORMAT, m.source)
        assertEquals(Confidence.HIGH, m.confidence)
    }

    @Test fun `email text is exact`() =
        assertEquals(listOf("ravi@sbi.co.in"), found(email, "Mail ravi@sbi.co.in today"))

    @Test fun `UPI ID and handles are not emails`() =
        assertTrue(found(email, "pay ravi@okaxis or @someone").isEmpty())

    @Test fun `email does not cross a line break`() =
        assertTrue(found(email, "john@", "example.com").isEmpty())

    // --- Phone ---
    @Test fun `international numbers are flagged`() {
        assertEquals(listOf("+49 30 1234567"), found(phone, "Tel +49 30 1234567"))
        assertEquals(listOf("+1 (415) 555-2671"), found(phone, "+1 (415) 555-2671"))
        assertEquals(listOf("+91 98765 43210"), found(phone, "Call +91 98765 43210 now"))
        assertEquals(listOf("+44 20 7946 0958"), found(phone, "+44 20 7946 0958"))
    }

    @Test fun `US formats are flagged`() {
        assertEquals(listOf("(415) 555-2671"), found(phone, "(415) 555-2671"))
        assertEquals(listOf("415-555-2671"), found(phone, "cell 415-555-2671"))
        assertEquals(listOf("415.555.2671"), found(phone, "415.555.2671"))
    }

    @Test fun `Indian mobile formats are flagged`() {
        val m = matches(phone, "9876543210").single()
        assertEquals(SensitiveType.PHONE, m.type)
        assertEquals(DetectionSource.FORMAT, m.source)
        assertEquals(Confidence.MEDIUM, m.confidence)
        assertEquals(listOf("98765 43210"), found(phone, "98765 43210"))
        assertEquals(listOf("09876543210"), found(phone, "09876543210"))
    }

    @Test fun `EU national formats are flagged`() {
        assertEquals(listOf("030 12345678"), found(phone, "030 12345678"))
        assertEquals(listOf("06 12 34 56 78"), found(phone, "06 12 34 56 78"))
        assertEquals(listOf("07700 900123"), found(phone, "07700 900123"))
    }

    @Test fun `Indian amount is not a phone`() {
        assertTrue(found(phone, "₹1,23,456.00").isEmpty())
        assertTrue(found(phone, "Total ₹ 9876543210").isEmpty())
        assertTrue(found(phone, "Rs. 9876543210").isEmpty())
        assertTrue(found(phone, "$ 415-555-2671").isEmpty())
    }

    @Test fun `decimals and percentages are not phones`() {
        assertTrue(found(phone, "9876543210.50").isEmpty())
        assertTrue(found(phone, "9876543210 %").isEmpty())
    }

    @Test fun `card numbers and Aadhaar are not phones`() {
        assertTrue(found(phone, "4111 1111 1111 1111").isEmpty())
        assertTrue(found(phone, "2345 6789 0124").isEmpty())
    }

    @Test fun `dates and short numbers are not phones`() {
        assertTrue(found(phone, "12-05-2025").isEmpty())
        assertTrue(found(phone, "2025-05-12").isEmpty())
        assertTrue(found(phone, "Order 560001").isEmpty())
    }

    @Test fun `slice of a longer digit chain is not a phone`() =
        assertTrue(found(phone, "1234 9876543210 5678").isEmpty())

    @Test fun `unknown national format only next to a phone label`() {
        assertEquals(listOf("612 34 56 78"), found(phone, "Teléfono 612 34 56 78"))
        assertTrue(found(phone, "Ref 612 34 56 78").isEmpty())
    }
}
