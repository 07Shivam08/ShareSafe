package com.sharesafe.app.domain.png

/**
 * Reads PNG chunk names without decoding pixels. Used twice:
 *  - at runtime, every output is checked before it is shared (fail closed if metadata is found);
 *  - in unit tests, to prove the guarantee.
 */
object PngInspector {

    private val SIGNATURE = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)

    /** Chunks that can carry personal data: EXIF (incl. GPS), free text, timestamps. */
    val METADATA_CHUNKS = setOf("eXIf", "tEXt", "zTXt", "iTXt", "tIME")

    fun isPng(bytes: ByteArray) = bytes.size >= 8 && (0 until 8).all { bytes[it] == SIGNATURE[it] }

    fun chunkTypes(bytes: ByteArray): List<String> {
        require(isPng(bytes)) { "Not a PNG" }
        val out = ArrayList<String>()
        var pos = 8
        while (pos + 8 <= bytes.size) {
            val len = ((bytes[pos].toInt() and 0xFF) shl 24) or ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or (bytes[pos + 3].toInt() and 0xFF)
            if (len < 0) break
            val type = String(bytes, pos + 4, 4, Charsets.US_ASCII)
            out += type
            pos += 12 + len // length + type + data + crc
            if (type == "IEND") break
        }
        return out
    }

    fun metadataChunks(bytes: ByteArray): List<String> = chunkTypes(bytes).filter { it in METADATA_CHUNKS }

    fun hasMetadata(bytes: ByteArray): Boolean = metadataChunks(bytes).isNotEmpty()
}
