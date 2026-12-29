package hu.selmec.notak.desktop.audio

import io.github.jaredmdobson.concentus.OpusDecoder

/** Decodes one recording into interleaved 16-bit stereo PCM at 48 kHz, with sample-exact seeking. */
internal class OpusTrackReader(private val file: OggOpusFile) {
    // Opus upmixes mono streams by itself, so the output format is always the same
    private var decoder = OpusDecoder(SAMPLE_RATE, CHANNELS)
    private val pcm = ShortArray(MAX_PACKET_SAMPLES * CHANNELS)

    private var nextPacket = 0

    /** Samples before this stream position are decoded but dropped. */
    private var audibleFrom = file.preSkip.toLong()

    val totalSamples: Long get() = file.totalSamples

    fun seekTo(sample: Long) {
        audibleFrom = file.preSkip + sample.coerceIn(0L, file.totalSamples)
        // The decoder needs about 80 ms of history before its output is correct (RFC 7845, 4.6)
        nextPacket = file.packetAt((audibleFrom - PRE_ROLL_SAMPLES).coerceAtLeast(0L))
        decoder = OpusDecoder(SAMPLE_RATE, CHANNELS)
    }

    /** Next chunk as little-endian bytes, or null at the end of the recording. */
    fun read(): ByteArray? {
        val end = file.preSkip + file.totalSamples
        while (nextPacket < file.packets.size) {
            val start = file.startOf(nextPacket)
            if (start >= end) return null
            val packet = file.packets[nextPacket++]
            val decoded = decoder.decode(packet, 0, packet.size, pcm, 0, MAX_PACKET_SAMPLES, false)

            val from = (audibleFrom - start).coerceIn(0L, decoded.toLong()).toInt()
            val to = (end - start).coerceIn(0L, decoded.toLong()).toInt()
            if (from >= to) continue

            val out = ByteArray((to - from) * BYTES_PER_FRAME)
            var o = 0
            for (i in from * CHANNELS until to * CHANNELS) {
                val value = pcm[i].toInt()
                out[o++] = value.toByte()
                out[o++] = (value shr 8).toByte()
            }
            return out
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
        const val BYTES_PER_FRAME = CHANNELS * 2

        /** 120 ms, the longest packet Opus allows. */
        private const val MAX_PACKET_SAMPLES = 5_760
        private const val PRE_ROLL_SAMPLES = 3_840L
    }
}
