package com.sharesafe.app.domain.png

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

/** Same as [PngInspector] but walks a stream, skipping pixel data, so big outputs never sit in RAM. */
object PngStreamInspector {
    fun chunkTypes(input: InputStream): List<String> {
        val din = DataInputStream(input.buffered())
        val sig = ByteArray(8)
        din.readFully(sig)
        require(PngInspector.isPng(sig)) { "Not a PNG" }
        val out = ArrayList<String>()
        try {
            while (true) {
                val len = din.readInt()
                val typeBytes = ByteArray(4)
                din.readFully(typeBytes)
                val type = String(typeBytes, Charsets.US_ASCII)
                out += type
                var toSkip = len.toLong() + 4 // data + CRC
                while (toSkip > 0) {
                    val s = din.skip(toSkip)
                    if (s <= 0) { if (din.read() < 0) throw EOFException(); toSkip-- } else toSkip -= s
                }
                if (type == "IEND") break
            }
        } catch (_: EOFException) {
        }
        return out
    }

    fun hasMetadata(input: InputStream) = chunkTypes(input).any { it in PngInspector.METADATA_CHUNKS }
}
