package com.sharesafe.app.domain.detectors

/**
 * Check-digit algorithms used to separate real identifiers from random numbers.
 * All functions take plain strings and return false (never throw) for malformed input.
 */
object Checksums {

    /** Luhn / mod-10 (payment cards). [digits] must contain only 0-9. */
    fun luhn(digits: String): Boolean {
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return false
        var sum = 0
        var double = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (double) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            double = !double
        }
        return sum % 10 == 0
    }

    /** Official IBAN length per country (ISO 13616 registry), SEPA and non-SEPA. */
    val IBAN_LENGTHS: Map<String, Int> = mapOf(
        "AD" to 24, "AE" to 23, "AL" to 28, "AT" to 20, "AZ" to 28, "BA" to 20, "BE" to 16,
        "BG" to 22, "BH" to 22, "BI" to 27, "BR" to 29, "BY" to 28, "CH" to 21, "CR" to 22,
        "CY" to 28, "CZ" to 24, "DE" to 22, "DJ" to 27, "DK" to 18, "DO" to 28, "EE" to 20,
        "EG" to 29, "ES" to 24, "FI" to 18, "FK" to 18, "FO" to 18, "FR" to 27, "GB" to 22,
        "GE" to 22, "GI" to 23, "GL" to 18, "GR" to 27, "GT" to 28, "HN" to 28, "HR" to 21,
        "HU" to 28, "IE" to 22, "IL" to 23, "IQ" to 23, "IS" to 26, "IT" to 27, "JO" to 30,
        "KW" to 30, "KZ" to 20, "LB" to 28, "LC" to 32, "LI" to 21, "LT" to 20, "LU" to 20,
        "LV" to 21, "LY" to 25, "MC" to 27, "MD" to 24, "ME" to 22, "MK" to 19, "MN" to 20,
        "MR" to 27, "MT" to 31, "MU" to 30, "NI" to 28, "NL" to 18, "NO" to 15, "OM" to 23,
        "PK" to 24, "PL" to 28, "PS" to 29, "PT" to 25, "QA" to 29, "RO" to 24, "RS" to 22,
        "RU" to 33, "SA" to 24, "SC" to 31, "SD" to 18, "SE" to 24, "SI" to 19, "SK" to 24,
        "SM" to 27, "SO" to 23, "ST" to 25, "SV" to 28, "TL" to 23, "TN" to 24, "TR" to 26,
        "UA" to 29, "VA" to 22, "VG" to 24, "XK" to 20, "YE" to 30,
    )

    /**
     * Full IBAN validation: known country, exact country length, check digits numeric,
     * alphanumeric BBAN, and ISO 7064 mod-97 == 1. Spaces are ignored; case-insensitive.
     */
    fun ibanMod97(iban: String): Boolean {
        val s = iban.filter { it != ' ' }.uppercase()
        if (s.length < 5) return false
        val expected = IBAN_LENGTHS[s.substring(0, 2)] ?: return false
        if (s.length != expected) return false
        if (!s[2].isAsciiDigit() || !s[3].isAsciiDigit()) return false
        if (!s.all { it.isAsciiDigit() || it in 'A'..'Z' }) return false
        val rearranged = s.substring(4) + s.substring(0, 4)
        var rem = 0
        for (c in rearranged) {
            rem = if (c.isAsciiDigit()) {
                (rem * 10 + (c - '0')) % 97
            } else {
                (rem * 100 + (c - 'A' + 10)) % 97
            }
        }
        return rem == 1
    }

    /** US ABA routing number: 9 digits, 3·(d1+d4+d7) + 7·(d2+d5+d8) + (d3+d6+d9) ≡ 0 (mod 10). */
    fun abaRouting(digits: String): Boolean {
        if (digits.length != 9 || !digits.all { it.isAsciiDigit() }) return false
        if (digits.all { it == '0' }) return false
        val d = IntArray(9) { digits[it] - '0' }
        val sum = 3 * (d[0] + d[3] + d[6]) + 7 * (d[1] + d[4] + d[7]) + (d[2] + d[5] + d[8])
        return sum % 10 == 0
    }

    private val VERHOEFF_D = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
        intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5),
        intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
        intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7),
        intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8),
        intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
        intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2),
        intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3),
        intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
        intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0),
    )

    private val VERHOEFF_P = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
        intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4),
        intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
        intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7),
        intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0),
        intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
        intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5),
        intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8),
    )

    private val VERHOEFF_INV = intArrayOf(0, 4, 3, 2, 1, 5, 6, 7, 8, 9)

    /** Verhoeff check (Aadhaar). The last digit of [digits] is the check digit. */
    fun verhoeff(digits: String): Boolean {
        if (digits.isEmpty() || !digits.all { it.isAsciiDigit() }) return false
        var c = 0
        val n = digits.length
        for (i in 0 until n) {
            val digit = digits[n - 1 - i] - '0'
            c = VERHOEFF_D[c][VERHOEFF_P[i % 8][digit]]
        }
        return c == 0
    }

    /** Check digit that makes `payload + digit` Verhoeff-valid. */
    fun verhoeffCheckDigit(payload: String): Int {
        require(payload.all { it.isAsciiDigit() }) { "digits only" }
        var c = 0
        val n = payload.length
        for (i in 0 until n) {
            val digit = payload[n - 1 - i] - '0'
            c = VERHOEFF_D[c][VERHOEFF_P[(i + 1) % 8][digit]]
        }
        return VERHOEFF_INV[c]
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}
