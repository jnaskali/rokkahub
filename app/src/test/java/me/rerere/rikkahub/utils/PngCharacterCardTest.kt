package me.rerere.rikkahub.utils

import com.drew.imaging.ImageMetadataReader
import com.drew.imaging.png.PngChunkType
import com.drew.metadata.png.PngDirectory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.CRC32

class PngCharacterCardTest {
    @Test
    fun `the card is written as a chara chunk before IEND and reads back`() {
        val png = PngCharacterCard.withCharacterCard(minimalPng(), """{"spec":"chara_card_v2"}""")

        assertArrayEquals(SIGNATURE, png.copyOfRange(0, 8))
        // Everything before IEND is untouched and the new chunk sits right before it
        val original = minimalPng()
        assertArrayEquals(original.copyOfRange(0, original.size - 12), png.copyOfRange(0, original.size - 12))
        assertArrayEquals(
            original.copyOfRange(original.size - 12, original.size),
            png.copyOfRange(png.size - 12, png.size)
        )
        assertEquals(listOf("IHDR", "IDAT", "tEXt", "IEND"), chunkTypes(png))
    }

    @Test
    fun `the chunk value is the base64 of the card json`() {
        val cardJson = """{"spec":"chara_card_v2","data":{"name":"Alice 𝄞"}}"""
        val png = PngCharacterCard.withCharacterCard(minimalPng(), cardJson)

        val value = PngCharacterCard.readTextChunk(png, PngCharacterCard.KEYWORD)
        assertEquals(cardJson, String(Base64.getDecoder().decode(value!!)))
    }

    @Test
    fun `the inserted chunk carries a valid CRC`() {
        val png = PngCharacterCard.withCharacterCard(minimalPng(), "{}")
        val offset = offsetOf(png, "tEXt")

        val length = readInt(png, offset)
        val expected = CRC32().apply { update(png, offset + 4, 4 + length) }.value.toInt()
        assertEquals(expected, readInt(png, offset + 8 + length))
    }

    @Test
    fun `a png without the chunk reads as null`() {
        assertNull(PngCharacterCard.readTextChunk(minimalPng(), PngCharacterCard.KEYWORD))
    }

    @Test
    fun `not a png is rejected`() {
        assertThrows<IllegalArgumentException> { PngCharacterCard.withCharacterCard(byteArrayOf(1, 2, 3), "{}") }
    }

    @Test
    fun `a png with trailing data after IEND is rejected`() {
        assertThrows<IllegalArgumentException> {
            PngCharacterCard.withCharacterCard(
                minimalPng() + byteArrayOf(0),
                "{}"
            )
        }
    }

    @Test
    fun `the importer's metadata reader finds the card`() {
        val cardJson = """{"spec":"chara_card_v2","data":{"name":"Alice"}}"""
        val png = PngCharacterCard.withCharacterCard(minimalPng(), cardJson)

        // The same lookup as ImageUtils.getTavernCharacterMeta
        val metadata = ImageMetadataReader.readMetadata(ByteArrayInputStream(png))
        val value = metadata.getDirectoriesOfType(PngDirectory::class.java)
            .first { it.pngChunkType == PngChunkType.tEXt }
            .getString(PngDirectory.TAG_TEXTUAL_DATA)

        assertEquals("[chara: " + Base64.getEncoder().encodeToString(cardJson.toByteArray()) + "]", value)
    }

    private fun minimalPng(): ByteArray =
        SIGNATURE + chunk("IHDR", ByteArray(13)) + chunk("IDAT", byteArrayOf(1, 2, 3)) + chunk("IEND", ByteArray(0))

    private fun chunk(type: String, data: ByteArray): ByteArray {
        val out = ByteArray(12 + data.size)
        writeInt(out, 0, data.size)
        type.toByteArray(Charsets.US_ASCII).copyInto(out, 4)
        data.copyInto(out, 8)
        writeInt(out, 8 + data.size, CRC32().apply { update(out, 4, 4 + data.size) }.value.toInt())
        return out
    }

    private fun chunkTypes(png: ByteArray): List<String> {
        val types = mutableListOf<String>()
        var offset = 8
        while (offset + 12 <= png.size) {
            types += String(png, offset + 4, 4, Charsets.US_ASCII)
            offset += 12 + readInt(png, offset)
        }
        return types
    }

    private fun offsetOf(png: ByteArray, type: String): Int {
        var offset = 8
        while (String(png, offset + 4, 4, Charsets.US_ASCII) != type) offset += 12 + readInt(png, offset)
        return offset
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or (bytes[offset + 3].toInt() and 0xFF)

    private fun writeInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (e: T) {
            return
        }
        throw AssertionError("Expected ${T::class.java}")
    }

    companion object {
        private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
