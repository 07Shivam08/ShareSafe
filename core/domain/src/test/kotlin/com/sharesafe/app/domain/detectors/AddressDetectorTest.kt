package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.matches
import com.sharesafe.app.domain.model.SensitiveType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressDetectorTest {

    private val d = AddressDetector()

    // --- Labelled blocks (delivery apps, ID cards, forms) ---
    @Test fun `delivery block masks street and city lines but not the name`() = assertEquals(
        listOf("97 Hauptstrasse", "Springfield, IL 62704"),
        found(d, "Deliver to", "Maria Rossi", "97 Hauptstrasse", "Springfield, IL 62704"),
    )

    @Test fun `address label above a one-line address`() = assertEquals(
        listOf("136 Rue de Lyon, Berlin 10115"),
        found(d, "Address", "136 Rue de Lyon, Berlin 10115"),
    )

    @Test fun `label on the same line is not masked, the address is`() = assertEquals(
        listOf("Flat 302, Sunshine Apartments, Andheri West"),
        found(d, "Address: Flat 302, Sunshine Apartments, Andheri West"),
    )

    @Test fun `german label and postcode before city`() = assertEquals(
        listOf("Hauptstraße 5", "10115 Berlin"),
        found(d, "Lieferadresse", "Hauptstraße 5", "10115 Berlin"),
    )

    @Test fun `labelled match is a keyword address`() {
        val m = matches(d, "Ship to", "12 MG Road").single()
        assertEquals(SensitiveType.ADDRESS, m.type)
        assertTrue(m.reason, m.reason.contains("ship to"))
    }

    // --- No label: street shapes and postcodes that follow them ---
    @Test fun `street in a chat message is masked from the house number on`() = assertEquals(
        listOf("221B Baker Street"),
        found(d, "Meet me at 221B Baker Street"),
    )

    @Test fun `postcode line right under a street line belongs to it`() {
        assertEquals(listOf("221B Baker Street", "London NW1 6XE"), found(d, "221B Baker Street", "London NW1 6XE"))
        assertEquals(listOf("12, MG Road", "Bengaluru 560001"), found(d, "12, MG Road", "Bengaluru 560001"))
    }

    @Test fun `US city state zip is enough on its own`() =
        assertEquals(listOf("Austin, TX 73301"), found(d, "Austin, TX 73301"))

    @Test fun `postcode with a letter O read for zero`() =
        assertEquals(listOf("97 Hauptstrasse", "Berlin 1O115"), found(d, "97 Hauptstrasse", "Berlin 1O115"))

    // --- Things on the benchmark screens that are NOT addresses ---
    @Test fun `pin code in an SMS is not an address`() =
        assertTrue(found(d, "Your parcel will arrive on 12/5. Pin code 512345 confirmed.").isEmpty())

    @Test fun `meeting room is not an address`() =
        assertTrue(found(d, "Thanks! Meeting at 4:30, room 512.").isEmpty())

    @Test fun `order ids, branches and references are not addresses`() {
        assertTrue(found(d, "Order #6385587").isEmpty())
        assertTrue(found(d, "Branch", "Koramangala").isEmpty())
        assertTrue(found(d, "Reference", "INV-123456").isEmpty())
        assertTrue(found(d, "Total 25000").isEmpty())
    }

    @Test fun `email address label does not make the email an address`() =
        assertTrue(found(d, "Email address", "priya.n@example.com").isEmpty())

    @Test fun `city and number alone are too weak without a label`() =
        assertTrue(found(d, "Berlin 10115").isEmpty())

    @Test fun `a number further down under another label is not part of the address`() = assertEquals(
        listOf("136 Rue de Lyon, Berlin 10115"),
        found(d, "Address", "136 Rue de Lyon, Berlin 10115", "Not an ID (fails checksum)", "7693 2489 6410"),
    )
}
