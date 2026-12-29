package hu.selmec.notak.player

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import hu.selmec.notak.R
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.Recording
import hu.selmec.notak.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.random.Random

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class QueueTrack(
    val queueId: String,
    val song: Song,
    val recordingIndex: Int,
) {
    val recording: Recording?
        get() = song.recordings.getOrNull(recordingIndex)
}

data class PlaybackUiState(
    val song: Song? = null,
    val recordingIndex: Int = 0,
    val queue: List<QueueTrack> = emptyList(),
    val currentQueueIndex: Int = -1,
    val queueTitle: String? = null,
    val activePlaylistId: String? = null,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val canSkipNext: Boolean = false,
    val errorMessage: String? = null,
) {
    val currentRecording: Recording?
        get() = song?.recordings?.getOrNull(recordingIndex)

    val isQueueMode: Boolean
        get() = queue.size > 1

    val hasPreviousVersion: Boolean
        get() = song != null && recordingIndex > 0

    val hasNextVersion: Boolean
        get() = song != null && recordingIndex < song.recordings.lastIndex
}

class AudioPlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: CatalogRepository,
) {
    private val _state = MutableStateFlow(
        PlaybackUiState(
            repeatMode = repository.getRepeatMode().toRepeatMode(),
            shuffleEnabled = repository.getShuffleEnabled(),
        ),
    )
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pendingActions = mutableListOf<(MediaController) -> Unit>()

    private var songsById: Map<String, Song> = emptyMap()
    @Volatile
    private var artworkBytes: ByteArray? = null

    private var tickerJob: Job? = null
    private var onPlaybackStartedCallback: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
            if (playbackState == Player.STATE_ENDED) {
                stopTicker()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            repository.saveRepeatMode(repeatMode)
            syncFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            repository.saveShuffleEnabled(shuffleModeEnabled)
            syncFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            stopTicker()
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "Lejátszási hiba: ${error.errorCodeName}",
                )
            }
        }
    }

    init {
        scope.launch(Dispatchers.IO) {
            artworkBytes = loadLauncherArtworkPng()
        }
        connectToService()
    }

    fun setOnPlaybackStartedListener(listener: () -> Unit) {
        onPlaybackStartedCallback = listener
    }

    fun updateCatalog(songs: List<Song>) {
        songsById = songs.associateBy { it.id }
        syncFromController()
    }

    private fun connectToService() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { c ->
                        controller = c
                        c.addListener(playerListener)
                        val queued = pendingActions.toList()
                        pendingActions.clear()
                        queued.forEach { action -> action(c) }
                        syncFromController()
                        if (c.isPlaying) startTicker()
                    }
                    .onFailure { err ->
                        _state.update {
                            it.copy(errorMessage = "Lejátszó szolgáltatás hiba: ${err.message ?: "ismeretlen"}")
                        }
                    }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) {
            action(c)
        } else {
            pendingActions.add(action)
        }
    }

    fun playSongVersion(song: Song, index: Int = 0) {
        val recording = song.recordings.getOrNull(index) ?: return
        onPlaybackStartedCallback?.invoke()

        val current = _state.value
        if (current.song?.id == song.id && current.recordingIndex == index && current.errorMessage == null) {
            togglePlayPause()
            return
        }

        // Ha több dalos sorban épp ez a dal szól, és másik felvétel-verzióra váltunk,
        // tartsuk meg a teljes lejátszási sort és csak az aktuális elemet cseréljük!
        if (current.isQueueMode &&
            current.song?.id == song.id &&
            current.currentQueueIndex in current.queue.indices
        ) {
            val idx = current.currentQueueIndex
            val existing = current.queue[idx]
            val replacement = buildMediaItem(
                track = QueueTrack(existing.queueId, song, index),
                queueTitle = current.queueTitle,
                activePlaylistId = current.activePlaylistId,
            )
            withController { c ->
                if (idx in 0 until c.mediaItemCount) {
                    c.replaceMediaItem(idx, replacement)
                    c.seekTo(idx, 0L)
                    c.prepare()
                    c.play()
                }
            }
            return
        }

        val track = QueueTrack(
            queueId = UUID.randomUUID().toString(),
            song = song,
            recordingIndex = index,
        )
        val item = buildMediaItem(track, queueTitle = null, activePlaylistId = null)

        withController { c ->
            c.setMediaItem(item)
            c.prepare()
            c.play()
        }

        _state.update {
            it.copy(
                song = song,
                recordingIndex = index,
                queue = listOf(track),
                currentQueueIndex = 0,
                queueTitle = null,
                activePlaylistId = null,
                isPlaying = true,
                isEnded = false,
                positionMs = 0L,
                durationMs = (recording.duration * 1000.0).toLong(),
                canSkipPrevious = index > 0,
                canSkipNext = index < song.recordings.lastIndex,
                errorMessage = null,
            )
        }
        startTicker()
    }

    fun playQueue(
        tracks: List<QueueTrack>,
        startIndex: Int = 0,
        queueTitle: String?,
        activePlaylistId: String? = null,
        shuffle: Boolean = false,
    ) {
        val valid = tracks.filter { it.recording != null }
        if (valid.isEmpty()) return
        onPlaybackStartedCallback?.invoke()

        val safeStart = if (shuffle && startIndex == 0 && valid.size > 1) {
            Random.nextInt(valid.size)
        } else {
            startIndex.coerceIn(0, valid.lastIndex)
        }

        val mediaItems = valid.map { track ->
            buildMediaItem(
                track = track,
                queueTitle = queueTitle,
                activePlaylistId = activePlaylistId,
            )
        }

        withController { c ->
            c.shuffleModeEnabled = shuffle
            repository.saveShuffleEnabled(shuffle)
            c.setMediaItems(mediaItems, safeStart, 0L)
            c.prepare()
            c.play()
        }

        val first = valid[safeStart]
        _state.update {
            it.copy(
                song = first.song,
                recordingIndex = first.recordingIndex,
                queue = valid,
                currentQueueIndex = safeStart,
                queueTitle = queueTitle,
                activePlaylistId = activePlaylistId,
                isPlaying = true,
                isEnded = false,
                positionMs = 0L,
                durationMs = ((first.recording?.duration ?: 0.0) * 1000.0).toLong(),
                shuffleEnabled = shuffle,
                errorMessage = null,
            )
        }
        startTicker()
    }

    fun playNext(song: Song, recordingIndex: Int = 0) {
        val safeIdx = recordingIndex.coerceIn(0, (song.recordings.size - 1).coerceAtLeast(0))
        if (song.recordings.getOrNull(safeIdx) == null) return
        onPlaybackStartedCallback?.invoke()

        val cur = _state.value
        if (cur.queue.isEmpty()) {
            playSongVersion(song, safeIdx)
            return
        }

        val track = QueueTrack(UUID.randomUUID().toString(), song, safeIdx)
        val item = buildMediaItem(
            track = track,
            queueTitle = cur.queueTitle ?: "Lejátszási sor",
            activePlaylistId = cur.activePlaylistId,
        )
        withController { c ->
            val insertIndex = (c.currentMediaItemIndex + 1).coerceIn(0, c.mediaItemCount)
            c.addMediaItem(insertIndex, item)
        }
    }

    fun addToQueue(song: Song, recordingIndex: Int = 0) {
        val safeIdx = recordingIndex.coerceIn(0, (song.recordings.size - 1).coerceAtLeast(0))
        if (song.recordings.getOrNull(safeIdx) == null) return
        onPlaybackStartedCallback?.invoke()

        val cur = _state.value
        if (cur.queue.isEmpty()) {
            playSongVersion(song, safeIdx)
            return
        }

        val track = QueueTrack(UUID.randomUUID().toString(), song, safeIdx)
        val item = buildMediaItem(
            track = track,
            queueTitle = cur.queueTitle ?: "Lejátszási sor",
            activePlaylistId = cur.activePlaylistId,
        )
        withController { c ->
            c.addMediaItem(item)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        onPlaybackStartedCallback?.invoke()
        withController { c ->
            if (index in 0 until c.mediaItemCount) {
                c.seekToDefaultPosition(index)
                c.prepare()
                c.play()
            }
        }
    }

    fun removeFromQueue(index: Int) {
        withController { c ->
            if (index !in 0 until c.mediaItemCount) return@withController
            if (c.mediaItemCount <= 1) {
                stop()
            } else {
                c.removeMediaItem(index)
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        withController { c ->
            if (fromIndex in 0 until c.mediaItemCount &&
                toIndex in 0 until c.mediaItemCount &&
                fromIndex != toIndex
            ) {
                c.moveMediaItem(fromIndex, toIndex)
            }
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.song == null) return
        withController { c ->
            if (c.isPlaying) {
                c.pause()
            } else {
                onPlaybackStartedCallback?.invoke()
                if (c.playbackState == Player.STATE_ENDED || current.isEnded) {
                    if (c.mediaItemCount > 1 && c.currentMediaItemIndex == c.mediaItemCount - 1) {
                        c.seekTo(0, 0L)
                    } else {
                        c.seekTo(0L)
                    }
                }
                c.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = _state.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        withController { c ->
            c.seekTo(clamped)
        }
        _state.update { it.copy(positionMs = clamped, isEnded = false) }
    }

    fun seekBy(deltaMs: Long) {
        withController { c ->
            val dur = resolveDurationMs(c, _state.value.currentRecording)
            val target = (c.currentPosition + deltaMs).let {
                if (dur > 0L) it.coerceIn(0L, dur) else it.coerceAtLeast(0L)
            }
            c.seekTo(target)
            _state.update { it.copy(positionMs = target, isEnded = false) }
        }
    }

    fun previousTrackOrVersion() {
        val s = _state.value
        if (s.isQueueMode) {
            withController { c ->
                if (c.currentPosition > 3_000L && !c.hasPreviousMediaItem()) {
                    c.seekTo(0L)
                } else if (c.hasPreviousMediaItem() || c.currentPosition > 3_000L) {
                    c.seekToPrevious()
                }
            }
        } else {
            val song = s.song ?: return
            if (s.recordingIndex > 0) {
                playSongVersion(song, s.recordingIndex - 1)
            } else {
                seekTo(0L)
            }
        }
    }

    fun nextTrackOrVersion() {
        val s = _state.value
        if (s.isQueueMode) {
            withController { c ->
                if (c.hasNextMediaItem()) {
                    c.seekToNextMediaItem()
                }
            }
        } else {
            val song = s.song ?: return
            if (s.recordingIndex < song.recordings.lastIndex) {
                playSongVersion(song, s.recordingIndex + 1)
            }
        }
    }

    fun cycleRepeatMode(): RepeatMode {
        val isQueue = _state.value.isQueueMode
        val currentInt = _state.value.repeatMode.toPlayerRepeatMode()
        val nextInt = PlaybackService.nextRepeatMode(currentInt, isQueue)
        val nextMode = nextInt.toRepeatMode()
        repository.saveRepeatMode(nextInt)
        withController { c ->
            c.repeatMode = nextInt
        }
        _state.update { it.copy(repeatMode = nextMode) }
        return nextMode
    }

    fun toggleShuffle(): Boolean {
        val next = !_state.value.shuffleEnabled
        repository.saveShuffleEnabled(next)
        withController { c ->
            c.shuffleModeEnabled = next
        }
        _state.update { it.copy(shuffleEnabled = next) }
        return next
    }

    fun stop() {
        stopTicker()
        withController { c ->
            c.stop()
            c.clearMediaItems()
        }
        _state.update {
            PlaybackUiState(
                repeatMode = it.repeatMode,
                shuffleEnabled = it.shuffleEnabled,
            )
        }
    }

    private fun syncFromController() {
        val c = controller ?: return
        val count = c.mediaItemCount
        if (count == 0) {
            stopTicker()
            _state.update {
                PlaybackUiState(
                    repeatMode = c.repeatMode.toRepeatMode(),
                    shuffleEnabled = c.shuffleModeEnabled,
                )
            }
            return
        }

        val queue = buildList(count) {
            for (i in 0 until count) {
                val item = c.getMediaItemAt(i)
                val extras = item.mediaMetadata.extras
                val songId = extras?.getString(EXTRA_SONG_ID) ?: continue
                val recIdx = extras.getInt(EXTRA_RECORDING_INDEX, 0)
                val queueId = extras.getString(EXTRA_QUEUE_ID) ?: "$i-$songId-$recIdx"
                val song = songsById[songId] ?: continue
                val safeRecIdx = recIdx.coerceIn(0, (song.recordings.size - 1).coerceAtLeast(0))
                add(QueueTrack(queueId = queueId, song = song, recordingIndex = safeRecIdx))
            }
        }

        val curIdx = c.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val curTrack = queue.getOrNull(curIdx)
        val curExtras = c.currentMediaItem?.mediaMetadata?.extras
        val queueTitle = curExtras?.getString(EXTRA_QUEUE_TITLE)
        val playlistId = curExtras?.getString(EXTRA_PLAYLIST_ID)
        val durationMs = resolveDurationMs(c, curTrack?.recording)
        val isEnded = c.playbackState == Player.STATE_ENDED
        val posMs = if (isEnded && durationMs > 0L) durationMs else c.currentPosition.coerceAtLeast(0L)

        val isQueue = queue.size > 1
        val canPrev = if (isQueue) {
            c.hasPreviousMediaItem() || posMs > 3_000L
        } else {
            curTrack != null && curTrack.recordingIndex > 0
        }
        val canNext = if (isQueue) {
            c.hasNextMediaItem()
        } else {
            curTrack != null && curTrack.recordingIndex < curTrack.song.recordings.lastIndex
        }

        _state.update { prev ->
            prev.copy(
                song = curTrack?.song,
                recordingIndex = curTrack?.recordingIndex ?: 0,
                queue = queue,
                currentQueueIndex = curIdx,
                queueTitle = if (isQueue) (queueTitle ?: "Lejátszási sor") else queueTitle,
                activePlaylistId = playlistId,
                isPlaying = c.isPlaying,
                isEnded = isEnded,
                positionMs = posMs,
                durationMs = durationMs,
                repeatMode = c.repeatMode.toRepeatMode(),
                shuffleEnabled = c.shuffleModeEnabled,
                canSkipPrevious = canPrev,
                canSkipNext = canNext,
                errorMessage = if (c.playbackState == Player.STATE_READY || c.isPlaying) null else prev.errorMessage,
            )
        }
    }

    private fun resolveDurationMs(c: MediaController, recording: Recording?): Long {
        val playerDur = c.duration
        if (playerDur != C.TIME_UNSET && playerDur > 0L) return playerDur
        return ((recording?.duration ?: 0.0) * 1000.0).toLong()
    }

    private fun buildMediaItem(
        track: QueueTrack,
        queueTitle: String?,
        activePlaylistId: String?,
    ): MediaItem {
        val rec = track.recording ?: track.song.recordings.first()
        val extras = Bundle().apply {
            putString(EXTRA_QUEUE_ID, track.queueId)
            putString(EXTRA_SONG_ID, track.song.id)
            putInt(EXTRA_RECORDING_INDEX, track.recordingIndex)
            if (queueTitle != null) putString(EXTRA_QUEUE_TITLE, queueTitle)
            if (activePlaylistId != null) putString(EXTRA_PLAYLIST_ID, activePlaylistId)
        }

        val metaBuilder = MediaMetadata.Builder()
            .setTitle(track.song.title)
            .setDisplayTitle(track.song.title)
            .setArtist(rec.artist.ifBlank { rec.shortLabel })
            .setSubtitle(rec.shortLabel)
            .setAlbumTitle(queueTitle ?: rec.album.ifBlank { track.song.section })
            .setExtras(extras)

        val art = artworkBytes ?: loadLauncherArtworkPng().also { artworkBytes = it }
        art?.let { bytes ->
            metaBuilder.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        return MediaItem.Builder()
            .setMediaId("${track.queueId}:${track.song.id}:${track.recordingIndex}")
            .setUri("asset:///${rec.file}")
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    private fun loadLauncherArtworkPng(): ByteArray? = runCatching {
        val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return@runCatching null
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }.getOrNull()

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val c = controller
                if (c != null && c.mediaItemCount > 0) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = resolveDurationMs(c, _state.value.currentRecording)
                    _state.update { cur ->
                        val canPrev = if (cur.isQueueMode) {
                            c.hasPreviousMediaItem() || pos > 3_000L
                        } else {
                            cur.hasPreviousVersion
                        }
                        cur.copy(
                            positionMs = pos,
                            durationMs = dur,
                            canSkipPrevious = canPrev,
                        )
                    }
                }
                delay(200L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    /**
     * Csak a MediaController kapcsolatot bontjuk le — a háttérben futó PlaybackService
     * és az értesítési lejátszó widget zavartalanul tovább szól!
     */
    fun release() {
        stopTicker()
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    companion object {
        private const val EXTRA_QUEUE_ID = "selmec_queue_id"
        private const val EXTRA_SONG_ID = "selmec_song_id"
        private const val EXTRA_RECORDING_INDEX = "selmec_recording_index"
        private const val EXTRA_QUEUE_TITLE = "selmec_queue_title"
        private const val EXTRA_PLAYLIST_ID = "selmec_playlist_id"
    }
}

fun Int.toRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    else -> RepeatMode.OFF
}

fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}
