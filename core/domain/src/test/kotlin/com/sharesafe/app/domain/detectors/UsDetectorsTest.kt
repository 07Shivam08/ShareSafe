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

class UsDetectorsTest {

    private val aba = AbaRoutingDetector()
    private val ssn = SsnDetector()

    // --- ABA routing ---
    @Test fun `routing number next to label is flagged`() {
        val m = matches(aba, "Routing number: 011000015").single()
        assertEquals(SensitiveType.ROUTING_NUMBER, m.type)
        assertEquals(DetectionSource.CHECKSUM, m.source)
    }

    @Test fun `routing number with label above is flagged`() {
        val idx = Fixtures.index(at("ABA / RTN", 0, 0), at("021000021", 0, 1))
        assertEquals(1, aba.detect(idx).size)
    }

    @Test fun `routing number failing checksum is not flagged`() =
        assertTrue(found(aba, "Routing 011000016").isEmpty())

    @Test fun `valid routing number without label is not flagged`() =
        assertTrue(found(aba, "Order 021000021 shipped").isEmpty())

    @Test fun `routing number inside a longer run is not flagged`() =
        assertTrue(found(aba, "Routing 0210000219").isEmpty())

    @Test fun `routing and account on one MICR-style line`() =
        assertEquals(listOf("026009593"), found(aba, "Transit 026009593 123456789"))

    // --- SSN ---
    @Test fun `dashed SSN is flagged by format`() {
        val m = matches(ssn, "SSN on file: 123-45-6789").single()
        assertEquals(SensitiveType.SSN, m.type)
        assertEquals(DetectionSource.KEYWORD, m.source)
        val f = matches(ssn, "Holder 123-45-6789").single()
        assertEquals(DetectionSource.FORMAT, f.source)
        assertEquals(Confidence.HIGH, f.confidence)
    }

    @Test fun `spaced SSN is flagged with medium confidence`() =
        assertEquals(Confidence.MEDIUM, matches(ssn, "123 45 6789").single().confidence)

    @Test fun `invalid SSN areas groups and serials are rejected`() {
        assertTrue(found(ssn, "000-12-3456").isEmpty())
        assertTrue(found(ssn, "666-12-3456").isEmpty())
        assertTrue(found(ssn, "912-34-5678").isEmpty())
        assertTrue(found(ssn, "123-00-4567").isEmpty())
        assertTrue(found(ssn, "123-45-0000").isEmpty())
    }

    @Test fun `bare nine digits only with SSN label`() {
        assertEquals(listOf("123456789"), found(ssn, "Social Security Number", "123456789"))
        assertTrue(found(ssn, "Invoice 123456789").isEmpty())
    }

    @Test fun `mixed separators are not an SSN`() =
        assertTrue(found(ssn, "123-45 6789").isEmpty())

    @Test fun `SSN shape inside a longer number without label is ignored`() =
        assertTrue(found(ssn, "99 123 45 6789").isEmpty())
}
