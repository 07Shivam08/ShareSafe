package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.Fixtures.at
import com.sharesafe.app.domain.Fixtures.found
import com.sharesafe.app.domain.Fixtures.index
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.text.TextIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Names, labelled IDs, reference numbers and repeats. The receipt below copies the layout of a
 * real college fee receipt (two columns, values after "Label :", details repeated in a remark line);
 * every name and number in it is made up.
 */
class LabelledValuesTest {

    private val ids = LabelledIdDetector()
    private val names = NameDetector()
    private val refs = ReferenceNumberDetector()

    private val receipt: TextIndex = index(
        at("Example College of Technology", 20, 0),
        at("Page 1 of 1", 0, 2), at("Fees Receipt", 50, 2), at("Session : 2026-2027", 80, 2),
        at("Scholar No. : 02-99-123", 0, 3), at("Receipt No. : 4054", 50, 3), at("Date : 19-Aug-2026", 75, 3),
        at("Enrollment No. : 0103CS990001", 0, 4), at("Login ID : 22233344455", 50, 4),
        at("Student Name : RAHUL VERMA", 0, 5), at("Class : Computer Sci. and Eng. B.Tech - 7 Sem - C", 50, 5),
        at("Father Name : SURESH KUMAR VERMA", 0, 6), at("Mother Name : ASHA VERMA", 50, 6),
        at("Total : 68300.00", 80, 8),
        at("ChqNo/Transaction No : 10733900011122", 0, 10),
        at("Remark : Academic Fee / RAHUL VERMA / SURESH KUMAR VERMA / 22233344455 /", 0, 11),
    )

    private fun texts(type: SensitiveType? = null): List<String> =
        DetectorRegistry.runAll(receipt, Region.entries.toSet())
            .filter { type == null || it.type == type }
            .map { receipt.text.substring(it.start, it.end) }

    // --- The receipt, end to end ---
    @Test fun `receipt IDs are found, receipt number and date are not`() =
        assertEquals(listOf("02-99-123", "0103CS990001", "22233344455", "22233344455"), texts(SensitiveType.ID_NUMBER))

    @Test fun `receipt names are found, including the repeats in the remark`() = assertEquals(
        listOf("RAHUL VERMA", "SURESH KUMAR VERMA", "ASHA VERMA", "RAHUL VERMA", "SURESH KUMAR VERMA"),
        texts(SensitiveType.PERSON_NAME),
    )

    @Test fun `receipt transaction number is found as a reference`() =
        assertEquals(listOf("10733900011122"), texts(SensitiveType.TRANSACTION_REF))

    @Test fun `class, session, amounts and the college name are left alone`() {
        val all = texts().joinToString(" | ")
        listOf("Computer", "2026-2027", "68300", "Example College", "4054", "19-Aug-2026").forEach {
            assertFalse("$it in $all", all.contains(it))
        }
    }

    // --- Names ---
    @Test fun `name label alone with the name under it`() =
        assertEquals(listOf("Priya Nair"), found(names, "Name", "Priya Nair"))

    @Test fun `deliver to takes the recipient line, not the street`() {
        assertEquals(listOf("Maria Rossi"), found(names, "Deliver to", "Maria Rossi", "97 Hauptstrasse"))
        assertTrue(found(names, "Deliver to", "97 Hauptstrasse").isEmpty())
    }

    @Test fun `beneficiary and account holder`() {
        assertEquals(listOf("Lena Fischer"), found(names, "Beneficiary", "Lena Fischer"))
        assertEquals(listOf("John Carter"), found(names, "Account holder: John Carter"))
    }

    @Test fun `things called name that are not people`() {
        assertTrue(found(names, "Bank Name: HDFC Bank").isEmpty())
        assertTrue(found(names, "Branch Name : Koramangala").isEmpty())
        assertTrue(found(names, "File name: IMG_2041.jpg").isEmpty())
        assertTrue(found(names, "Username: ravi_88").isEmpty())
    }

    @Test fun `a name stops at the next label on the same line`() =
        assertEquals(listOf("RAHUL VERMA"), found(names, "Student Name : RAHUL VERMA Class : CSE"))

    // --- IDs ---
    @Test fun `common ID labels`() {
        assertEquals(listOf("2021UCS1234"), found(ids, "Roll No. 2021UCS1234"))
        assertEquals(listOf("CUST-88213"), found(ids, "Customer ID: CUST-88213"))
        assertEquals(listOf("P/123/4567"), found(ids, "Policy No: P/123/4567"))
        assertEquals(listOf("1234 5678 9012"), found(ids, "UHID", "1234 5678 9012"))
    }

