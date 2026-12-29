package hu.selmec.notak.desktop.audio

import hu.selmec.notak.data.CatalogData
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OpusTrackReaderTest {
    private val assets = File(System.getProperty("selmec.assets"))
    private val recordings = Json { ignoreUnknownKeys = true }
        .decodeFromString<CatalogData>(assets.resolve("catalog.json").readText())
        .songs.flatMap { it.recordings }.distinctBy { it.file }

    private fun parse(file: String) = OggOpusFile.parse(assets.resolve(file).readBytes())

    private fun OpusTrackReader.readAll(limit: Int = Int.MAX_VALUE): ByteArray {
        val chunks = generateSequence { read() }
        var size = 0
        return chunks.takeWhile { chunk -> (size < limit).also { size += chunk.size } }
            .fold(java.io.ByteArrayOutputStream()) { out, chunk -> out.apply { write(chunk) } }
            .toByteArray()
    }

    @Test
    fun `every bundled recording parses, and lengths agree with the catalog`() {
        assertTrue(recordings.size > 400)
        val off = recordings.filter {
            val seconds = parse(it.file).totalSamples / 48_000.0
            assertTrue(seconds > 1, it.file)
            abs(seconds - it.duration) > 0.3
        }
        // A few entries are off in the catalog itself, a parser bug would hit far more
        assertTrue(off.size <= recordings.size / 100, "Wrong length: ${off.map { it.file }}")
    }

    @Test
    fun `decodes exactly the playable length, and it is not silence`() {
        val file = parse(recordings.minBy { it.duration }.file)
        val pcm = OpusTrackReader(file).readAll()
        assertEquals(file.totalSamples * OpusTrackReader.BYTES_PER_FRAME, pcm.size.toLong())
        assertTrue(pcm.any { abs(it.toInt()) > 20 })
    }

    @Test
    fun `seeking lands on the same audio as playing through`() {
        val file = parse(recordings.minBy { it.duration }.file)
        val whole = samples(OpusTrackReader(file).readAll())
        val start = file.totalSamples / 2 + 123
        val sought = samples(OpusTrackReader(file).apply { seekTo(start) }.readAll(limit = 48_000))

        val expected = whole.copyOfRange((start * 2).toInt(), (start * 2).toInt() + sought.size)
        // The warm-up doesn't restore the decoder bit for bit, but the signal has to match
        val error = rms(IntArray(sought.size) { sought[it] - expected[it] })
        assertTrue(error < rms(expected) * 0.1, "error $error vs. signal ${rms(expected)}")
    }

    @Test
    fun `seeking to the end yields nothing and back to zero yields everything`() {
        val file = parse(recordings.minBy { it.duration }.file)
        val reader = OpusTrackReader(file)
        val first = reader.readAll()
        reader.seekTo(file.totalSamples)
        assertEquals(0, reader.readAll().size)
        reader.seekTo(0)
        assertContentEquals(first, reader.readAll())
    }

    @Test
    fun `gain scales samples and keeps their sign`() {
        val pcm = byteArrayOf(0x10, 0x27, 0xF0.toByte(), 0xD8.toByte()) // 10000, -10000
        applyGain(pcm, 0.5f)
        assertContentEquals(intArrayOf(5000, -5000), samples(pcm))
        applyGain(pcm, 0f)
        assertContentEquals(intArrayOf(0, 0), samples(pcm))
    }

    @Test
    fun `rejects files that are not Ogg Opus`() {
        assertFailsWith<IOException> { OggOpusFile.parse(ByteArray(100)) }
        assertFailsWith<IOException> { OggOpusFile.parse(ByteArray(0)) }
    }

    private fun samples(pcm: ByteArray) = IntArray(pcm.size / 2) {
        (pcm[it * 2].toInt() and 0xFF) or (pcm[it * 2 + 1].toInt() shl 8)
    }

    private fun rms(values: IntArray) = kotlin.math.sqrt(values.sumOf { it.toDouble() * it } / values.size)
}
