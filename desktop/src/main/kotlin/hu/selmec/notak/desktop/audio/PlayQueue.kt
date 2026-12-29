package hu.selmec.notak.desktop.audio

import hu.selmec.notak.player.QueueTrack
import hu.selmec.notak.player.RepeatMode
import kotlin.random.Random

/** The play queue: what comes next, with shuffle and repeat. Knows nothing about audio or UI. */
internal class PlayQueue(private val random: Random = Random.Default) {
    var tracks: List<QueueTrack> = emptyList()
        private set
    var index: Int = -1
        private set
    var repeat: RepeatMode = RepeatMode.OFF

    var shuffle: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            rebuildOrder()
        }

    /** Queue ids in playing order. */
    private var order: List<String> = emptyList()

    val current: QueueTrack? get() = tracks.getOrNull(index)
    val hasNext: Boolean get() = neighbour(+1) != null
    val hasPrevious: Boolean get() = neighbour(-1) != null

    fun set(newTracks: List<QueueTrack>, startIndex: Int) {
        tracks = newTracks
        index = if (newTracks.isEmpty()) -1 else startIndex.coerceIn(newTracks.indices)
        rebuildOrder()
    }

    fun clear() = set(emptyList(), -1)

    fun jumpTo(newIndex: Int): Boolean {
        if (newIndex !in tracks.indices) return false
        index = newIndex
        return true
    }

    fun next(): Boolean = neighbour(+1)?.let(::jumpTo) ?: false
    fun previous(): Boolean = neighbour(-1)?.let(::jumpTo) ?: false

    /** Called when a track finishes. Returns false if playback should end. */
    fun advanceAfterEnd(): Boolean = when {
        current == null -> false
        repeat == RepeatMode.ONE -> true
        else -> next()
    }

    fun addNext(track: QueueTrack) {
        val anchor = current?.queueId
        tracks = tracks.toMutableList().apply { add(index + 1, track) }
        if (index < 0) index = 0
        order = order.toMutableList().apply { add(order.indexOf(anchor) + 1, track.queueId) }
    }

    fun addLast(track: QueueTrack) {
        tracks = tracks + track
        if (index < 0) index = 0
        order = order + track.queueId
    }

    fun replaceCurrent(track: QueueTrack) {
        if (index !in tracks.indices) return
        order = order.map { if (it == current?.queueId) track.queueId else it }
        tracks = tracks.toMutableList().apply { set(index, track) }
    }

    /** Returns true if the current track was the one removed, so another one has to be loaded. */
    fun removeAt(position: Int): Boolean {
        val removed = tracks.getOrNull(position) ?: return false
        val wasCurrent = position == index
        val successor = if (wasCurrent) {
            (neighbour(+1) ?: neighbour(-1))?.let { tracks[it].queueId }
        } else {
            current?.queueId
        }
        tracks = tracks.filterIndexed { i, _ -> i != position }
        order = order - removed.queueId
        index = tracks.indexOfFirst { it.queueId == successor }
        return wasCurrent
    }

    fun move(from: Int, to: Int) {
        if (from !in tracks.indices || to !in tracks.indices || from == to) return
        val currentId = current?.queueId
        tracks = tracks.toMutableList().apply { add(to, removeAt(from)) }
        index = tracks.indexOfFirst { it.queueId == currentId }
        // A shuffled order doesn't depend on list positions
        if (!shuffle) order = tracks.map { it.queueId }
    }

    private fun rebuildOrder() {
        val ids = tracks.map { it.queueId }
        val currentId = current?.queueId
        order = when {
            !shuffle || currentId == null -> ids
            // The current track goes first, otherwise the ones shuffled before it would never play
            else -> listOf(currentId) + (ids - currentId).shuffled(random)
        }
    }

    private fun neighbour(step: Int): Int? {
        val at = order.indexOf(current?.queueId)
        if (at < 0) return null
        val target = at + step
        val id = when {
            target in order.indices -> order[target]
            repeat == RepeatMode.ALL -> order[target.mod(order.size)]
            else -> return null
        }
        return tracks.indexOfFirst { it.queueId == id }.takeIf { it >= 0 }
    }
}
