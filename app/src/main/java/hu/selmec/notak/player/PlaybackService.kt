package hu.selmec.notak.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import hu.selmec.notak.MainActivity
import hu.selmec.notak.R
import hu.selmec.notak.data.CatalogRepository

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var repository: CatalogRepository

    override fun onCreate() {
        super.onCreate()
        repository = CatalogRepository(this)

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_stat_music_note)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Nagyobb AudioTrack PCM puffer (1.5–3 mp) a puffer-kiürülés (recsegés/kattogás) ellen
        // emulátoron és terhelés alatti készülékeken is.
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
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

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 30_000,
                /* bufferForPlaybackMs = */ 300,
                /* bufferForPlaybackAfterRebufferMs = */ 600,
            )
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.repeatMode = sanitizeRepeatMode(repository.getRepeatMode())
        player.shuffleModeEnabled = repository.getShuffleEnabled()

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_NOW_PLAYING
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    .setAvailableSessionCommands(sessionCommands)
                    .setMediaButtonPreferences(buildNotificationButtons(session.player))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                val p = session.player
                when (customCommand.customAction) {
                    COMMAND_CYCLE_REPEAT -> {
                        val nextMode = nextRepeatMode(
                            current = p.repeatMode,
                            isQueue = p.mediaItemCount > 1,
                        )
                        p.repeatMode = nextMode
                        repository.saveRepeatMode(nextMode)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    COMMAND_TOGGLE_SHUFFLE -> {
                        val nextShuffle = !p.shuffleModeEnabled
                        p.shuffleModeEnabled = nextShuffle
                        repository.saveShuffleEnabled(nextShuffle)
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(callback)
            .setMediaButtonPreferences(buildNotificationButtons(player))
            .build()

        player.addListener(object : Player.Listener {
            override fun onRepeatModeChanged(repeatMode: Int) {
                repository.saveRepeatMode(repeatMode)
                session.setMediaButtonPreferences(buildNotificationButtons(player))
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                repository.saveShuffleEnabled(shuffleModeEnabled)
                session.setMediaButtonPreferences(buildNotificationButtons(player))
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                session.setMediaButtonPreferences(buildNotificationButtons(player))
            }
        })

        mediaSession = session
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null ||
            !player.playWhenReady ||
            player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun buildNotificationButtons(player: Player): List<CommandButton> = buildList {
        val (repeatIcon, repeatLabel) = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to "Dal ismétlése"
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to "Lista ismétlése"
            else -> CommandButton.ICON_REPEAT_OFF to "Ismétlés ki"
        }
        add(
            CommandButton.Builder(repeatIcon)
                .setDisplayName(repeatLabel)
                .setSessionCommand(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
                .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
                .build(),
        )
        if (player.mediaItemCount > 1) {
            val (shuffleIcon, shuffleLabel) = if (player.shuffleModeEnabled) {
                CommandButton.ICON_SHUFFLE_ON to "Keverés be"
            } else {
                CommandButton.ICON_SHUFFLE_OFF to "Keverés ki"
            }
            add(
                CommandButton.Builder(shuffleIcon)
                    .setDisplayName(shuffleLabel)
                    .setSessionCommand(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
                    .build(),
            )
        }
    }

    companion object {
        const val ACTION_OPEN_NOW_PLAYING = "hu.selmec.notak.action.OPEN_NOW_PLAYING"
        const val COMMAND_CYCLE_REPEAT = "hu.selmec.notak.command.CYCLE_REPEAT"
        const val COMMAND_TOGGLE_SHUFFLE = "hu.selmec.notak.command.TOGGLE_SHUFFLE"

        fun sanitizeRepeatMode(raw: Int): Int = when (raw) {
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }

        fun nextRepeatMode(current: Int, isQueue: Boolean): Int {
            return if (isQueue) {
                when (current) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            } else {
                when (current) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            }
        }
    }
}
