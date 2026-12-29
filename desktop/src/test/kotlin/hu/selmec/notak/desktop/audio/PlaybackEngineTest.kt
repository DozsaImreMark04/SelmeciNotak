package hu.selmec.notak.desktop.audio

import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.SourceDataLine
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs the real decoder thread against a sound card that swallows everything immediately. */
class PlaybackEngineTest {
    private val assets = File(System.getProperty("selmec.assets"), "audio")
    private val shortest = assets.listFiles()!!.minBy { it.length() }
    private val events = LinkedBlockingQueue<String>()
    private val written = AtomicLong()

    private val line = Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(SourceDataLine::class.java),
    ) { _, method, args ->
        when (method.name) {
            "write" -> (args[2] as Int).also { written.addAndGet(it.toLong()) }
            "getBufferSize", "available" -> 38_400
            else -> null
        }
    } as SourceDataLine

    private val engine = PlaybackEngine(
        onEnded = { events += "ended $it" },
        onError = { id, _ -> events += "error $id" },
        openLine = { line },
    )

    @AfterTest
    fun release() = engine.release()

    @Test
    fun `plays a file to its end and reports it once`() {
        engine.load(1, shortest)
        engine.play()
        assertEquals("ended 1", events.poll(20, TimeUnit.SECONDS))
        val expected = OggOpusFile.parse(shortest.readBytes()).totalSamples
        assertEquals(expected * OpusTrackReader.BYTES_PER_FRAME, written.get())
        assertEquals(expected * 1000 / 48_000, engine.positionMs)
        assertEquals(null, events.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `stays silent until played and seeks while paused`() {
        val total = OggOpusFile.parse(shortest.readBytes()).totalSamples
        engine.load(1, shortest)
        engine.seekTo(1_000)
        Thread.sleep(200)
        assertEquals(0, written.get())
        assertEquals(1_000, engine.positionMs)
        engine.play()
        assertEquals("ended 1", events.poll(20, TimeUnit.SECONDS))
        assertEquals((total - 48_000) * OpusTrackReader.BYTES_PER_FRAME, written.get())
    }

    @Test
    fun `a missing file is an error and the next one still plays`() {
        engine.load(1, File("missing.ogg"))
        engine.play()
        assertEquals("error 1", events.poll(5, TimeUnit.SECONDS))
        engine.load(2, shortest)
        engine.play()
        assertEquals("ended 2", events.poll(20, TimeUnit.SECONDS))
        assertTrue(events.isEmpty())
    }
}
