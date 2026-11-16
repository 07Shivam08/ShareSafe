package com.sharesafe.app.domain.detectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecksumsTest {

    // --- Luhn ---
    @Test fun `luhn accepts Visa test number`() = assertTrue(Checksums.luhn("4111111111111111"))
    @Test fun `luhn rejects Visa with last digit changed`() = assertFalse(Checksums.luhn("4111111111111112"))
    @Test fun `luhn accepts Amex 15 digits`() = assertTrue(Checksums.luhn("378282246310005"))
    @Test fun `luhn accepts Mastercard`() = assertTrue(Checksums.luhn("5555555555554444"))
    @Test fun `luhn accepts classic example 79927398713`() = assertTrue(Checksums.luhn("79927398713"))
    @Test fun `luhn rejects sequential digits`() = assertFalse(Checksums.luhn("1234567890123456"))
    @Test fun `luhn rejects non digits and empty`() {
        assertFalse(Checksums.luhn(""))
        assertFalse(Checksums.luhn("4111 1111 1111 1111"))
        assertFalse(Checksums.luhn("41111111111x1111"))
    }

    // --- IBAN ---
    @Test fun `iban accepts German example`() = assertTrue(Checksums.ibanMod97("DE89370400440532013000"))
    @Test fun `iban accepts spaced and lowercase`() = assertTrue(Checksums.ibanMod97("de89 3704 0044 0532 0130 00"))
    @Test fun `iban rejects one digit changed`() = assertFalse(Checksums.ibanMod97("DE89370400440532013001"))
    @Test fun `iban rejects swapped check digits`() = assertFalse(Checksums.ibanMod97("DE98370400440532013000"))
    @Test fun `iban accepts GB with letters in BBAN`() = assertTrue(Checksums.ibanMod97("GB82WEST12345698765432"))
    @Test fun `iban accepts other countries`() {
        for (iban in listOf(
            "FR1420041010050500013M02606", "NL91ABNA0417164300", "BE68539007547034", "CH9300762011623852957",
            "ES9121000418450200051332", "IT60X0542811101000000123456", "NO9386011117947", "AT611904300234573201",
            "PL61109010140000071219812874", "MT84MALT011000012345MTLCAST001S",
        )) assertTrue(iban, Checksums.ibanMod97(iban))
    }
    @Test fun `iban rejects wrong length for country`() {
        assertFalse(Checksums.ibanMod97("DE8937040044053201300"))
        assertFalse(Checksums.ibanMod97("DE893704004405320130000"))
    }
    @Test fun `iban rejects unknown country`() = assertFalse(Checksums.ibanMod97("ZZ89370400440532013000"))
    @Test fun `iban length table has key SEPA countries`() {
        val expected = mapOf(
            "DE" to 22, "GB" to 22, "FR" to 27, "ES" to 24, "IT" to 27, "NL" to 18, "BE" to 16, "AT" to 20,
            "CH" to 21, "IE" to 22, "PL" to 28, "PT" to 25, "SE" to 24, "DK" to 18, "FI" to 18, "NO" to 15,
            "LU" to 20, "GR" to 27, "CZ" to 24, "SK" to 24, "HU" to 28, "RO" to 24, "BG" to 22, "HR" to 21,
            "SI" to 19, "LT" to 20, "LV" to 21, "EE" to 20, "CY" to 28, "MT" to 31, "IS" to 26, "LI" to 21,
            "MC" to 27, "SM" to 27, "AD" to 24,
        )
        for ((cc, len) in expected) assertEquals(cc, len, Checksums.IBAN_LENGTHS[cc])
    }

    // --- ABA ---
    @Test fun `aba accepts 011000015`() = assertTrue(Checksums.abaRouting("011000015"))
    @Test fun `aba accepts 021000021`() = assertTrue(Checksums.abaRouting("021000021"))
    @Test fun `aba accepts 026009593 and 121000358`() {
        assertTrue(Checksums.abaRouting("026009593"))
        assertTrue(Checksums.abaRouting("121000358"))
    }
    @Test fun `aba rejects one digit changed`() = assertFalse(Checksums.abaRouting("011000016"))
    @Test fun `aba rejects 123456789 and wrong lengths`() {
        assertFalse(Checksums.abaRouting("123456789"))
        assertFalse(Checksums.abaRouting("02100002"))
        assertFalse(Checksums.abaRouting("0210000210"))
        assertFalse(Checksums.abaRouting("000000000"))
    }

    // --- Verhoeff ---
    @Test fun `verhoeff textbook example 236 has check digit 3`() {
        assertEquals(3, Checksums.verhoeffCheckDigit("236"))
        assertTrue(Checksums.verhoeff("2363"))
        assertFalse(Checksums.verhoeff("2364"))
    }
    @Test fun `verhoeff accepts computed Aadhaar-like numbers`() {
        // Check digits computed independently (table-driven Python reference) and by this implementation.
        for (n in listOf("234567890124", "498765432102", "876543210988", "567812345678")) {
            assertTrue(n, Checksums.verhoeff(n))
            assertEquals(n, n.last() - '0', Checksums.verhoeffCheckDigit(n.dropLast(1)))
        }
    }
    @Test fun `verhoeff rejects every single-digit change of the check digit`() {
        val base = "23456789012"
        val good = Checksums.verhoeffCheckDigit(base)
        for (d in 0..9) if (d != good) assertFalse(Checksums.verhoeff(base + d))
    }
    @Test fun `verhoeff catches adjacent transposition`() = assertFalse(Checksums.verhoeff("324567890124"))
    @Test fun `verhoeff rejects non digits`() = assertFalse(Checksums.verhoeff("2345 6789 0124"))
}
