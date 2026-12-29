package hu.selmec.notak.desktop.audio

import java.io.IOException

/**
 * An Ogg Opus file split into Opus packets. Our recordings are around 600 KB, so the whole file is
 * kept in memory, which makes seeking a plain lookup.
 */
internal class OggOpusFile private constructor(
    val packets: List<ByteArray>,
    /** Position of each packet's first sample at 48 kHz, plus one closing entry. */
    private val packetStarts: LongArray,
    /** Decoder warm-up samples at the start that must not be played. */
    val preSkip: Int,
    /** Playable length in 48 kHz samples. */
    val totalSamples: Long,
) {
    /** Index of the packet that contains [sample], counted from the start of the stream. */
    fun packetAt(sample: Long): Int {
        val found = packetStarts.binarySearch(sample)
        val index = if (found >= 0) found else -found - 2
        return index.coerceIn(0, (packets.size - 1).coerceAtLeast(0))
    }

    fun startOf(packet: Int): Long = packetStarts[packet]

    companion object {
        private const val PAGE_HEADER_SIZE = 27

        fun parse(data: ByteArray): OggOpusFile {
            val raw = ArrayList<ByteArray>()
            var partial = ByteArray(0)
            var lastGranule = 0L
            var pos = 0
            while (pos + PAGE_HEADER_SIZE <= data.size) {
                if (!data.matches(pos, "OggS")) throw IOException("Broken Ogg page at byte $pos")
                val granule = data.le(pos + 6, 8)
                val segments = data[pos + 26].toInt() and 0xFF
                var body = pos + PAGE_HEADER_SIZE + segments
                if (body > data.size) break
                for (i in 0 until segments) {
                    val length = data[pos + PAGE_HEADER_SIZE + i].toInt() and 0xFF
                    if (body + length > data.size) throw IOException("Truncated Ogg file")
                    partial += data.copyOfRange(body, body + length)
                    body += length
                    // A segment shorter than 255 bytes closes the packet, even across pages
                    if (length < 255) {
                        raw += partial
                        partial = ByteArray(0)
                    }
                }
                if (granule > 0L) lastGranule = granule
                pos = body
            }

            val head = raw.getOrNull(0)
            if (head == null || head.size < 19 || !head.matches(0, "OpusHead")) {
                throw IOException("Not an Ogg Opus file")
            }
            val preSkip = head.le(10, 2).toInt()
            // The second packet is OpusTags
            val packets = raw.drop(2).filter { it.isNotEmpty() }

            val starts = LongArray(packets.size + 1)
            packets.forEachIndexed { i, packet -> starts[i + 1] = starts[i] + samplesIn(packet) }
            val end = if (lastGranule > 0L) minOf(lastGranule, starts.last()) else starts.last()
            return OggOpusFile(packets, starts, preSkip, (end - preSkip).coerceAtLeast(0L))
        }

        /** Packet duration in 48 kHz samples, from the TOC byte (RFC 6716, section 3.1). */
        internal fun samplesIn(packet: ByteArray): Int {
            val toc = packet[0].toInt() and 0xFF
            val config = toc shr 3
            val frame = when {
                config < 12 -> intArrayOf(480, 960, 1920, 2880)[config and 3]
                config < 16 -> intArrayOf(480, 960)[config and 1]
                else -> intArrayOf(120, 240, 480, 960)[config and 3]
            }
            val frames = when (toc and 3) {
                0 -> 1
                1, 2 -> 2
                else -> if (packet.size > 1) packet[1].toInt() and 0x3F else 0
            }
            return frame * frames
        }

        private fun ByteArray.matches(offset: Int, magic: String): Boolean =
            offset + magic.length <= size && magic.indices.all { this[offset + it] == magic[it].code.toByte() }

        private fun ByteArray.le(offset: Int, bytes: Int): Long {
            var value = 0L
            for (i in bytes - 1 downTo 0) value = (value shl 8) or (this[offset + i].toLong() and 0xFF)
            return value
        }
    }
}
