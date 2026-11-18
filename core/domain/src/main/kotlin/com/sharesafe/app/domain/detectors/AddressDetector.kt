package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.KeywordProximity
import com.sharesafe.app.domain.text.TextIndex
import kotlin.math.abs

/**
 * Street addresses, line by line. Works without any model (the airgapped build relies on it) and
 * backs up ML Kit's entity model, which on the benchmark often accepted only half of an address
 * (the city line) and missed the street line.
 *
 * A line is an address line when it has an address shape:
 *  - street: a house number with a street word ("97 Hauptstrasse", "12, MG Road", "136 Rue de Lyon",
 *    "Hauptstraße 5"), or a unit ("Flat 302", "H.No 4-12");
 *  - postcode: "Springfield, IL 62704", "London NW1 6XE", "Bengaluru 560001", "10115 Berlin".
 * and one of these holds:
 *  - an address label ("Address", "Deliver to", "Ship to"…) is on the same line or up to three lines
 *    above (KEYWORD) — any shape counts, the label itself is never masked;
 *  - it has a street shape (FORMAT), masked from the house number on;
 *  - it is a US "City, ST 12345" or a UK postcode, which are specific enough alone (FORMAT);
 *  - it is a city + postcode line right under a street line (the second line of one address).
 * A city + number alone ("Berlin 10115", "Total 25000", "Pin code 512345") is never enough.
 */
