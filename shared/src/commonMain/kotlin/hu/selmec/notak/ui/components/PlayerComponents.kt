package hu.selmec.notak.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.selmec.notak.data.SheetMusic
import hu.selmec.notak.data.Song
import hu.selmec.notak.data.formatDurationMs
import hu.selmec.notak.platform.LocalAppPlatform
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.player.RepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MiniPlayerBar(
    playback: PlaybackUiState,
    onOpenSong: (String) -> Unit,
    onOpenQueue: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = playback.song ?: return
    val rec = playback.currentRecording ?: return
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val subtitleText = buildList {
        if (playback.isQueueMode) {
            val label = playback.queueTitle ?: "Sor"
            add("$label (${playback.currentQueueIndex + 1}/${playback.queue.size})")
        } else {
            add(rec.shortLabel)
        }
        add("${formatDurationMs(playback.positionMs)} / ${formatDurationMs(playback.durationMs)}")
        when (playback.repeatMode) {
            RepeatMode.ONE -> add("1 dal ism.")
            RepeatMode.ALL -> add("Lista ism.")
            RepeatMode.OFF -> Unit
        }
    }.joinToString(" • ")

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenSong(song.id) }
                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Lejátszási sor és vezérlők",
                        tint = if (playback.isQueueMode || playback.repeatMode != RepeatMode.OFF || playback.shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Szünet" else "Lejátszás",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Leállítás",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SongPlayerDock(
    song: Song,
    playback: PlaybackUiState,
    onPlayVersion: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPreviousTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenPlayingSong: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!song.hasRecordings) return

    val isThisSongActive = playback.song?.id == song.id
    val otherPlayingSong = playback.song?.takeIf { it.id != song.id }
    val selectedIndex = if (isThisSongActive) playback.recordingIndex else 0
    val activeRecording = song.recordings.getOrNull(selectedIndex) ?: song.recordings.first()
    val positionMs = if (isThisSongActive) playback.positionMs else 0L
    val durationMs = if (isThisSongActive && playback.durationMs > 0L) {
        playback.durationMs
    } else {
        (activeRecording.duration * 1000.0).toLong().coerceAtLeast(1L)
    }

    var isSeeking by remember { mutableStateOf(false) }
    var sliderDraft by remember { mutableFloatStateOf(0f) }
    val displayPos = if (isSeeking) sliderDraft.toLong() else positionMs

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 8.dp),
        ) {
            // Ha közben a lejátszási lista egy másik dalra lépett, egy koppintással átugorhatunk rá
            if (otherPlayingSong != null) {
                Surface(
                    onClick = { onOpenPlayingSong(otherPlayingSong.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Most szól: ${otherPlayingSong.title}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Megnyitás",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Verzió-választó chipek, ha több felvétel van ehhez a nótához
            if (song.recordings.size > 1) {
                val labelCounts = remember(song.id) {
                    song.recordings.groupingBy { it.shortLabel }.eachCount()
                }
                val versionRowState = rememberLazyListState()
                LazyRow(
                    state = versionRowState,
                    modifier = Modifier.scrollRowWithWheel(versionRowState),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(song.recordings) { index, rec ->
                        val selected = isThisSongActive && index == playback.recordingIndex
                        val chipName = if ((labelCounts[rec.shortLabel] ?: 0) > 1) {
                            rec.title
                        } else {
                            rec.shortLabel
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onPlayVersion(index) },
                            label = {
                                Text(
                                    text = "$chipName (${rec.durationText})",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            },
                            leadingIcon = if (selected && playback.isPlaying) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            // Aktuális felvétel meta + időbélyeg
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeRecording.artist,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildList {
                        if (isThisSongActive && playback.isQueueMode) {
                            val title = playback.queueTitle ?: "Sor"
                            add("$title (${playback.currentQueueIndex + 1}/${playback.queue.size})")
                        }
                        if (activeRecording.album.isNotBlank()) add(activeRecording.album)
                        if (song.recordings.size > 1) {
                            add("${selectedIndex + 1}/${song.recordings.size}. verzió")
                        }
                    }.joinToString(" • ")
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${formatDurationMs(displayPos)} / ${formatDurationMs(durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isThisSongActive && playback.errorMessage != null) {
                Text(
                    text = playback.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            // Csúszka
            Slider(
                value = displayPos.toFloat().coerceIn(0f, durationMs.toFloat()),
                onValueChange = { value ->
                    isSeeking = true
                    sliderDraft = value
                },
                onValueChangeFinished = {
                    if (!isThisSongActive) {
                        onPlayVersion(selectedIndex)
                    }
                    onSeekTo(sliderDraft.toLong())
                    isSeeking = false
                },
                valueRange = 0f..durationMs.toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            // Fő vezérlőgombok
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(
                    onClick = onPreviousTrack,
                    enabled = isThisSongActive && playback.canSkipPrevious,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = if (playback.isQueueMode) "Előző dal" else "Előző verzió",
                    )
                }
                IconButton(
                    onClick = { onSeekBy(-10_000L) },
                    enabled = isThisSongActive,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Replay10,
                        contentDescription = "10 mp vissza",
                    )
                }
                FilledIconButton(
                    onClick = {
                        if (isThisSongActive) onTogglePlayPause() else onPlayVersion(0)
                    },
                    modifier = Modifier.size(50.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = if (isThisSongActive && playback.isPlaying) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = if (isThisSongActive && playback.isPlaying) "Szünet" else "Lejátszás",
                        modifier = Modifier.size(28.dp),
                    )
                }
                IconButton(
                    onClick = { onSeekBy(10_000L) },
                    enabled = isThisSongActive,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Forward10,
                        contentDescription = "10 mp előre",
                    )
                }
                IconButton(
                    onClick = onNextTrack,
                    enabled = isThisSongActive && playback.canSkipNext,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = if (playback.isQueueMode) "Következő dal" else "Következő verzió",
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Ismétlés (Loop), Keverés és Lejátszási sor gombok
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockTogglePill(
                    active = playback.repeatMode != RepeatMode.OFF,
                    icon = if (playback.repeatMode == RepeatMode.ONE) {
                        Icons.Filled.RepeatOne
                    } else {
                        Icons.Filled.Repeat
                    },
                    label = repeatModeShortLabel(playback.repeatMode),
                    onClick = onCycleRepeat,
                )
                if (playback.isQueueMode) {
                    DockTogglePill(
                        active = playback.shuffleEnabled,
                        icon = Icons.Filled.Shuffle,
                        label = "Keverés",
                        onClick = onToggleShuffle,
                    )
                }
                if (playback.song != null) {
                    DockTogglePill(
                        active = playback.isQueueMode,
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        label = if (playback.isQueueMode) {
                            "Sor (${playback.currentQueueIndex + 1}/${playback.queue.size})"
                        } else {
                            "Sor"
                        },
                        onClick = onOpenQueue,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTogglePill(
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
fun rememberAssetBitmap(assetPath: String): ImageBitmap? {
    val assets = LocalAppPlatform.current.assets
    var bitmap by remember(assetPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(assetPath) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { assets.loadBitmap(assetPath) }.getOrNull()
        }
    }
    return bitmap
}

@Composable
fun SheetMusicCard(
    sheet: SheetMusic,
    index: Int,
    total: Int,
    onOpenFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberAssetBitmap(sheet.file)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF3EFE6))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (total > 1) "${sheet.source} (${index + 1}/$total)" else sheet.source,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF423A2E),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onOpenFullscreen,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = "Teljes képernyős kotta",
                        tint = Color(0xFF1E4D3B),
                    )
                }
            }
            HorizontalDivider(color = Color(0xFFE2DACB))
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Kotta",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFullscreen() }
                        .padding(8.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color(0xFF1E4D3B))
                }
            }
        }
    }
}

@Composable
fun FullscreenSheetDialog(
    songTitle: String,
    sheet: SheetMusic,
    onDismiss: () -> Unit,
) {
    val bitmap = rememberAssetBitmap(sheet.file)
    val isDesktop = LocalAppPlatform.current.isDesktop
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White),
        ) {
            if (bitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                },
                            )
                        }
                        .onWheel { delta ->
                            scale = (scale * (1f - delta * 0.1f)).coerceIn(1f, 4.5f)
                            if (scale <= 1.01f) offset = Offset.Zero
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4.5f)
                                scale = nextScale
                                offset = if (nextScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    offset + pan
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = songTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 56.dp, bottom = 12.dp, start = 6.dp, end = 6.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color(0xFF1E4D3B),
                )
            }

            // Felső vezérlősáv a teljes képernyős kottához
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                color = Color(0xEE1E4D3B),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Bezárás",
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = songTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = (if (isDesktop) "Nagyítás görgővel vagy dupla kattintással" else "Kétujjas nagyítás vagy dupla koppintás") +
                                " (${(scale * 100).toInt()}%)",
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (scale > 1.05f) {
                        IconButton(onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        }) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "Alapméret",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