    @Test fun `order and transaction IDs are not personal IDs`() {
        assertTrue(found(ids, "Order ID: 405-1234567").isEmpty())
        assertTrue(found(ids, "Transaction ID : 9876543210").isEmpty())
        assertTrue(found(ids, "UPI ID: ravi@okaxis").isEmpty())
    }

    @Test fun `seat or room with few digits is not an ID`() =
        assertTrue(found(ids, "Seat: 12A").isEmpty())

    // --- References ---
    @Test fun `UPI path and UTR`() {
        assertEquals(listOf("154809068112"), found(refs, "UPI/154809068112/Grocery"))
        assertEquals(listOf("416123456789"), found(refs, "UTR: 416123456789"))
    }

    @Test fun `short reference-like numbers are ignored`() =
        assertTrue(found(refs, "Order : 4054").isEmpty())

    // --- Values that wrap onto the next line (narrow screens, wide fonts) ---
    @Test fun `wrapped name continues on the line below the label`() =
        assertEquals(listOf("TOM", "BECKER"), found(names, "Student Name : TOM", "BECKER", "Father Name : MOHAN NAIR").take(2))

    @Test fun `wrapped ID after a trailing hyphen`() =
        assertEquals(listOf("83-20", "736"), found(ids, "Scholar No. : 83-20-", "736"))

    @Test fun `a separate row under a full name is not a continuation`() {
        // Seen on the phone: "TUITION FEE" was taken as the rest of the father's name.
        val idx = index(
            at("Student Name : RAHUL VERMA", 0, 0),
            at("Father Name : SURESH KUMAR VERMA", 0, 1),
            at("TUITION FEE", 0, 2),
        )
        assertEquals(
            listOf("RAHUL VERMA", "SURESH KUMAR VERMA"),
            names.detect(idx).map { idx.text.substring(it.start, it.end) },
        )
    }

    @Test fun `a tightly wrapped name under regular rows still continues`() {
        val idx = index(
            at("Enrollment No. : 0103CS990001", 0, 0),
            at("Student Name : TOM", 0, 1),
            at("BECKER", 0, 1.6),
            at("Father Name : MOHAN NAIR", 0, 2.6),
        )
        assertEquals(
            listOf("TOM", "BECKER", "MOHAN NAIR"),
            names.detect(idx).map { idx.text.substring(it.start, it.end) },
        )
    }

    @Test fun `the next labelled line is not a continuation`() = assertEquals(
        listOf("TOM BECKER", "MOHAN NAIR"),
        found(names, "Student Name : TOM BECKER", "Father Name : MOHAN NAIR"),
    )

    @Test fun `a wrapped name is still found again in the remark`() {
        val idx = index("Student Name : TOM", "BECKER", "Remark : Academic Fee / TOM BECKER / 105143")
        val hits = DetectorRegistry.runAll(idx, Region.entries.toSet())
            .filter { it.type == SensitiveType.PERSON_NAME }.map { idx.text.substring(it.start, it.end) }
        assertEquals(listOf("TOM", "BECKER", "TOM BECKER"), hits)
    }

    // --- OCR quirks seen in the Realme 12x debug log ---
    @Test fun `OCR lowercased a surname`() =
        assertEquals(listOf("Rahul sharma"), found(names, "Deliver to", "Rahul sharma"))

    @Test fun `OCR lowercased the first letter`() =
        assertEquals(listOf("sURESH KUMAR VERMA"), found(names, "Father Name : sURESH KUMAR VERMA"))

    @Test fun `a sentence after a name keeps only the capitalised name`() =
        assertEquals(listOf("Maria"), found(names, "Name: Maria will call at 5"))

    @Test fun `value read as a separate piece right of the label`() {
        val idx = index(at("Father Name :", 0, 0), at("PETER BECKER", 16, 0))
        assertEquals(listOf("PETER BECKER"), names.detect(idx).map { idx.text.substring(it.start, it.end) })
    }

    @Test fun `ID split into digit groups by OCR`() =
        assertEquals(listOf("0152ME 6827 19"), found(ids, "Enrollment No. : 0152ME 6827 19"))

    @Test fun `wrapped ID whose hyphen OCR dropped`() =
        assertEquals(listOf("83-20", "736"), found(ids, "Scholar No. : 83-20", "736"))

    @Test fun `wrapped ID with the next column on the same line`() =
        assertEquals(listOf("44-61", "831"), found(ids, "Scholar No. : 44-61- Receipt No.", "831"))

    // --- Repeats ---
    @Test fun `a lone first name is not chased across the image`() {
        val idx = index("Name: Maria", "Maria will call you")
        val hits = DetectorRegistry.runAll(idx, Region.entries.toSet()).filter { it.type == SensitiveType.PERSON_NAME }
        assertEquals(1, hits.size)
    }
}