class AddressDetector(
    private val proximity: KeywordProximity = KeywordProximity(linesAbove = 3),
) : TextDetector {

    override val region: Region? = null

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        val out = ArrayList<TextMatch>()
        val streetLines = ArrayList<TextIndex.Line>()
        for (line in index.lines) {
            if ('@' in line.text) continue // "Email address" label above an email
            val sameLineLabel = labelOnLine(line.text)
            val valueFrom = sameLineLabel?.let { valueStart(line.text, it) } ?: 0
            // Shapes are checked on look-alike-normalised text ("Berlin 1O115" -> "Berlin 10115");
            // normalize() keeps every character position, so offsets still match the OCR text.
            val value = LookAlikes.normalize(line.text.substring(valueFrom))
            if (value.isBlank()) continue

            val street = streetMatch(value)
            val postal = POSTCODE.any { it.containsMatchIn(value) }
            val strongPostal = STRONG_POSTCODE.any { it.containsMatchIn(value) }
            val addressLike = street != null || postal || (value.any(Char::isDigit) && ',' in value)
            if (!addressLike) continue

            val s = line.start + valueFrom
            val label = sameLineLabel ?: proximity.findNear(index, s, line.end, LABELS)
            val match = when {
                label != null ->
                    TextMatch(s, line.end, SensitiveType.ADDRESS, DetectionSource.KEYWORD, "Address · near '$label'", Confidence.MEDIUM)
                street != null ->
                    TextMatch(s + street, line.end, SensitiveType.ADDRESS, DetectionSource.FORMAT, "Street address format", Confidence.MEDIUM)
                strongPostal || (postal && continuesAddress(line, streetLines)) ->
                    TextMatch(s, line.end, SensitiveType.ADDRESS, DetectionSource.FORMAT, "City and postcode", Confidence.MEDIUM)
                else -> null
            } ?: continue
            out += match.trimmed(text)
            if (street != null) streetLines += line
        }
        return out
    }

    /** Offset in [value] where the street part starts, or null. */
    private fun streetMatch(value: String): Int? =
        STREET.mapNotNull { it.find(value)?.range?.first }.minOrNull()

    /** The line sits directly under a street line, left edges aligned: the next line of the same address. */
    private fun continuesAddress(line: TextIndex.Line, streets: List<TextIndex.Line>): Boolean = streets.any { p ->
        val h = maxOf(p.bounds.height, 1f)
        val gap = line.bounds.top - p.bounds.bottom
        gap >= -0.3f * h && gap <= 1.6f * h && abs(line.bounds.left - p.bounds.left) <= 2f * h
    }

    private fun labelOnLine(lineText: String): String? {
        val lower = lineText.lowercase()
        return LABELS.firstOrNull { kw ->
            val i = lower.indexOf(kw)
            i >= 0 && (i == 0 || !lower[i - 1].isLetterOrDigit()) &&
                (i + kw.length == lower.length || !lower[i + kw.length].isLetterOrDigit())
        }
    }

    /** Start of the value after "Address:" / "Ship to -" on the same line. */
    private fun valueStart(lineText: String, label: String): Int {
        var i = lineText.lowercase().indexOf(label) + label.length
        while (i < lineText.length && (lineText[i].isWhitespace() || lineText[i] in ":-–#")) i++
        return i
    }

    private fun TextMatch.trimmed(text: String): TextMatch {
        var e = end
        while (e > start && (text[e - 1].isWhitespace() || text[e - 1] in ".,;")) e--
        return copy(end = e)
    }

    companion object {
        val LABELS = listOf(
            "address", "addr", "deliver to", "delivering to", "delivery address", "shipping address",
            "ship to", "billing address", "bill to", "home address", "residential address",
            "permanent address", "current address", "pickup from", "pick up from", "pickup", "drop at",
            "drop-off", "lives at", "anschrift", "lieferadresse", "adresse", "indirizzo", "dirección",
            "direccion", "endereço", "पता",
        )

        private const val NUM = "\\b\\d{1,5}[A-Za-z]?(?:[/-]\\d{1,4}[A-Za-z]?)?"
        private const val TYPES = "(?i:street|st|road|rd|avenue|ave|lane|ln|drive|dr|boulevard|blvd|way|place|" +
            "court|ct|terrace|crescent|close|marg|nagar|colony|layout|cross|sector|block|" +
            "apartments?|apts?|residency|society|chowk|highway|hwy)"
        private const val GLUED = "(?i:strasse|straße|str\\.|weg|gasse|allee|platz|ring|damm|laan|straat|gracht|vej|gatan|katu)"
        /** Street names are capitalised ("Park", "MG", "Brigade"); this keeps "in 5 min on my way" out. */
        private const val NAME_WORDS = "(?:[\\p{Lu}\\d][\\p{L}\\d.'-]*\\s+){0,4}"

        private val STREET = listOf(
            // 97 Park Avenue · 12, MG Road · 4-12 Brigade Road
            Regex("$NUM,?\\s+$NAME_WORDS$TYPES\\b\\.?"),
            // 97 Hauptstrasse
            Regex("$NUM\\s+\\p{Lu}\\p{L}*$GLUED"),
            // Hauptstraße 5 · Kalverstraat 12a
            Regex("\\b\\p{Lu}\\p{L}*$GLUED\\s+\\d{1,4}[a-z]?\\b"),
            // 136 Rue de Lyon · 4 Via Roma
            Regex("$NUM,?\\s+(?:Rue|rue|Via|via|Calle|Avenida|Piazza|Plaza|Boulevard)\\s+\\p{L}"),
            // Via Roma 12 · Calle Mayor 5
            Regex("\\b(?:Rue|Via|Calle|Avenida|Piazza)\\s+[\\p{L}' ]{2,30}?\\s+\\d{1,4}\\b"),
            // Flat 302 · H.No 4-12 · Plot no. 7 · Door 5 · Apt 4B · Suite 400
            Regex("\\b(?:Flat|FLAT|Apt|APT|Apartment|House|H\\.?\\s?[Nn]o|Door|Plot|Suite|Unit)\\.?\\s*(?:[Nn]o\\.?)?\\s*[#:]?\\s*\\d+[A-Za-z]?\\b"),
        )

        private const val CITY = "\\p{Lu}[\\p{L}.'-]+(?:\\s\\p{Lu}[\\p{L}.'-]+)?"
        private const val NOT_A_CITY = "(?!(?:Order|Ref|Reference|Room|Code|Pin|Otp|OTP|Total|Amount|Invoice|Id|ID|No|Account|" +
            "Balance|Txn|Transaction|Flight|Train|Seat|Gate|Platform|Page|Version|Year|Model|Item|Qty|Ticket|Booking|" +
            "Pnr|PNR|Batch|Employee|Roll|Reg|Policy|Case|Customer|Member|Plan|Hall)\\b)"

        /** Specific enough alone. */
        private val STRONG_POSTCODE = listOf(
            Regex("\\b$CITY,\\s*[A-Z]{2}\\s+\\d{5}(?:-\\d{4})?\\b"),          // Springfield, IL 62704
            Regex("\\b[A-Z]{1,2}\\d[A-Z\\d]?\\s+\\d[A-Z]{2}\\b"),               // NW1 6XE (UK)
        )

        /** City + postcode: only with a label or under a street line. */
        private val POSTCODE = STRONG_POSTCODE + listOf(
            Regex("\\b$NOT_A_CITY$CITY\\s*[,-]?\\s*[1-8]\\d{2}\\s?\\d{3}\\b"),   // Bengaluru 560001 (IN PIN)
            Regex("\\b$NOT_A_CITY$CITY\\s*,?\\s*\\d{5}\\b"),                      // Berlin 10115
            Regex("\\b\\d{5}\\s+\\p{Lu}\\p{L}+"),                                  // 10115 Berlin, 75003 Paris
            Regex("\\b\\d{4}\\s?[A-Z]{2}\\s+\\p{Lu}\\p{L}+"),                     // 1012 AB Amsterdam
        )
    }
}
