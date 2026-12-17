package me.rerere.rikkahub.utils

import java.util.Base64
import java.util.zip.CRC32

/**
 * Writes a SillyTavern character card into the `tEXt` chunk of a PNG. Pure byte code, so it runs
 * on the JVM in unit tests; the chunk is read back by [ImageUtils.getTavernCharacterMeta].
 */
object PngCharacterCard {
    /** The keyword every character card reader looks for; the value is the base64 of the card JSON */
    const val KEYWORD = "chara"

    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private const val IEND = "IEND"

    fun withCharacterCard(png: ByteArray, cardJson: String): ByteArray =
        withTextChunk(png, KEYWORD, Base64.getEncoder().encodeToString(cardJson.toByteArray(Charsets.UTF_8)))

    /**
     * Returns [png] with a `tEXt` chunk of [keyword] and [text] inserted before `IEND`. The input
     * must be a PNG that ends with `IEND`; otherwise an [IllegalArgumentException] is thrown.
     */
    fun withTextChunk(png: ByteArray, keyword: String, text: String): ByteArray {
        val insertAt = iendOffset(png)
        val chunk = textChunk(keyword, text)
        return png.copyOfRange(0, insertAt) + chunk + png.copyOfRange(insertAt, png.size)
    }

    /** The value of the `tEXt` chunk with [keyword], or null when the PNG has none */
    fun readTextChunk(png: ByteArray, keyword: String): String? {
        var offset = SIGNATURE.size
        while (offset + 12 <= png.size) {
            val length = readInt(png, offset)
            val type = String(png, offset + 4, 4, Charsets.US_ASCII)
            if (type == "tEXt") {
                val data = png.copyOfRange(offset + 8, offset + 8 + length)
                val separator = data.indexOf(0)
                if (separator > 0 && String(data, 0, separator, Charsets.ISO_8859_1) == keyword) {
                    return String(data, separator + 1, data.size - separator - 1, Charsets.ISO_8859_1)
                }
            }
            if (type == IEND) return null
            offset += 12 + length
        }
        return null
    }

    private fun iendOffset(png: ByteArray): Int {
        require(png.size >= SIGNATURE.size + 12 && SIGNATURE.contentEquals(png.copyOfRange(0, SIGNATURE.size))) {
            "Not a PNG image"
        }
        var offset = SIGNATURE.size
        while (true) {
            require(offset + 12 <= png.size) { "Truncated PNG chunk" }
            val length = readInt(png, offset)
            require(length >= 0 && offset + 12 + length <= png.size) { "Truncated PNG chunk" }
            val type = String(png, offset + 4, 4, Charsets.US_ASCII)
            if (type == IEND) {
                require(length == 0 && offset + 12 == png.size) { "Trailing data after IEND" }
                return offset
            }
            offset += 12 + length
        }
    }

    // length (4) + "tEXt" + keyword + NUL + text + CRC over type and data
    private fun textChunk(keyword: String, text: String): ByteArray {
        val data = keyword.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) + text.toByteArray(Charsets.ISO_8859_1)
        val chunk = ByteArray(12 + data.size)
        writeInt(chunk, 0, data.size)
        "tEXt".toByteArray(Charsets.US_ASCII).copyInto(chunk, 4)
        data.copyInto(chunk, 8)
        val crc = CRC32()
        crc.update(chunk, 4, 4 + data.size)
        writeInt(chunk, 8 + data.size, crc.value.toInt())
        return chunk
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun writeInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }
}
