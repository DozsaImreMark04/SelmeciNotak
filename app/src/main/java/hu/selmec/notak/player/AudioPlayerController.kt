package hu.selmec.notak.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import hu.selmec.notak.data.Recording
import hu.selmec.notak.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val song: Song? = null,
    val recordingIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val currentRecording: Recording?
        get() = song?.recordings?.getOrNull(recordingIndex)

    val hasPreviousVersion: Boolean
        get() = song != null && recordingIndex > 0

    val hasNextVersion: Boolean
        get() = song != null && recordingIndex < song.recordings.lastIndex
}

@OptIn(UnstableApi::class)
class AudioPlayerController(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    // Nagyobb AudioTrack PCM puffer (1.5–3 mp) a puffer-kiürülés (recsegés/kattogás) ellen
    // emulátoron és terhelés alatti készülékeken is.
    private val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParams: Boolean,
        ): AudioSink {
            val bufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
                .setMinPcmBufferDurationUs(1_500_000)
                .setMaxPcmBufferDurationUs(3_000_000)
                .setPcmBufferMultiplicationFactor(8)
                .build()

            return DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setAudioTrackBufferSizeProvider(bufferSizeProvider)
                .build()
        }
    }

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 15_000,
            /* maxBufferMs = */ 30_000,
            /* bufferForPlaybackMs = */ 300,
            /* bufferForPlaybackAfterRebufferMs = */ 600,
        )
        .build()

    private val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
        .setLoadControl(loadControl)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var tickerJob: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update {
                    it.copy(
                        isPlaying = isPlaying,
                        isEnded = if (isPlaying) false else it.isEnded,
                        durationMs = resolveDurationMs(it.currentRecording),
                    )
                }
                if (isPlaying) startTicker() else stopTicker()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        _state.update {
                            it.copy(
                                durationMs = resolveDurationMs(it.currentRecording),
                                isEnded = false,
                                errorMessage = null,
                            )
                        }
                    }

                    Player.STATE_ENDED -> {
                        stopTicker()
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isEnded = true,
                                positionMs = it.durationMs,
                            )
                        }
                    }
                }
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
        })
    }

    private fun resolveDurationMs(recording: Recording?): Long {
        val playerDur = player.duration
        if (playerDur != C.TIME_UNSET && playerDur > 0L) return playerDur
        return ((recording?.duration ?: 0.0) * 1000.0).toLong()
    }

    fun playSongVersion(song: Song, index: Int = 0) {
        val recording = song.recordings.getOrNull(index) ?: return
        val current = _state.value
        if (current.song?.id == song.id && current.recordingIndex == index && current.errorMessage == null) {
            togglePlayPause()
            return
        }

        player.stop()
        val mediaItem = MediaItem.fromUri("asset:///${recording.file}")
        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()

        _state.value = PlaybackUiState(
            song = song,
            recordingIndex = index,
            isPlaying = true,
            isEnded = false,
            positionMs = 0L,
            durationMs = (recording.duration * 1000.0).toLong(),
            errorMessage = null,
        )
        startTicker()
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.song == null) return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED || current.isEnded) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = _state.value.durationMs
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped, isEnded = false) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    fun nextVersion() {
        val s = _state.value
        val song = s.song ?: return
        if (s.recordingIndex < song.recordings.lastIndex) {
            playSongVersion(song, s.recordingIndex + 1)
        }
    }

    fun previousVersion() {
        val s = _state.value
        val song = s.song ?: return
        if (s.recordingIndex > 0) {
            playSongVersion(song, s.recordingIndex - 1)
        }
    }

    fun stop() {
        stopTicker()
        player.stop()
        player.clearMediaItems()
        _state.value = PlaybackUiState()
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = resolveDurationMs(it.currentRecording),
                    )
                }
                delay(200L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun release() {
        stopTicker()
        player.release()
    }
}
