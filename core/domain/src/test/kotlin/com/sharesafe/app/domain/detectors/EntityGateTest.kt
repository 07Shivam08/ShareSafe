package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.index
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.text.TextIndex
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ML Kit entity spans, checked with the same context rules as our own detectors. */
class EntityGateTest {

    private fun keep(idx: TextIndex, value: String, type: SensitiveType = SensitiveType.PHONE): Boolean {
        val s = idx.text.indexOf(value)
        check(s >= 0) { "'$value' not in '${idx.text}'" }
        return EntityGate.keep(idx, s, s + value.length, type)
    }

    // Seen on the Realme 12x benchmark: transaction numbers that look like Indian mobile numbers.
    @Test fun `reference number is not a phone`() =
        assertFalse(keep(index("Ref 5756843843"), "5756843843"))

    @Test fun `UPI transaction path is not a phone`() =
        assertFalse(keep(index("UPI/154809068112/Grocery"), "154809068112"))

    @Test fun `order id with no label is not a phone`() =
        assertFalse(keep(index("Order", "8123456789"), "8123456789"))

    @Test fun `labelled mobile number is kept`() =
        assertTrue(keep(index("Mobile: 98765 43210"), "98765 43210"))

    @Test fun `phone label on the line above is kept`() =
        assertTrue(keep(index("Contact no", "98765 43210"), "98765 43210"))

    @Test fun `call me is kept`() =
        assertTrue(keep(index("call me on 9876543210 tonight"), "9876543210"))

    // Addresses: a bare place name is not a private address.
    @Test fun `address with a house number or postcode is kept`() {
        assertTrue(keep(index("12 MG Road, Bengaluru"), "12 MG Road, Bengaluru", SensitiveType.ADDRESS))
        assertTrue(keep(index("Koramangala, Bengaluru 560034"), "Koramangala, Bengaluru 560034", SensitiveType.ADDRESS))
    }

    @Test fun `bare place name is not masked`() {
        assertFalse(keep(index("Branch", "Koramangala"), "Koramangala", SensitiveType.ADDRESS))
        assertFalse(keep(index("Flights to Paris from London"), "Paris", SensitiveType.ADDRESS))
    }

    @Test fun `place name under an address label is kept`() =
        assertTrue(keep(index("Delivery address", "Sunshine Apartments, Andheri West"), "Sunshine Apartments, Andheri West", SensitiveType.ADDRESS))

    @Test fun `other entity types pass through`() =
        assertTrue(keep(index("Mail ravi@sbi.co.in"), "ravi@sbi.co.in", SensitiveType.EMAIL))
}
