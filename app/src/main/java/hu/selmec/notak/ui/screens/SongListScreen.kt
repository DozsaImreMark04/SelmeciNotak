package hu.selmec.notak.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.selmec.notak.data.Song
import hu.selmec.notak.data.UserPlaylist
import hu.selmec.notak.data.formatDurationSeconds
import hu.selmec.notak.data.normalizeForSearch
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.ui.CATEGORY_FAVORITES
import hu.selmec.notak.ui.SongListUiState
import hu.selmec.notak.ui.components.CreateOrRenamePlaylistDialog
import hu.selmec.notak.ui.components.MiniPlayerBar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongListScreen(
    uiState: SongListUiState,
    allSongs: List<Song>,
    playlists: List<UserPlaylist>,
    playback: PlaybackUiState,
    isDarkTheme: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleAudioFilter: () -> Unit,
    onToggleSheetFilter: () -> Unit,
    onToggleMultiVersionFilter: () -> Unit,
    onCycleSort: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    onQuickPlaySong: (Song) -> Unit,
    onAddSongToPlaylist: (Song) -> Unit,
    onPlayFiltered: (shuffle: Boolean) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onPlayPlaylist: (playlistId: String, shuffle: Boolean) -> Unit,
    onPlayFavorites: (shuffle: Boolean) -> Unit,
    onPlayAllAudio: (shuffle: Boolean) -> Unit,
    onOpenQueue: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStopPlayback: () -> Unit,
) {
    var selectedHomeTab by rememberSaveable { mutableIntStateOf(0) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    if (showCreatePlaylistDialog) {
        CreateOrRenamePlaylistDialog(
            title = "Új lejátszási lista",
            confirmLabel = "Létrehozás",
            initialName = "",
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                showCreatePlaylistDialog = false
                onCreatePlaylist(name)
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
                title = {
                    Column {
                        Text(
                            text = "Selmeci Nóták",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!uiState.isLoading) {
                            Text(
                                text = "${uiState.totalSongs} nóta • ${uiState.totalWithSheets} kotta • ${uiState.totalRecordings} felvétel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (selectedHomeTab == 0) {
                        Surface(
                            onClick = onCycleSort,
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "Rendezés",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = uiState.filter.sortMode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    IconButton(onClick = onToggleDarkTheme) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Világos / Sötét téma",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (selectedHomeTab == 1) {
                ExtendedFloatingActionButton(
                    onClick = { showCreatePlaylistDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Új lista") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
        bottomBar = {
            MiniPlayerBar(
                playback = playback,
                onOpenSong = onOpenSong,
                onOpenQueue = onOpenQueue,
                onTogglePlayPause = onTogglePlayPause,
                onStop = onStopPlayback,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedHomeTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Tab(
                    selected = selectedHomeTab == 0,
                    onClick = { selectedHomeTab = 0 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Daloskönyv")
                        }
                    },
                )
                Tab(
                    selected = selectedHomeTab == 1,
                    onClick = { selectedHomeTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (playlists.isNotEmpty()) {
                                    "Listák (${playlists.size})"
                                } else {
                                    "Listák"
                                },
                            )
                        }
                    },
                )
            }

            if (selectedHomeTab == 0) {
                CatalogTabContent(
                    uiState = uiState,
                    playback = playback,
                    onQueryChange = onQueryChange,
                    onSelectCategory = onSelectCategory,
                    onToggleAudioFilter = onToggleAudioFilter,
                    onToggleSheetFilter = onToggleSheetFilter,
                    onToggleMultiVersionFilter = onToggleMultiVersionFilter,
                    onToggleFavorite = onToggleFavorite,
                    onOpenSong = onOpenSong,
                    onQuickPlaySong = onQuickPlaySong,
                    onAddSongToPlaylist = onAddSongToPlaylist,
                    onPlayFiltered = onPlayFiltered,
                )
            } else {
                PlaylistsTabContent(
                    allSongs = allSongs,
                    favorites = uiState.favorites,
                    playlists = playlists,
                    playback = playback,
                    onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                    onOpenPlaylist = onOpenPlaylist,
                    onPlayPlaylist = onPlayPlaylist,
                    onPlayFavorites = onPlayFavorites,
                    onPlayAllAudio = onPlayAllAudio,
                )
            }
        }
    }
}

@Composable
private fun CatalogTabContent(
    uiState: SongListUiState,
    playback: PlaybackUiState,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleAudioFilter: () -> Unit,
    onToggleSheetFilter: () -> Unit,
    onToggleMultiVersionFilter: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    onQuickPlaySong: (Song) -> Unit,
    onAddSongToPlaylist: (Song) -> Unit,
    onPlayFiltered: (shuffle: Boolean) -> Unit,
) {
    val playableFilteredCount = remember(uiState.filteredSongs) {
        uiState.filteredSongs.count { it.hasRecordings }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Keresőmező
        OutlinedTextField(
            value = uiState.filter.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            placeholder = {
                Text(
                    text = "Keresés címre vagy dalszövegre…",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            trailingIcon = {
                if (uiState.filter.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Keresés törlése",
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )

        // Kategóriák
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(uiState.categories) { cat ->
                val selected = uiState.filter.selectedCategory == cat
                FilterChip(
                    selected = selected,
                    onClick = { onSelectCategory(cat) },
                    label = { Text(cat, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = if (cat == CATEGORY_FAVORITES) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }

        // Tartalomszűrők (Hanggal / Kottával / Több verzió) + Mindet lejátszás + találatszám
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CompactTogglePill(
                    selected = uiState.filter.onlyWithAudio,
                    onClick = onToggleAudioFilter,
                    icon = Icons.Filled.Headphones,
                    label = "Hanggal",
                )
                CompactTogglePill(
                    selected = uiState.filter.onlyWithSheets,
                    onClick = onToggleSheetFilter,
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = "Kottával",
                )
                CompactTogglePill(
                    selected = uiState.filter.onlyMultiVersion,
                    onClick = onToggleMultiVersionFilter,
                    icon = Icons.Filled.LibraryMusic,
                    label = "2+ verzió",
                )
                if (playableFilteredCount > 1) {
                    Surface(
                        onClick = { onPlayFiltered(false) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Szűrt lista lejátszása",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "Mind",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
            Text(
                text = "${uiState.filteredSongs.size} db",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Lista
        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text("Daloskönyv betöltése…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (uiState.filteredSongs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Nincs a szűrésnek megfelelő nóta.",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Próbálj más keresőszót vagy kapcsold ki a szűrőket.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(uiState.filteredSongs, key = { it.id }) { song ->
                    val isPlayingThis = playback.song?.id == song.id && playback.isPlaying
                    val isCurrentThis = playback.song?.id == song.id
                    SongListCard(
                        song = song,
                        searchQuery = uiState.filter.query,
                        isFavorite = song.id in uiState.favorites,
                        isCurrent = isCurrentThis,
                        isPlaying = isPlayingThis,
                        onClick = { onOpenSong(song.id) },
                        onQuickPlay = { onQuickPlaySong(song) },
                        onAddToPlaylist = { onAddSongToPlaylist(song) },
                        onToggleFavorite = { onToggleFavorite(song.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    allSongs: List<Song>,
    favorites: Set<String>,
    playlists: List<UserPlaylist>,
    playback: PlaybackUiState,
    onCreatePlaylistClick: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onPlayPlaylist: (playlistId: String, shuffle: Boolean) -> Unit,
    onPlayFavorites: (shuffle: Boolean) -> Unit,
    onPlayAllAudio: (shuffle: Boolean) -> Unit,
) {
    val songsById = remember(allSongs) { allSongs.associateBy { it.id } }
    val playableFavCount = remember(allSongs, favorites) {
        allSongs.count { it.id in favorites && it.hasRecordings }
    }
    val totalPlayableCount = remember(allSongs) {
        allSongs.count { it.hasRecordings }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = "Gyors lejátszás",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SmartPlaylistCard(
                    title = "Kedvencek",
                    subtitle = "$playableFavCount hangos nóta",
                    icon = Icons.Filled.Star,
                    enabled = playableFavCount > 0,
                    onPlay = { onPlayFavorites(false) },
                    onShuffle = { onPlayFavorites(true) },
                    modifier = Modifier.weight(1f),
                )
                SmartPlaylistCard(
                    title = "Összes nóta",
                    subtitle = "$totalPlayableCount hangos nóta",
                    icon = Icons.Filled.Headphones,
                    enabled = totalPlayableCount > 0,
                    onPlay = { onPlayAllAudio(false) },
                    onShuffle = { onPlayAllAudio(true) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Saját lejátszási listáim",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (playlists.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Még nincs saját lejátszási listád",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Állíts össze saját listát szakestélyhez, próbához vagy utazáshoz, és hallgasd sorban vagy keverve – akár kikapcsolt képernyővel is!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = onCreatePlaylistClick) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Új lista létrehozása")
                        }
                    }
                }
            }
        } else {
            items(playlists, key = { it.id }) { pl ->
                val resolvedCount = remember(pl.items, songsById) {
                    pl.items.count { entry -> songsById[entry.songId]?.hasRecordings == true }
                }
                val totalSec = remember(pl.items, songsById) {
                    pl.items.sumOf { entry ->
                        val s = songsById[entry.songId] ?: return@sumOf 0.0
                        s.recordings.getOrNull(
                            entry.recordingIndex.coerceIn(0, (s.recordings.size - 1).coerceAtLeast(0)),
                        )?.duration ?: 0.0
                    }.roundToInt()
                }
                val isPlayingThis = playback.activePlaylistId == pl.id && playback.isPlaying
                val isActiveThis = playback.activePlaylistId == pl.id

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPlaylist(pl.id) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActiveThis) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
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
                            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isActiveThis) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isPlayingThis) {
                                    Icons.Filled.GraphicEq
                                } else {
                                    Icons.AutoMirrored.Filled.QueueMusic
                                },
                                contentDescription = null,
                                tint = if (isActiveThis) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (resolvedCount == 0) {
                                    "Üres lista"
                                } else {
                                    "$resolvedCount nóta • ${formatDurationSeconds(totalSec)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (resolvedCount > 0) {
                            IconButton(
                                onClick = { onPlayPlaylist(pl.id, true) },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shuffle,
                                    contentDescription = "Kevert lejátszás",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .clickable { onPlayPlaylist(pl.id, false) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Lista lejátszása",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    onClick = onPlay,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Lejátszás",
                            modifier = Modifier.size(16.dp),
                            tint = if (enabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "Indít",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        )
                    }
                }
                Surface(
                    onClick = onShuffle,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    color = if (enabled) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Keverés",
                            modifier = Modifier.size(16.dp),
                            tint = if (enabled) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTogglePill(
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun SongListCard(
    song: Song,
    searchQuery: String,
    isFavorite: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val previewLine = remember(song.id, searchQuery) {
        findBestPreviewLine(song, searchQuery)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isCurrent) 1.5.dp else 1.dp,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (previewLine.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = previewLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (song.hasRecordings) {
                        val multi = song.recordings.size > 1
                        BadgeChip(
                            text = if (multi) "${song.recordings.size} verzió" else "Hang",
                            icon = if (isPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                            containerColor = if (multi) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (multi) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                    }
                    if (song.hasSheets) {
                        BadgeChip(
                            text = if (song.sheets.size > 1) "${song.sheets.size} kotta" else "Kotta",
                            icon = Icons.AutoMirrored.Filled.QueueMusic,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    if (song.hasLyrics) {
                        BadgeChip(
                            text = "Szöveg",
                            icon = Icons.Outlined.Description,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Kedvenc",
                        tint = if (isFavorite) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (song.hasRecordings) {
                    IconButton(
                        onClick = onAddToPlaylist,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Listához vagy sorhoz adás",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isPlaying) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                            )
                            .clickable(onClick = onQuickPlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Szünet" else "Lejátszás",
                            tint = if (isPlaying) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private fun findBestPreviewLine(song: Song, query: String): String {
    val normQ = normalizeForSearch(query)
    if (normQ.isNotBlank() && song.lyrics.isNotEmpty()) {
        val tokens = normQ.split(" ")
        for (lv in song.lyrics) {
            val match = lv.text.lineSequence().firstOrNull { line ->
                val nl = normalizeForSearch(line)
                nl.isNotBlank() && tokens.any { nl.contains(it) }
            }
            if (match != null) return "„${match.trim()}”"
        }
    }
    if (song.firstLine.isNotBlank()) return song.firstLine
    val firstRec = song.recordings.firstOrNull()
    return if (firstRec != null) {
        if (firstRec.album.isNotBlank()) "${firstRec.artist} — ${firstRec.album}" else firstRec.artist
    } else {
        song.section
    }
}
