package com.sharesafe.app.domain.detectors

import org.junit.Assert.assertEquals
import org.junit.Test

class LookAlikesTest {

    private fun n(s: String): String {
        val out = LookAlikes.normalize(s)
        assertEquals("length must be preserved", s.length, out.length)
        return out
    }

    @Test fun `O and l inside a digit run become digits`() = assertEquals("4111 1111 1011 1111", n("4lll 1111 1O11 1111"))
    @Test fun `pipe and capital I inside numbers`() = assertEquals("A/c: 113410", n("A/c: 1|34IO"))
    @Test fun `words are left alone`() = assertEquals("No Bill OIL Hello", n("No Bill OIL Hello"))
    @Test fun `look-alike glued to a letter is left alone`() = assertEquals("No 1234 SBIN0001234", n("No 1234 SBIN0001234"))
    @Test fun `B becomes 8 only between digits`() {
        assertEquals("1834", n("1B34"))
        assertEquals("B134", n("B134"))
    }
    @Test fun `pure look-alike group next to digits on both sides`() = assertEquals("12 00 34", n("12 OO 34"))
    @Test fun `single look-alike word next to one number is left alone`() = assertEquals("I 2 apples", n("I 2 apples"))
    @Test fun `long look-alike group next to a number`() = assertEquals("1234 0000", n("1234 OOOO"))
    @Test fun `text without look-alikes is returned unchanged`() = assertEquals("hello 123", n("hello 123"))
}
