package hu.selmec.notak.desktop.audio

import hu.selmec.notak.data.Song
import hu.selmec.notak.player.QueueTrack
import hu.selmec.notak.player.RepeatMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayQueueTest {
    private fun track(id: String) = QueueTrack(id, Song(id = id, title = id), 0)
    private fun queueOf(ids: String, start: Int = 0) =
        PlayQueue(Random(1)).apply { set(ids.map { track(it.toString()) }, start) }

    private val PlayQueue.ids get() = tracks.joinToString("") { it.queueId }
    private val PlayQueue.now get() = current?.queueId

    @Test
    fun `plays in order and stops at the end`() {
        val q = queueOf("abc")
        assertTrue(q.advanceAfterEnd())
        assertTrue(q.advanceAfterEnd())
        assertEquals("c", q.now)
        assertFalse(q.hasNext)
        assertFalse(q.advanceAfterEnd())
        assertEquals("c", q.now)
    }

    @Test
    fun `repeat all wraps both ways, repeat one stays but can be skipped by hand`() {
        val q = queueOf("abc", start = 2).apply { repeat = RepeatMode.ALL }
        assertTrue(q.advanceAfterEnd())
        assertEquals("a", q.now)
        assertTrue(q.previous())
        assertEquals("c", q.now)

        q.repeat = RepeatMode.ONE
        q.jumpTo(0)
        assertTrue(q.advanceAfterEnd())
        assertEquals("a", q.now)
        assertTrue(q.next())
        assertEquals("b", q.now)
    }

    @Test
    fun `shuffle plays every track once from any start`() {
        for (start in 0..5) {
            val q = queueOf("abcdef", start).apply { shuffle = true }
            val played = mutableListOf(q.now)
            while (q.advanceAfterEnd()) played += q.now
            assertEquals(6, played.toSet().size)
            assertEquals(6, played.size)
        }
    }

    @Test
    fun `adds after the current track or at the end`() {
        for (shuffled in listOf(false, true)) {
            val q = queueOf("abc", start = 1).apply { shuffle = shuffled }
            q.addNext(track("x"))
            q.addLast(track("z"))
            assertEquals("abxcz", q.ids)
            q.next()
            assertEquals("x", q.now)
        }
    }

    @Test
    fun `removing keeps the current track or picks its neighbour`() {
        val q = queueOf("abcd", start = 2)
        assertFalse(q.removeAt(0))
        assertEquals("c", q.now)
        assertTrue(q.removeAt(1))
        assertEquals("d", q.now)
        assertTrue(q.removeAt(1))
        assertEquals("b", q.now)
        assertTrue(q.removeAt(0))
        assertNull(q.current)
    }

    @Test
    fun `moving a track keeps the current one playing`() {
        val q = queueOf("abcd", start = 1)
        q.move(1, 3)
        assertEquals("acdb", q.ids)
        assertEquals("b", q.now)
        assertFalse(q.hasNext)
        q.move(0, 3)
        assertEquals("cdba", q.ids)
        assertTrue(q.next())
        assertEquals("a", q.now)
    }
}
