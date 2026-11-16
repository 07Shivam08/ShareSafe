package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/**
 * Email regex, tolerant of common OCR noise. In the standard build ML Kit entity extraction also
 * finds emails; this is the only email finder in the airgapped build.
 *
 * OCR noise seen on device (see OcrNoiseTest):
 *  - a stray space around '@'            "m.rossi @mail.test"
 *  - a stray space after a domain dot    "jcarter@example. com"
 *  - a dropped '_' that splits the user  "lena f@mail.test"  (the word before is pulled in,
 *    unless it is a label like "mail", "email", "to" or a capitalised word)
 */
class EmailDetector : TextDetector {

    override val region: Region? = null

    private val label = "[A-Za-z0-9](?:[A-Za-z0-9\\-]{0,62}[A-Za-z0-9])?"
    /** A domain dot, optionally followed by one OCR space — only before a lowercase word, so "x@y.com. Next" stays out. */
    private val dot = "(?:\\.|\\. (?=[a-z]))"
    private val pattern = Regex(
        "(?<![A-Za-z0-9._%+\\-])[A-Za-z0-9][A-Za-z0-9._%+\\-]{0,63} ?@ ?$label" +
            "(?:$dot$label)*$dot[A-Za-z]{2,24}(?![A-Za-z0-9\\-]|\\.[A-Za-z0-9])",
    )
    private val fragment = Regex("[a-z0-9][a-z0-9._\\-]{0,29}")

    override fun detect(index: TextIndex): List<TextMatch> {
        val text = index.text
        return pattern.findAll(text).map { m ->
            var s = m.range.first
            // Pull in one preceding lowercase fragment (dropped underscore), never a label word.
            if (s >= 2 && text[s - 1] == ' ') {
                var p = s - 1
                while (p > 0 && text[p - 1] != ' ' && text[p - 1] != '\n') p--
                val word = text.substring(p, s - 1)
                if (fragment.matches(word) && word !in LABEL_WORDS) s = p
            }
            TextMatch(s, m.range.last + 1, SensitiveType.EMAIL, DetectionSource.FORMAT, "Email address format")
        }.toList()
    }

    private companion object {
        val LABEL_WORDS = setOf(
            "mail", "email", "e-mail", "to", "at", "or", "and", "id", "contact", "me", "is", "on", "from",
            "sent", "via", "write", "reach", "ping", "us", "cc", "bcc", "reply", "send", "the", "your", "my",
        )
    }
}
