package hu.selmec.notak.player

import hu.selmec.notak.data.Song
import kotlinx.coroutines.flow.StateFlow

/** In-app volume, from 0 to 1. Muting keeps the level, so unmuting returns to it. */
interface VolumeControl {
    val level: StateFlow<Float>
    val muted: StateFlow<Boolean>
    fun setLevel(level: Float)
    fun toggleMute()
}

/** Playback as the UI sees it. Android implements it with Media3, desktop with its own Opus player. */
interface AudioPlayerController {
    val state: StateFlow<PlaybackUiState>

    /** Null where the system's own volume buttons do the job (Android). */
    val volume: VolumeControl? get() = null

    fun setOnPlaybackStartedListener(listener: () -> Unit)
    fun updateCatalog(songs: List<Song>)

    fun playSongVersion(song: Song, index: Int = 0)
    fun playQueue(
        tracks: List<QueueTrack>,
        startIndex: Int = 0,
        queueTitle: String?,
        activePlaylistId: String? = null,
        shuffle: Boolean = false,
    )

    fun playNext(song: Song, recordingIndex: Int = 0)
    fun addToQueue(song: Song, recordingIndex: Int = 0)
    fun jumpToQueueIndex(index: Int)
    fun removeFromQueue(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)

    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun previousTrackOrVersion()
    fun nextTrackOrVersion()
    fun cycleRepeatMode(): RepeatMode
    fun toggleShuffle(): Boolean
    fun stop()
    fun release()
}
