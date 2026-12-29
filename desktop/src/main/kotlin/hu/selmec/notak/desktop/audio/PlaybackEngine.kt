package hu.selmec.notak.desktop.audio

import hu.selmec.notak.desktop.audio.OpusTrackReader.Companion.BYTES_PER_FRAME
import hu.selmec.notak.desktop.audio.OpusTrackReader.Companion.CHANNELS
import hu.selmec.notak.desktop.audio.OpusTrackReader.Companion.SAMPLE_RATE
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/**
 * Plays one recording at a time on its own thread. All public functions only queue a command, so
 * they are safe to call from the UI thread.
 *
 * Every [load] carries an id that comes back in the callbacks. A track can end at the very moment
 * the user picks another one, and the id lets the caller drop that late event.
 */
internal class PlaybackEngine(
    private val onEnded: (loadId: Long) -> Unit,
    private val onError: (loadId: Long, error: Exception) -> Unit,
    private val openLine: () -> SourceDataLine = ::openDefaultLine,
) {
    private sealed interface Command {
        data class Load(val id: Long, val file: File) : Command
        data class Seek(val positionMs: Long) : Command
        data object Play : Command
        data object Pause : Command
        data object Stop : Command
        data object Quit : Command
    }

    private val commands = LinkedBlockingQueue<Command>()

    @Volatile
    var positionMs: Long = 0L
        private set

    /** Sample multiplier, 0 to 1. Heard after the line buffer runs out, so within 200 ms. */
    @Volatile
    var gain: Float = 1f

    @Volatile
    private var loadedDuration: Pair<Long, Long>? = null

    // Only touched by the audio thread
    private var loadId = 0L
    private var track: OpusTrackReader? = null
    private var line: SourceDataLine? = null
    private var playing = false
    private var fullyWritten = false
    private var writtenSamples = 0L

    init {
        thread(name = "opus-playback", isDaemon = true) { run() }
    }

    /** Real length of the recording loaded as [loadId], or null if it isn't open yet. */
    fun durationMs(loadId: Long): Long? = loadedDuration?.takeIf { it.first == loadId }?.second

    fun load(id: Long, file: File) = send(Command.Load(id, file))
    fun play() = send(Command.Play)
    fun pause() = send(Command.Pause)
    fun seekTo(positionMs: Long) = send(Command.Seek(positionMs))
    fun stop() = send(Command.Stop)
    fun release() = send(Command.Quit)

    private fun send(command: Command) {
        commands.put(command)
    }

    private fun run() {
        while (true) {
            val command = when {
                !playing -> commands.take()
                fullyWritten -> commands.poll(20, TimeUnit.MILLISECONDS)
                else -> commands.poll()
            }
            if (command == Command.Quit) {
                unload()
                return
            }
            try {
                if (command != null) handle(command) else pump()
            } catch (e: Exception) {
                val failed = loadId
                unload()
                onError(failed, e)
            }
        }
    }

    private fun handle(command: Command) {
        when (command) {
            is Command.Load -> {
                unload()
                loadId = command.id
                val opened = OpusTrackReader(OggOpusFile.parse(command.file.readBytes()))
                track = opened
                loadedDuration = command.id to opened.totalSamples * 1000 / SAMPLE_RATE
                // Reopened for every track, so a changed default output device is picked up
                line = openLine()
            }

            is Command.Seek -> track?.let { t ->
                val sample = (command.positionMs * SAMPLE_RATE / 1000).coerceIn(0L, t.totalSamples)
                line?.stop()
                line?.flush()
                t.seekTo(sample)
                writtenSamples = sample
                fullyWritten = false
                positionMs = command.positionMs
                if (playing) line?.start()
            }

            Command.Play -> if (track != null) {
                line?.start()
                playing = true
            }

            Command.Pause -> {
                line?.stop()
                playing = false
            }

            Command.Stop -> unload()
            Command.Quit -> Unit
        }
    }

    private fun pump() {
        val currentTrack = track ?: return
        val currentLine = line ?: return
        if (!fullyWritten) {
            val chunk = currentTrack.read()
            if (chunk == null) {
                fullyWritten = true
            } else {
                applyGain(chunk, gain)
                currentLine.write(chunk, 0, chunk.size)
                writtenSamples += chunk.size / BYTES_PER_FRAME
            }
        }
        val buffered = (currentLine.bufferSize - currentLine.available()).coerceAtLeast(0) / BYTES_PER_FRAME
        positionMs = (writtenSamples - buffered).coerceAtLeast(0L) * 1000 / SAMPLE_RATE

        if (fullyWritten && buffered <= END_TOLERANCE_SAMPLES) {
            // Some drivers never report a completely empty buffer, so let the tail out explicitly
            currentLine.drain()
            currentLine.stop()
            playing = false
            onEnded(loadId)
        }
    }

    private fun unload() {
        line?.run {
            stop()
            flush()
            close()
        }
        line = null
        track = null
        playing = false
        fullyWritten = false
        writtenSamples = 0L
        positionMs = 0L
    }

    private companion object {
        /** 10 ms. */
        const val END_TOLERANCE_SAMPLES = SAMPLE_RATE / 100
        const val LINE_BUFFER_BYTES = SAMPLE_RATE / 5 * BYTES_PER_FRAME

        fun openDefaultLine(): SourceDataLine {
            val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, CHANNELS, true, false)
            return AudioSystem.getSourceDataLine(format).apply { open(format, LINE_BUFFER_BYTES) }
        }
    }
}

/** Scales little-endian 16-bit samples in place. */
internal fun applyGain(pcm: ByteArray, gain: Float) {
    if (gain >= 1f) return
    for (i in pcm.indices step 2) {
        val sample = (pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)
        val scaled = (sample * gain).toInt()
        pcm[i] = scaled.toByte()
        pcm[i + 1] = (scaled shr 8).toByte()
    }
}
