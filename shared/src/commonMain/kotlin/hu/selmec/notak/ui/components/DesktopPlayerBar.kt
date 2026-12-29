package hu.selmec.notak.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.selmec.notak.data.formatDurationMs
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.player.RepeatMode
import hu.selmec.notak.player.VolumeControl

private val ONE_ROW_MIN_WIDTH = 860.dp
private const val VOLUME_WHEEL_STEP = 0.05f

/** The desktop window's only player: always at the bottom, whichever screen is open above it. */
@Composable
fun DesktopPlayerBar(
    playback: PlaybackUiState,
    player: AudioPlayerController,
    onOpenSong: (String) -> Unit,
    onOpenQueue: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
) {
    if (playback.song == null) return

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            if (maxWidth >= ONE_ROW_MIN_WIDTH) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SongInfo(playback, onOpenSong, Modifier.weight(1f))
                    Column(
                        modifier = Modifier.weight(1.6f).padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TransportButtons(playback, player)
                        SeekRow(playback, player)
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ModeButtons(playback, onOpenQueue, onCycleRepeat, onToggleShuffle)
                        VolumeSlider(player.volume, Modifier.weight(1f, fill = false).widthIn(max = 130.dp))
                        StopButton(player)
                    }
                }
            } else {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SongInfo(playback, onOpenSong, Modifier.weight(1f))
                        TransportButtons(playback, player, compact = true)
                        StopButton(player)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SeekRow(playback, player, Modifier.weight(1f))
                        ModeButtons(playback, onOpenQueue, onCycleRepeat, onToggleShuffle)
                        VolumeSlider(player.volume, Modifier.width(70.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SongInfo(playback: PlaybackUiState, onOpenSong: (String) -> Unit, modifier: Modifier) {
    val song = playback.song ?: return
    val subtitle = buildList {
        playback.currentRecording?.let { add(it.artist.ifBlank { it.shortLabel }) }
        if (playback.isQueueMode) {
            add("${playback.queueTitle ?: "Sor"} (${playback.currentQueueIndex + 1}/${playback.queue.size})")
        }
    }.joinToString(" • ")

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onOpenSong(song.id) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = song.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = playback.errorMessage ?: subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (playback.errorMessage != null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransportButtons(playback: PlaybackUiState, player: AudioPlayerController, compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BarButton(
            icon = Icons.Filled.SkipPrevious,
            label = if (playback.isQueueMode) "Előző dal" else "Előző verzió",
            enabled = playback.canSkipPrevious,
            onClick = player::previousTrackOrVersion,
        )
        if (!compact) BarButton(Icons.Filled.Replay10, "10 mp vissza", onClick = { player.seekBy(-10_000L) })
        FilledIconButton(
            onClick = player::togglePlayPause,
            modifier = Modifier.padding(horizontal = 6.dp).size(38.dp),
        ) {
            Icon(
                imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playback.isPlaying) "Szünet" else "Lejátszás",
            )
        }
        if (!compact) BarButton(Icons.Filled.Forward10, "10 mp előre", onClick = { player.seekBy(10_000L) })
        BarButton(
            icon = Icons.Filled.SkipNext,
            label = if (playback.isQueueMode) "Következő dal" else "Következő verzió",
            enabled = playback.canSkipNext,
            onClick = player::nextTrackOrVersion,
        )
    }
}

@Composable
private fun SeekRow(playback: PlaybackUiState, player: AudioPlayerController, modifier: Modifier = Modifier) {
    val duration = playback.durationMs.coerceAtLeast(1L).toFloat()
    var dragged by remember { mutableStateOf<Float?>(null) }
    val shown = dragged ?: playback.positionMs.toFloat()

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        TimeText(shown.toLong())
        Slider(
            value = shown.coerceIn(0f, duration),
            onValueChange = { dragged = it },
            onValueChangeFinished = {
                dragged?.let { player.seekTo(it.toLong()) }
                dragged = null
            },
            valueRange = 0f..duration,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(24.dp),
        )
        TimeText(playback.durationMs)
    }
}

@Composable
private fun TimeText(ms: Long) {
    Text(
        text = formatDurationMs(ms),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ModeButtons(
    playback: PlaybackUiState,
    onOpenQueue: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
) {
    if (playback.isQueueMode) {
        BarButton(Icons.Filled.Shuffle, "Keverés", active = playback.shuffleEnabled, onClick = onToggleShuffle)
    }
    BarButton(
        icon = if (playback.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
        label = "Ismétlés",
        active = playback.repeatMode != RepeatMode.OFF,
        onClick = onCycleRepeat,
    )
    BarButton(Icons.AutoMirrored.Filled.QueueMusic, "Lejátszási sor", onClick = onOpenQueue)
}

@Composable
private fun VolumeSlider(volume: VolumeControl?, modifier: Modifier) {
    if (volume == null) return
    val level by volume.level.collectAsState()
    val muted by volume.muted.collectAsState()
    val audible = if (muted) 0f else level

    BarButton(
        icon = when {
            audible == 0f -> Icons.AutoMirrored.Filled.VolumeOff
            audible < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
            else -> Icons.AutoMirrored.Filled.VolumeUp
        },
        label = if (muted) "Némítás feloldása" else "Némítás",
        onClick = volume::toggleMute,
    )
    Slider(
        value = audible,
        onValueChange = volume::setLevel,
        modifier = modifier
            .height(24.dp)
            .onWheel { delta -> volume.setLevel(volume.level.value - delta * VOLUME_WHEEL_STEP) },
    )
}

@Composable
private fun StopButton(player: AudioPlayerController) {
    Spacer(Modifier.width(4.dp))
    BarButton(Icons.Filled.Close, "Leállítás", onClick = player::stop)
}

@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(20.dp),
            tint = when {
                !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}
