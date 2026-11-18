package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures
import com.sharesafe.app.domain.Fixtures.at
import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.matches
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordDetectorsTest {

    private val account = AccountNumberDetector()
    private val otp = OtpDetector()
    private val passport = PassportIdDetector()

    // --- Account numbers ---
    @Test fun `account number with label on the same line`() {
        val m = matches(account, "A/c No: 50100123456789").single()
        assertEquals(SensitiveType.ACCOUNT_NUMBER, m.type)
        assertEquals(DetectionSource.KEYWORD, m.source)
        assertTrue(m.reason.contains("a/c"))
    }

    @Test fun `account number glued to the label`() =
        assertEquals(listOf("1234567890"), found(account, "A/c:1234567890"))

    @Test fun `account number with label on the line above`() {
        val idx = Fixtures.index(at("Account Number", 0, 0), at("123456789012", 0, 1))
        assertEquals(listOf("123456789012"), account.detect(idx).map { idx.text.substring(it.start, it.end) })
    }

    @Test fun `account label in the same row as a separate OCR line`() {
        val idx = Fixtures.index(at("Kontonummer", 0, 0), at("0532013000", 40, 0))
        assertEquals(1, account.detect(idx).size)
    }

    @Test fun `random 12-digit number without keyword is not an account`() =
        assertTrue(found(account, "Order ID 123456789012").isEmpty())

    @Test fun `too short or too long numbers are not accounts`() {
        assertTrue(found(account, "Account 12345678").isEmpty())
        assertTrue(found(account, "Account 1234567890123456789").isEmpty())
    }

    @Test fun `masked account number is not flagged`() =
        assertTrue(found(account, "A/c XXXXXX1234").isEmpty())

    @Test fun `balance amount next to account label is not an account number`() =
        assertTrue(found(account, "Account balance ₹ 123456789").isEmpty())

    @Test fun `spaced account number`() =
        assertEquals(listOf("1234 5678 9012"), found(account, "Account no 1234 5678 9012"))

    // --- OTP ---
    @Test fun `OTP after label is flagged`() {
        val m = matches(otp, "Your OTP is 482913").single()
        assertEquals(SensitiveType.OTP, m.type)
        assertEquals(DetectionSource.KEYWORD, m.source)
        assertEquals(Confidence.HIGH, m.confidence)
    }

    @Test fun `OTP before label is flagged`() =
        assertEquals(listOf("4829"), found(otp, "4829 is your verification code. Do not share it."))

    @Test fun `prefixed and split codes`() {
        assertEquals(listOf("G-123456"), found(otp, "G-123456 is your Google verification code"))
        assertEquals(listOf("123-456"), found(otp, "Your login code: 123-456"))
        assertEquals(listOf("123 456"), found(otp, "Instagram code 123 456"))
    }

    @Test fun `pin code is not an OTP`() {
        assertTrue(found(otp, "Pin code 560001").isEmpty())
        assertTrue(found(otp, "Pincode: 560001").isEmpty())
        assertTrue(found(otp, "ZIP code 94107").isEmpty())
    }

    @Test fun `numbers without OTP label are not flagged`() =
        assertTrue(found(otp, "Order 482913 shipped").isEmpty())

    @Test fun `amount in an OTP message is not flagged`() =
        assertEquals(listOf("482913"), found(otp, "OTP for Rs 5000 txn is 482913"))

    @Test fun `long numbers are not OTPs`() =
        assertTrue(found(otp, "OTP sent to 9876543210").isEmpty())

    @Test fun `OTP label on the line above`() {
        val idx = Fixtures.index(at("Enter the one-time password", 0, 0), at("739201", 0, 1))
        assertEquals(1, otp.detect(idx).size)
    }

    @Test fun `barcode is not a code label`() =
        assertTrue(found(otp, "barcode 12345678").isEmpty())

    // --- Passport / ID ---
    @Test fun `Indian passport number next to label`() {
        val m = matches(passport, "Passport No. K1234567").single()
        assertEquals(SensitiveType.PASSPORT_OR_ID, m.type)
        assertEquals(Confidence.HIGH, m.confidence)
    }

    @Test fun `German ID number with label above`() {
        val idx = Fixtures.index(at("Personalausweis", 0, 0), at("T22000129", 0, 1))
        assertEquals(1, passport.detect(idx).size)
    }

    @Test fun `ID-like token without label is not flagged`() =
        assertTrue(found(passport, "Order K1234567 shipped").isEmpty())

    @Test fun `token with fewer than 3 digits is not flagged`() =
        assertTrue(found(passport, "Passport holder ABCDEF12").isEmpty())

    @Test fun `all-digit ID gets medium confidence`() =
        assertEquals(Confidence.MEDIUM, matches(passport, "ID No: 98765432").single().confidence)
}
