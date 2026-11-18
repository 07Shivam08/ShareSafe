package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.Confidence
import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.LabelledValues
import com.sharesafe.app.domain.text.TextIndex

/**
 * Personal ID numbers that have no fixed format, recognised by their label: college enrolment and
 * roll numbers, login / customer / member IDs, policy and consumer numbers, hospital UHIDs…
 * ("Enrollment No. : 0103CS990001", "Login ID : 22233344455", "Scholar No. : 02-99-123").
 *
 * The value must start right after the label (or directly under it) and contain at least 3 digits.
 * Order, invoice and transaction numbers are not personal IDs: see [ReferenceNumberDetector].
 */
class LabelledIdDetector : TextDetector {

    override val region: Region? = null

    private val values = LabelledValues(LABELS)

    /** One token, optionally followed by digit groups: "0103CS990001", "02-99-123", "1234 5678 9012". */
    private val token = Regex("[A-Za-z0-9][A-Za-z0-9\\-/.]*(?: [0-9]{2,6}){0,3}")
    private val lonePiece = Regex("[0-9][0-9\\-/]{0,7}")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        val out = ArrayList<TextMatch>()
        for (hit in values.find(index)) {
            val m = token.matchAt(text, hit.valueStart) ?: continue
            val raw = minOf(m.range.last + 1, hit.lineEnd)
            var e = raw
            while (e > hit.valueStart && text[e - 1] in "./-") e--
            val value = text.substring(hit.valueStart, e)
            if (value.length < 4 || value.count(Char::isDigit) < 3) continue
            val reason = "ID number · after '${hit.label.trim()}'"
            out += TextMatch(hit.valueStart, e, SensitiveType.ID_NUMBER, DetectionSource.KEYWORD, reason, Confidence.MEDIUM)
            // Wrapped: "Scholar No. : 83-20-" / "736". OCR may drop the trailing hyphen, so a value that
            // ends its line also continues when the next line is just a short run of digits.
            val endsWithSeparator = text[raw - 1] in "-/"
            val endsLine = text.substring(raw, hit.lineEnd).isBlank()
            if (!endsWithSeparator && !endsLine) continue
            val next = values.continuation(index, hit) ?: continue
            val piece = next.text.trim()
            val n = token.matchAt(text, next.start) ?: continue
            val nEnd = minOf(n.range.last + 1, next.end)
            val continues = if (endsWithSeparator) text.substring(next.start, nEnd).any(Char::isDigit) else lonePiece.matches(piece)
            if (continues) {
                out += TextMatch(next.start, nEnd, SensitiveType.ID_NUMBER, DetectionSource.KEYWORD, reason, Confidence.MEDIUM)
            }
        }
        return out.distinctBy { it.start }
    }

    companion object {
        val LABELS = listOf(
            "enrol?ment", "enrol?lment", "scholar", "roll", "registration", "reg", "student id", "student",
            "admission", "application", "admit card", "hall ticket", "seat", "candidate id",
            "login id", "user id", "userid", "username", "customer id", "customer", "client id", "member id",
            "membership", "employee id", "employee", "emp id", "emp code", "staff id", "account id",
            "policy", "consumer", "crn", "cif", "uan", "pf", "esic", "abha", "uhid", "mrn", "patient id",
            "voter id", "epic", "licen[cs]e", "dl", "ration card", "certificate", "id",
        )
    }
}
