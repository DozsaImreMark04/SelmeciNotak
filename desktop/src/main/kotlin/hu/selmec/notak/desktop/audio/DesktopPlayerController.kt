package hu.selmec.notak.desktop.audio

import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.Song
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.player.QueueTrack
import hu.selmec.notak.player.RepeatMode
import hu.selmec.notak.player.next
import hu.selmec.notak.player.toRepeatMode
import hu.selmec.notak.player.toStoredInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.random.Random

/**
 * Same behaviour as the Media3 controller on Android: one song steps through its own recordings,
 * a longer queue steps through its songs. Runs on the UI thread, only [PlaybackEngine] has its own.
 */
internal class DesktopPlayerController(
    private val scope: CoroutineScope,
    private val repository: CatalogRepository,
    private val resolveFile: (assetPath: String) -> File,
) : AudioPlayerController {

    private val queue = PlayQueue().apply {
        repeat = repository.getRepeatMode().toRepeatMode()
        shuffle = repository.getShuffleEnabled()
    }
    private val engine = PlaybackEngine(
        onEnded = { id -> onUiThread(id) { handleTrackEnded() } },
        onError = { id, error ->
            onUiThread(id) {
                isPlaying = false
                loaded = false
                errorMessage = "Lejátszási hiba: ${error.message ?: error.javaClass.simpleName}"
                publish()
            }
        },
    )

    override val volume = DesktopVolume(repository) { engine.gain = it }

    private var loadId = 0L
    private var loaded = false
    private var isPlaying = false
    private var isEnded = false
    private var positionMs = 0L
    private var queueTitle: String? = null
    private var playlistId: String? = null
    private var errorMessage: String? = null
    private var ticker: Job? = null
    private var onPlaybackStarted: () -> Unit = {}

    private val _state = MutableStateFlow(PlaybackUiState(repeatMode = queue.repeat, shuffleEnabled = queue.shuffle))
    override val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val isQueueMode get() = queue.tracks.size > 1

    override fun setOnPlaybackStartedListener(listener: () -> Unit) {
        onPlaybackStarted = listener
    }

    /** Only matters on Android, where the queue outlives the UI and has to be matched up again. */
    override fun updateCatalog(songs: List<Song>) = Unit

    override fun playSongVersion(song: Song, index: Int) {
        if (song.recordings.getOrNull(index) == null) return
        val current = queue.current?.takeIf { it.song.id == song.id }
        if (current?.recordingIndex == index && errorMessage == null) {
            togglePlayPause()
            return
        }
        if (current != null && isQueueMode) {
            // Another recording of the same song: swap it in place and keep the rest of the queue
            queue.replaceCurrent(current.copy(song = song, recordingIndex = index))
        } else {
            queue.set(listOf(newTrack(song, index)), 0)
            queueTitle = null
            playlistId = null
        }
        startCurrent()
    }

    override fun playQueue(
        tracks: List<QueueTrack>,
        startIndex: Int,
        queueTitle: String?,
        activePlaylistId: String?,
        shuffle: Boolean,
    ) {
        val valid = tracks.filter { it.recording != null }
        if (valid.isEmpty()) return
        val start = if (shuffle && startIndex == 0) Random.nextInt(valid.size) else startIndex

        this.queueTitle = queueTitle
        playlistId = activePlaylistId
        repository.saveShuffleEnabled(shuffle)
        queue.shuffle = shuffle
        queue.set(valid, start)
        startCurrent()
    }

    override fun playNext(song: Song, recordingIndex: Int) = enqueue(song, recordingIndex, queue::addNext)

    override fun addToQueue(song: Song, recordingIndex: Int) = enqueue(song, recordingIndex, queue::addLast)

    private fun enqueue(song: Song, recordingIndex: Int, add: (QueueTrack) -> Unit) {
        if (!song.hasRecordings) return
        val index = recordingIndex.coerceIn(song.recordings.indices)
        if (queue.tracks.isEmpty()) {
            playSongVersion(song, index)
        } else {
            add(newTrack(song, index))
            publish()
        }
    }

    override fun jumpToQueueIndex(index: Int) {
        if (queue.jumpTo(index)) startCurrent()
    }

    override fun removeFromQueue(index: Int) {
        if (index !in queue.tracks.indices) return
        if (queue.tracks.size == 1) {
            stop()
            return
        }
        val wasPlaying = isPlaying
        if (queue.removeAt(index)) startCurrent(play = wasPlaying) else publish()
    }

    override fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        queue.move(fromIndex, toIndex)
        publish()
    }

    override fun togglePlayPause() {
        if (queue.current == null) return
        when {
            isPlaying -> {
                engine.pause()
                isPlaying = false
                stopTicker()
                publish()
            }

            !loaded || isEnded -> {
                if (isEnded && isQueueMode && !queue.hasNext) queue.jumpTo(0)
                startCurrent()
            }

            else -> {
                onPlaybackStarted()
                engine.play()
                isPlaying = true
                startTicker()
                publish()
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        if (queue.current == null) return
        val target = positionMs.coerceIn(0L, currentDurationMs())
        if (isEnded || !loaded) {
            // The engine has finished with this track, so load it again but stay paused
            startCurrent(play = false)
        }
        engine.seekTo(target)
        this.positionMs = target
        publish()
    }

    override fun seekBy(deltaMs: Long) = seekTo(positionMs + deltaMs)

    override fun previousTrackOrVersion() {
        val current = queue.current ?: return
        when {
            positionMs > RESTART_THRESHOLD_MS && isQueueMode -> seekTo(0L)
            isQueueMode -> if (queue.previous()) startCurrent()
            current.recordingIndex > 0 -> playSongVersion(current.song, current.recordingIndex - 1)
            else -> seekTo(0L)
        }
    }

    override fun nextTrackOrVersion() {
        val current = queue.current ?: return
        if (isQueueMode) {
            if (queue.next()) startCurrent()
        } else {
            playSongVersion(current.song, current.recordingIndex + 1)
        }
    }

    override fun cycleRepeatMode(): RepeatMode {
        queue.repeat = queue.repeat.next(isQueueMode)
        repository.saveRepeatMode(queue.repeat.toStoredInt())
        publish()
        return queue.repeat
    }

    override fun toggleShuffle(): Boolean {
        queue.shuffle = !queue.shuffle
        repository.saveShuffleEnabled(queue.shuffle)
        publish()
        return queue.shuffle
    }

    override fun stop() {
        stopTicker()
        loadId++
        engine.stop()
        queue.clear()
        loaded = false
        isPlaying = false
        isEnded = false
        positionMs = 0L
        queueTitle = null
        playlistId = null
        errorMessage = null
        publish()
    }

    override fun release() {
        stopTicker()
        engine.release()
    }

    private fun startCurrent(play: Boolean = true) {
        val recording = queue.current?.recording ?: return
        engine.load(++loadId, resolveFile(recording.file))
        loaded = true
        isPlaying = play
        isEnded = false
        positionMs = 0L
        errorMessage = null
        if (play) {
            onPlaybackStarted()
            engine.play()
            startTicker()
        } else {
            stopTicker()
        }
        publish()
    }

    private fun handleTrackEnded() {
        if (queue.advanceAfterEnd()) {
            startCurrent()
        } else {
            stopTicker()
            isPlaying = false
            isEnded = true
            positionMs = currentDurationMs()
            publish()
        }
    }

    /** Engine events arrive on the audio thread. Drop the ones that belong to an earlier track. */
    private fun onUiThread(eventLoadId: Long, action: () -> Unit) {
        scope.launch { if (eventLoadId == loadId) action() }
    }

    /** The catalog's length is only a stand-in until the file is open, it can be wrong. */
    private fun currentDurationMs(): Long =
        engine.durationMs(loadId) ?: ((queue.current?.recording?.duration ?: 0.0) * 1000).toLong()

    private fun newTrack(song: Song, recordingIndex: Int) =
        QueueTrack(UUID.randomUUID().toString(), song, recordingIndex)

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                positionMs = engine.positionMs
                publish()
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun publish() {
        val current = queue.current
        _state.value = PlaybackUiState(
            song = current?.song,
            recordingIndex = current?.recordingIndex ?: 0,
            queue = queue.tracks,
            currentQueueIndex = queue.index,
            queueTitle = if (isQueueMode) queueTitle ?: "Lejátszási sor" else queueTitle,
            activePlaylistId = playlistId,
            isPlaying = isPlaying,
            isEnded = isEnded,
            positionMs = positionMs,
            durationMs = currentDurationMs(),
            repeatMode = queue.repeat,
            shuffleEnabled = queue.shuffle,
            canSkipPrevious = when {
                current == null -> false
                isQueueMode -> queue.hasPrevious || positionMs > RESTART_THRESHOLD_MS
                else -> current.recordingIndex > 0
            },
            canSkipNext = when {
                current == null -> false
                isQueueMode -> queue.hasNext
                else -> current.recordingIndex < current.song.recordings.lastIndex
            },
            errorMessage = errorMessage,
        )
    }

    private companion object {
        const val TICK_MS = 200L

        /** Past this point "previous" restarts the song, as in Media3. */
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}
