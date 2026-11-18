package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.matches
import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardAndIbanDetectorTest {

    private val card = CardNumberDetector()
    private val iban = IbanDetector()

    // --- Cards ---
    @Test fun `spaced Visa number is flagged with Luhn reason`() {
        val m = matches(card, "4111 1111 1111 1111").single()
        assertEquals(SensitiveType.CARD_NUMBER, m.type)
        assertEquals(DetectionSource.CHECKSUM, m.source)
        assertEquals(Confidence.HIGH, m.confidence)
        assertEquals("Card number · passed Luhn check", m.reason)
        assertEquals(0, m.start)
        assertEquals(19, m.end)
    }

    @Test fun `Luhn failure without keyword is not flagged`() =
        assertTrue(found(card, "Ref 4111 1111 1111 1112").isEmpty())

    @Test fun `dashed and compact cards are flagged`() {
        assertEquals(listOf("5555-5555-5555-4444"), found(card, "Paid with 5555-5555-5555-4444"))
        assertEquals(listOf("4111111111111111"), found(card, "4111111111111111"))
    }

    @Test fun `Amex 4-6-5 grouping is flagged`() =
        assertEquals(listOf("3782 822463 10005"), found(card, "Amex 3782 822463 10005 exp 12/27"))

    @Test fun `already masked numbers are not flagged`() {
        assertTrue(found(card, "Card **** **** **** 1234").isEmpty())
        assertTrue(found(card, "Visa •••• 1111").isEmpty())
        assertTrue(found(card, "XXXX XXXX XXXX 1111").isEmpty())
        assertTrue(found(card, "4111 XXXX XXXX 1111").isEmpty())
    }

    @Test fun `card inside a longer digit run is not flagged`() =
        assertTrue(found(card, "Txn 41111111111111110000").isEmpty())

    @Test fun `card followed by another number in the same chain is still found`() =
        assertEquals(listOf("4111 1111 1111 1111"), found(card, "4111 1111 1111 1111 2027"))

    @Test fun `Luhn failure next to card keyword is masked as uncertain`() {
        val m = matches(card, "Debit card", "4111 1111 1111 1112").single()
        assertEquals(DetectionSource.KEYWORD, m.source)
        assertEquals(Confidence.UNCERTAIN, m.confidence)
        assertTrue(m.reason, m.reason.contains("failed Luhn") && m.reason.contains("'card"))
    }

    @Test fun `OCR look-alikes are normalised before Luhn`() =
        assertEquals(listOf("4lll 1111 1111 1111"), found(card, "4lll 1111 1111 1111"))

    @Test fun `card glued to letters is not flagged`() =
        assertTrue(found(card, "ID4111111111111111X").isEmpty())

    @Test fun `all-zero number is not a card`() =
        assertTrue(found(card, "0000 0000 0000 0000").isEmpty())

    @Test fun `card does not cross a line break`() =
        assertTrue(found(card, "4111 1111", "1111 1111").isEmpty())

    @Test fun `Luhn-valid number with a non-card first digit is not flagged`() =
        assertTrue(found(card, "Ref 9111 1111 1111 1110").isEmpty())

    @Test fun `14-digit account number passing Luhn next to account label is left to the account detector`() {
        assertTrue(found(card, "Account Number", "50100123456789").isEmpty())
        assertEquals(listOf("50100123456789"), found(card, "Ref 50100123456789"))
    }

    // --- IBAN ---
    @Test fun `German IBAN with spaces is flagged`() {
        val m = matches(iban, "IBAN: DE89 3704 0044 0532 0130 00").single()
        assertEquals(SensitiveType.IBAN, m.type)
        assertEquals(DetectionSource.CHECKSUM, m.source)
        assertEquals("IBAN · passed mod-97 check", m.reason)
        assertEquals(6, m.start)
        assertEquals(6 + "DE89 3704 0044 0532 0130 00".length, m.end)
    }

    @Test fun `IBAN with one digit changed is not flagged`() =
        assertTrue(found(iban, "Ref DE89 3704 0044 0532 0130 01").isEmpty())

    @Test fun `IBAN with one digit changed next to IBAN label is uncertain`() {
        val m = matches(iban, "IBAN DE89 3704 0044 0532 0130 01").single()
        assertEquals(Confidence.UNCERTAIN, m.confidence)
    }

    @Test fun `GB IBAN with letters is flagged`() =
        assertEquals(listOf("GB82 WEST 1234 5698 7654 32"), found(iban, "GB82 WEST 1234 5698 7654 32 BIC WESTGB2L"))

    @Test fun `compact IBANs of several countries`() {
        assertEquals(listOf("NL91ABNA0417164300"), found(iban, "to NL91ABNA0417164300."))
        assertEquals(listOf("FR14 2004 1010 0505 0001 3M02 606"), found(iban, "FR14 2004 1010 0505 0001 3M02 606"))
        assertEquals(listOf("NO93 8601 1117 947"), found(iban, "NO93 8601 1117 947"))
    }

    @Test fun `IBAN running on longer than the country length is rejected`() =
        assertTrue(found(iban, "DE89370400440532013000123").isEmpty())

    @Test fun `IBAN followed by text on the same line`() =
        assertEquals(listOf("DE89 3704 0044 0532 0130 00"), found(iban, "DE89 3704 0044 0532 0130 00 Commerzbank"))

    @Test fun `IBAN is an EU detector`() = assertEquals(Region.EU, iban.region)
}
