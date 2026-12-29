package hu.selmec.notak.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.selmec.notak.data.PlaylistEntry
import hu.selmec.notak.data.Song
import hu.selmec.notak.data.UserPlaylist
import hu.selmec.notak.data.formatDurationSeconds
import hu.selmec.notak.platform.LocalAppPlatform
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.ui.components.AddSongsToPlaylistDialog
import hu.selmec.notak.ui.components.CreateOrRenamePlaylistDialog
import hu.selmec.notak.ui.components.MiniPlayerBar
import hu.selmec.notak.ui.components.PickRecordingVersionDialog
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: UserPlaylist,
    allSongs: List<Song>,
    favorites: Set<String>,
    playback: PlaybackUiState,
    onBack: () -> Unit,
    onRenamePlaylist: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onPlayPlaylist: (startIndex: Int, shuffle: Boolean) -> Unit,
    onAddSong: (Song, Int) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onMoveEntry: (fromIndex: Int, toIndex: Int) -> Unit,
    onUpdateEntryVersion: (entryId: String, recordingIndex: Int) -> Unit,
    onPlayNext: (Song, Int) -> Unit,
    onOpenSong: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    onStopPlayback: () -> Unit,
) {
    val songsById = remember(allSongs) { allSongs.associateBy { it.id } }
    val allAudioSongs = remember(allSongs) { allSongs.filter { it.hasRecordings } }

    val resolvedEntries = remember(playlist.items, songsById) {
        playlist.items.mapNotNull { entry ->
            val song = songsById[entry.songId] ?: return@mapNotNull null
            if (!song.hasRecordings) return@mapNotNull null
            val safeRecIdx = entry.recordingIndex.coerceIn(0, song.recordings.lastIndex)
            Triple(entry, song, safeRecIdx)
        }
    }

    val totalSeconds = remember(resolvedEntries) {
        resolvedEntries.sumOf { (_, song, recIdx) ->
            song.recordings.getOrNull(recIdx)?.duration ?: 0.0
        }.roundToInt()
    }

    var reorderMode by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAddSongsDialog by remember { mutableStateOf(false) }
    var editingVersionEntry by remember { mutableStateOf<Triple<PlaylistEntry, Song, Int>?>(null) }

    if (showRenameDialog) {
        CreateOrRenamePlaylistDialog(
            title = "Lista átnevezése",
            confirmLabel = "Mentés",
            initialName = playlist.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRenamePlaylist(newName)
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Lista törlése", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text("Biztosan törlöd a „${playlist.name}” lejátszási listát? A nóták a daloskönyvből természetesen nem törlődnek.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeletePlaylist()
                        onBack()
                    },
                ) {
                    Text("Törlés")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Mégse")
                }
            },
        )
    }

    if (showAddSongsDialog) {
        AddSongsToPlaylistDialog(
            playlist = playlist,
            allAudioSongs = allAudioSongs,
            favorites = favorites,
            onAddSong = onAddSong,
            onDismiss = { showAddSongsDialog = false },
        )
    }

    editingVersionEntry?.let { (entry, song, currentRecIdx) ->
        PickRecordingVersionDialog(
            song = song,
            currentIndex = currentRecIdx,
            onDismiss = { editingVersionEntry = null },
            onSelect = { newIdx ->
                onUpdateEntryVersion(entry.entryId, newIdx)
                editingVersionEntry = null
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Vissza")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (resolvedEntries.isEmpty()) {
                                "Üres lista"
                            } else {
                                "${resolvedEntries.size} nóta • ${formatDurationSeconds(totalSeconds)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Átnevezés")
                    }
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Törlés",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (!LocalAppPlatform.current.isDesktop) {
                MiniPlayerBar(
                    playback = playback,
                    onOpenSong = onOpenSong,
                    onOpenQueue = onOpenQueue,
                    onTogglePlayPause = onTogglePlayPause,
                    onStop = onStopPlayback,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Műveletsor: Lejátszás, Keverés, + Nóta, Rendezés
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { onPlayPlaylist(0, false) },
                    enabled = resolvedEntries.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Lejátszás", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onPlayPlaylist(0, true) },
                    enabled = resolvedEntries.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Keverés", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showAddSongsDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Nóta", maxLines = 1)
                }
            }

            if (resolvedEntries.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (reorderMode) "Sorrend módosítása" else "Nóták sorrendje",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        onClick = { reorderMode = !reorderMode },
                        shape = RoundedCornerShape(14.dp),
                        color = if (reorderMode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = if (reorderMode) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (reorderMode) "Kész" else "Átrendezés",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (reorderMode) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            if (resolvedEntries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Ez a lejátszási lista még üres.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Adj hozzá nótákat a gombra koppintva vagy közvetlenül a daloskönyvből.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { showAddSongsDialog = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Nóták hozzáadása")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = resolvedEntries,
                        key = { _, (entry, _, _) -> entry.entryId },
                    ) { index, (entry, song, recIdx) ->
                        val rec = song.recordings[recIdx]
                        val isActiveThis = playback.activePlaylistId == playlist.id &&
                            playback.queue.getOrNull(playback.currentQueueIndex)?.queueId == entry.entryId
                        val isPlayingThis = isActiveThis && playback.isPlaying
                        var menuExpanded by remember { mutableStateOf(false) }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlayPlaylist(index, false) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActiveThis) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isActiveThis) 1.5.dp else 1.dp,
                                color = if (isActiveThis) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                },
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isActiveThis) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isPlayingThis) {
                                        Icon(
                                            imageVector = Icons.Filled.GraphicEq,
                                            contentDescription = "Szól",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isActiveThis) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "${rec.shortLabel} • ${rec.durationText}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (song.hasMultipleVersions && !reorderMode) {
                                            Surface(
                                                onClick = {
                                                    editingVersionEntry = Triple(entry, song, recIdx)
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.LibraryMusic,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(11.dp),
                                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    )
                                                    Spacer(Modifier.width(3.dp))
                                                    Text(
                                                        text = "Verzió",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (reorderMode) {
                                    IconButton(
                                        onClick = {
                                            val fromRaw = playlist.items.indexOfFirst { it.entryId == entry.entryId }
                                            val prevEntry = resolvedEntries.getOrNull(index - 1)?.first
                                            val toRaw = prevEntry?.let { pe ->
                                                playlist.items.indexOfFirst { it.entryId == pe.entryId }
                                            } ?: -1
                                            if (fromRaw >= 0 && toRaw >= 0) onMoveEntry(fromRaw, toRaw)
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Feljebb")
                                    }
                                    IconButton(
                                        onClick = {
                                            val fromRaw = playlist.items.indexOfFirst { it.entryId == entry.entryId }
                                            val nextEntry = resolvedEntries.getOrNull(index + 1)?.first
                                            val toRaw = nextEntry?.let { ne ->
                                                playlist.items.indexOfFirst { it.entryId == ne.entryId }
                                            } ?: -1
                                            if (fromRaw >= 0 && toRaw >= 0) onMoveEntry(fromRaw, toRaw)
                                        },
                                        enabled = index < resolvedEntries.lastIndex,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Lejjebb")
                                    }
                                    IconButton(
                                        onClick = { onRemoveEntry(entry.entryId) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Eltávolítás",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { onOpenSong(song.id) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                            contentDescription = "Dalszöveg / kotta",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "További műveletek",
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Dalszöveg / kotta") },
                                                onClick = {
                                                    menuExpanded = false
                                                    onOpenSong(song.id)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Következőnek a sorba") },
                                                onClick = {
                                                    menuExpanded = false
                                                    onPlayNext(song, recIdx)
                                                },
                                            )
                                            if (song.hasMultipleVersions) {
                                                DropdownMenuItem(
                                                    text = { Text("Felvétel verziójának cseréje") },
                                                    onClick = {
                                                        menuExpanded = false
                                                        editingVersionEntry = Triple(entry, song, recIdx)
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        "Eltávolítás a listából",
                                                        color = MaterialTheme.colorScheme.error,
                                                    )
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    onRemoveEntry(entry.entryId)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
