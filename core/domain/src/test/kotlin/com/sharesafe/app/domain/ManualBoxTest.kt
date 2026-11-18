package com.sharesafe.app.domain

import com.sharesafe.app.domain.model.Box
import org.junit.Assert.assertEquals
import org.junit.Test

class ManualBoxTest {

    // One OCR line: "Student Name : RAHUL VERMA"
    private val student = Box(80f, 100f, 240f, 130f)
    private val name = Box(250f, 100f, 330f, 130f)
    private val colon = Box(338f, 100f, 346f, 130f)
    private val rahul = Box(356f, 100f, 470f, 130f)
    private val verma = Box(480f, 100f, 590f, 130f)
    private val words = listOf(student, name, colon, rahul, verma)

    @Test fun `a rough box over the name grows to cover both words`() {
        // Starts inside "RAHUL", ends inside "VERMA", too short vertically.
        val snapped = ManualBox.snap(Box(380f, 108f, 560f, 124f), words)
        assertEquals(Box(356f, 100f, 590f, 130f), snapped)
    }

    @Test fun `a word barely grazed by the edge is not pulled in`() {
        // Covers RAHUL fully and just 5 px of the colon's neighbour "Name".
        val snapped = ManualBox.snap(Box(325f, 100f, 470f, 130f), words)
        assertEquals(325f, snapped.left) // "Name" (80 px wide, 5 px inside) stays out
        assertEquals(470f, snapped.right)
    }

    @Test fun `drawing where there is no text keeps the box as drawn`() {
        val photo = Box(600f, 300f, 800f, 500f)
        assertEquals(photo, ManualBox.snap(photo, words))
    }

    @Test fun `a big box is never shrunk`() {
        val big = Box(0f, 0f, 1000f, 400f)
        assertEquals(big, ManualBox.snap(big, words))
    }
}
