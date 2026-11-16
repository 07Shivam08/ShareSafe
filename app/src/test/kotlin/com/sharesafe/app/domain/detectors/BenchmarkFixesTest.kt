package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.found
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cases found by the first on-device benchmark run (tools/testset/results_emulator_4gb.csv). */
class BenchmarkFixesTest {

    private val phone = PhoneDetector()
    private val ifsc = IfscDetector()

    @Test fun `bank reference number is not a phone`() =
        assertTrue(found(phone, "Ref 9904587889").isEmpty())

    @Test fun `UTR and transaction numbers are not phones`() {
        assertTrue(found(phone, "UTR: 7012345678").isEmpty())
        assertTrue(found(phone, "Txn ID 8123456789").isEmpty())
        assertTrue(found(phone, "Order #9123456780").isEmpty())
    }

    @Test fun `a real mobile number is still a phone`() =
        assertEquals(listOf("9876543210"), found(phone, "Sure, call me on 9876543210"))

    @Test fun `phone label wins over a reference word on the same screen`() =
        assertEquals(listOf("9876543210"), found(phone, "Mobile", "Ref 9876543210"))

    @Test fun `ref inside a word does not block a phone`() =
        assertEquals(listOf("9876543210"), found(phone, "Preferred 9876543210"))

    @Test fun `IFSC with old-style zero read as lowercase o`() =
        assertEquals(listOf("UTIBo261041"), found(ifsc, "IFSC UTIBo261041"))

    @Test fun `eleven capital letters are still not an IFSC`() =
        assertTrue(found(ifsc, "ABCDOEFGHIJ").isEmpty())
}
