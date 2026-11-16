package com.sharesafe.app.domain.model

/** OCR output in plain Kotlin, so domain code and tests never touch ML Kit types. */
data class OcrWord(val text: String, val quad: Quad)

data class OcrLine(val words: List<OcrWord>)

data class OcrBlock(val lines: List<OcrLine>)

data class OcrPage(val blocks: List<OcrBlock>, val width: Int, val height: Int) {
    val lines get() = blocks.flatMap { it.lines }
}
