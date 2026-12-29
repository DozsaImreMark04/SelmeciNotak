package hu.selmec.notak.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.selmec.notak.data.SheetMusic
import hu.selmec.notak.data.Song
import hu.selmec.notak.platform.LocalAppPlatform
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.ui.components.FullscreenSheetDialog
import hu.selmec.notak.ui.components.MiniPlayerBar
import hu.selmec.notak.ui.components.SheetMusicCard
import hu.selmec.notak.ui.components.SongPlayerDock
import hu.selmec.notak.ui.components.VersionChips
import kotlinx.coroutines.launch

private enum class DetailTab { LYRICS, SHEETS, LYRICS_AND_SHEETS, VERSIONS }

private val SIDE_BY_SIDE_MIN_WIDTH = 760.dp

private val REF_STANDALONE_REGEX = Regex(
    "^((?:Refr?\\.?|Refrén):?)(\\s*://.*)?$",
    RegexOption.IGNORE_CASE,
)

private val LEADING_LABEL_REGEX = Regex(
    "^(?:(//:\\s*))?((?:Refr?\\.?|Refrén|Szóló|Kar(?:\\s*\\([^)]+\\))?|Kórus|Korsómester|Alvég|Felvég|Elnök|Praeses|Balekcsősz|Balek|balek|Keresztapa|Keresztanya|Firma|Mind|Ivás/Itatás|Itatás|Mesélő|Kérdező|Felelő|Búcsúztató|Búcsúztatott|Isten|Noé|Mester|Vsz\\.?|Próza|Bevezető szöveg|Soproni verzió|Másik fordítás|A nótázás befejezéséhez|A két utolsó sor dallamára ismétléskor)\\s*:)(.*)$"
)

private val INLINE_SPEAKER_REGEX = Regex(
    "(?<=\\s)((?:Alvég|Felvég|Szóló|Kar|Ref\\.):)(?=\\s|$)"
)

private val TRAILING_REF_REGEX = Regex(
    "^(.*\\s)(Refr?\\.?|Refrén)$",
    RegexOption.IGNORE_CASE,
)

private val NOTE_LABEL_REGEX = Regex(
    "^((?:Szöveg és dallam|Dallam és [Ss]zöveg|Szöveg|Dallam|Eredeti cím(?:, nyelv)?|Eredeti kezdősor|(?:\\d+\\.\\s*)?[Ff]ordít(?:ás|ó|otta(?: és átdolgozta)?)|Fordítás és átirat|Második fordítás|Harmadik fordítás|Megjegyzés|Gyűjtötte|Lejegyezte|Át[ií]rat|Alcím|Forrás|A szóló [^:]+|A kar [^:]+|Szómagyarázat|•\\s*[^:]+):)(.*)$"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongDetailScreen(
    song: Song,
    playback: PlaybackUiState,
    isFavorite: Boolean,
    lyricsFontSize: Float,
    keepScreenOn: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onPlayVersion: (Int) -> Unit,
    onAddVersionToPlaylist: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPreviousTrack: () -> Unit,
    onNextTrack: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenQueue: () -> Unit,
    onStopPlayback: () -> Unit,
    onOpenPlayingSong: (String) -> Unit,
) {
    val isDesktop = LocalAppPlatform.current.isDesktop
    var selectedLyricsVersion by rememberSaveable(song.id) { mutableIntStateOf(0) }
    var fullscreenSheet by remember { mutableStateOf<SheetMusic?>(null) }

    fullscreenSheet?.let { sheet ->
        FullscreenSheetDialog(
            songTitle = song.title,
            sheet = sheet,
            onDismiss = { fullscreenSheet = null },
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
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Vissza",
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.section,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    if (song.hasRecordings) {
                        val isActive = playback.song?.id == song.id
                        val activeRecIdx = if (isActive) playback.recordingIndex else 0
                        if (isDesktop) {
                            val isPlaying = isActive && playback.isPlaying
                            FilledTonalButton(onClick = { onPlayVersion(activeRecIdx) }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isPlaying) "Szünet" else "Lejátszás")
                            }
                        }
                        IconButton(onClick = { onAddVersionToPlaylist(activeRecIdx) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = "Listához vagy sorhoz adás",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (!isDesktop) {
                        IconButton(onClick = onToggleKeepScreenOn) {
                            Icon(
                                imageVector = if (keepScreenOn) Icons.Filled.WbSunny else Icons.Filled.ScreenLockPortrait,
                                contentDescription = if (keepScreenOn) {
                                    "Képernyő ébren tartása bekapcsolva"
                                } else {
                                    "Képernyő ébren tartása kikapcsolva"
                                },
                                tint = if (keepScreenOn) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            )
                        }
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Kedvenc",
                            tint = if (isFavorite) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (isDesktop) {
                // The window has one player bar for every screen
            } else if (song.hasRecordings) {
                SongPlayerDock(
                    song = song,
                    playback = playback,
                    onPlayVersion = onPlayVersion,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onPreviousTrack = onPreviousTrack,
                    onNextTrack = onNextTrack,
                    onCycleRepeat = onCycleRepeat,
                    onToggleShuffle = onToggleShuffle,
                    onOpenQueue = onOpenQueue,
                    onOpenPlayingSong = onOpenPlayingSong,
                )
            } else if (playback.song != null) {
                MiniPlayerBar(
                    playback = playback,
                    onOpenSong = onOpenPlayingSong,
                    onOpenQueue = onOpenQueue,
                    onTogglePlayPause = onTogglePlayPause,
                    onStop = onStopPlayback,
                )
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val sideBySide = isDesktop && song.hasLyrics && song.hasSheets && maxWidth >= SIDE_BY_SIDE_MIN_WIDTH
            val availableTabs = remember(song.id, sideBySide) {
                buildList {
                    if (sideBySide) {
                        add(DetailTab.LYRICS_AND_SHEETS)
                    } else {
                        if (song.hasLyrics) add(DetailTab.LYRICS)
                        if (song.hasSheets) add(DetailTab.SHEETS)
                    }
                    if (song.hasRecordings) add(DetailTab.VERSIONS)
                }
            }

            val pagerState = rememberPagerState(
                initialPage = 0,
                pageCount = { availableTabs.size.coerceAtLeast(1) },
            )
            val coroutineScope = rememberCoroutineScope()
            val safeTabIndex = pagerState.currentPage.coerceIn(0, (availableTabs.size - 1).coerceAtLeast(0))

            LaunchedEffect(song.id) {
                if (pagerState.currentPage != 0) {
                    pagerState.scrollToPage(0)
                }
            }

            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                if (isDesktop && song.recordings.size > 1) {
                    VersionChips(song = song, playback = playback, onPlayVersion = onPlayVersion)
                }
                if (availableTabs.size > 1) {
                    PrimaryTabRow(
                        selectedTabIndex = safeTabIndex,
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        availableTabs.forEachIndexed { idx, tab ->
                            val (label, icon) = when (tab) {
                                DetailTab.LYRICS -> (if (song.lyrics.size > 1) "Szöveg (${song.lyrics.size})" else "Szöveg") to Icons.Outlined.Description
                                DetailTab.SHEETS -> (if (song.sheets.size > 1) "Kotta (${song.sheets.size})" else "Kotta") to Icons.AutoMirrored.Filled.QueueMusic
                                DetailTab.LYRICS_AND_SHEETS -> "Szöveg és kotta" to Icons.Outlined.Description
                                DetailTab.VERSIONS -> "Verziók (${song.recordings.size})" to Icons.Filled.LibraryMusic
                            }
                            Tab(
                                selected = safeTabIndex == idx,
                                onClick = {
                                    coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                                },
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                if (availableTabs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Ehhez a tételhez nincs megjeleníthető tartalom.")
                    }
                } else {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = availableTabs.size > 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        when (availableTabs.getOrNull(page)) {
                            DetailTab.LYRICS -> LyricsTabContent(
                                song = song,
                                selectedVersion = selectedLyricsVersion,
                                onSelectVersion = { selectedLyricsVersion = it },
                                fontSizeSp = lyricsFontSize,
                                onChangeFontSize = onChangeFontSize,
                                onJumpToSheets = if (song.hasSheets) {
                                    {
                                        val sheetsIdx = availableTabs.indexOf(DetailTab.SHEETS)
                                        if (sheetsIdx >= 0) {
                                            coroutineScope.launch { pagerState.animateScrollToPage(sheetsIdx) }
                                        }
                                    }
                                } else {
                                    null
                                },
                            )

                            DetailTab.SHEETS -> SheetsTabContent(
                                song = song,
                                onOpenFullscreen = { fullscreenSheet = it },
                            )

                            DetailTab.LYRICS_AND_SHEETS -> Row(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.weight(1f)) {
                                    LyricsTabContent(
                                        song = song,
                                        selectedVersion = selectedLyricsVersion,
                                        onSelectVersion = { selectedLyricsVersion = it },
                                        fontSizeSp = lyricsFontSize,
                                        onChangeFontSize = onChangeFontSize,
                                        onJumpToSheets = null,
                                    )
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    SheetsTabContent(
                                        song = song,
                                        onOpenFullscreen = { fullscreenSheet = it },
                                    )
                                }
                            }

                            DetailTab.VERSIONS -> VersionsTabContent(
                                song = song,
                                playback = playback,
                                onPlayVersion = onPlayVersion,
                                onAddVersionToPlaylist = onAddVersionToPlaylist,
                            )

                            null -> Unit
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricsTabContent(
    song: Song,
    selectedVersion: Int,
    onSelectVersion: (Int) -> Unit,
    fontSizeSp: Float,
    onChangeFontSize: (Float) -> Unit,
    onJumpToSheets: (() -> Unit)?,
) {
    val scrollState = rememberScrollState()
    val safeIndex = selectedVersion.coerceIn(0, (song.lyrics.size - 1).coerceAtLeast(0))
    val lyricsVersion = song.lyrics.getOrNull(safeIndex) ?: return
    val accentColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        // Cím + más néven + betűméret / kotta gyorsgomb
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (onJumpToSheets != null) {
                Surface(
                    onClick = onJumpToSheets,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Kotta megnyitása",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            // Betűméret váltó
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onChangeFontSize(-1.5f) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TextDecrease,
                            contentDescription = "Kisebb betű",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "${fontSizeSp.toInt()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = { onChangeFontSize(1.5f) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TextIncrease,
                            contentDescription = "Nagyobb betű",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (song.altTitles.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Más néven: ${song.altTitles.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Ha több szövegverzió / forrás van (pl. Dal az Elnökhöz 1–3. változat, Nóták 2023 + Kollegalitás)
        if (song.lyrics.size > 1) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Szövegváltozatok (${song.lyrics.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                song.lyrics.forEachIndexed { index, lv ->
                    FilterChip(
                        selected = index == safeIndex,
                        onClick = { onSelectVersion(index) },
                        label = {
                            Text(
                                text = "${lv.shortSource}${if (song.lyrics.count { it.shortSource == lv.shortSource } > 1) " #${index + 1}" else ""}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Dalszöveg kijelölhetően, szólam-kiemeléssel
        val styledLyrics = remember(lyricsVersion.text, accentColor) {
            formatLyricsAnnotated(lyricsVersion.text, accentColor)
        }

        SelectionContainer {
            Text(
                text = styledLyrics,
                fontFamily = FontFamily.Serif,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.52f).sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Forrás: ${lyricsVersion.source}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Történet / megjegyzés a Nóták 2023 daloskönyvből
        if (song.notes.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Háttér és történet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val noteLabelColor = MaterialTheme.colorScheme.onSurface
                    val styledNotes = remember(song.notes, noteLabelColor) {
                        formatNotesAnnotated(song.notes, noteLabelColor)
                    }
                    SelectionContainer {
                        Text(
                            text = styledNotes,
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SheetsTabContent(
    song: Song,
    onOpenFullscreen: (SheetMusic) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = if (LocalAppPlatform.current.isDesktop) {
                    "Kattints a kottára a teljes méretű, nagyítható nézethez."
                } else {
                    "Koppints a kottára a teljes képernyős, nagyítható nézethez."
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(song.sheets) { idx, sheet ->
            SheetMusicCard(
                sheet = sheet,
                index = idx,
                total = song.sheets.size,
                onOpenFullscreen = { onOpenFullscreen(sheet) },
            )
        }
    }
}

@Composable
private fun VersionsTabContent(
    song: Song,
    playback: PlaybackUiState,
    onPlayVersion: (Int) -> Unit,
    onAddVersionToPlaylist: (Int) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = if (song.recordings.size > 1) {
                    "${song.recordings.size} elérhető felvétel:"
                } else {
                    "Elérhető felvétel:"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(song.recordings) { index, rec ->
            val isSelected = playback.song?.id == song.id && playback.recordingIndex == index
            val isPlaying = isSelected && playback.isPlaying
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlayVersion(index) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when {
                                isPlaying -> Icons.Filled.Pause
                                isSelected -> Icons.Filled.PlayArrow
                                else -> Icons.Filled.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Szünet" else "Lejátszás",
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rec.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (rec.album.isNotBlank()) {
                            Text(
                                text = rec.album,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (rec.title.lowercase() != song.title.lowercase()) {
                            Text(
                                text = rec.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        if (isPlaying) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "Szól",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = rec.durationText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { onAddVersionToPlaylist(index) },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Verzió hozzáadása listához",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatLyricsAnnotated(text: String, accentColor: Color) = buildAnnotatedString {
    val labelStyle = SpanStyle(fontWeight = FontWeight.Bold, color = accentColor)
    val lines = text.lines()
    lines.forEachIndexed { i, line ->
        val trimmed = line.trimStart()
        val standaloneRef = REF_STANDALONE_REGEX.matchEntire(trimmed)
        if (standaloneRef != null) {
            withStyle(labelStyle) {
                append(standaloneRef.groupValues[1])
            }
            if (standaloneRef.groupValues[2].isNotEmpty()) {
                append(standaloneRef.groupValues[2])
            }
        } else {
            var remaining = trimmed
            // Egymás utáni szólam-/refrén-címkék kezelése (pl. "Ref.: Kar: ...", "//: Kar (itatás): ...")
            while (true) {
                val lead = LEADING_LABEL_REGEX.matchEntire(remaining) ?: break
                if (lead.groupValues[1].isNotEmpty()) {
                    append(lead.groupValues[1])
                }
                withStyle(labelStyle) {
                    append(lead.groupValues[2])
                }
                val after = lead.groupValues[3]
                val leadingWs = after.takeWhile { it == ' ' }
                val restTrimmed = after.drop(leadingWs.length)
                if (restTrimmed.isNotEmpty() && LEADING_LABEL_REGEX.matches(restTrimmed)) {
                    append(leadingWs)
                    remaining = restTrimmed
                } else {
                    remaining = after
                    break
                }
            }
            // Soron belüli második szólam (pl. "Alvég: Éliás! Felvég: Tóbiás!") és sor végi "Ref."
            val trailRef = TRAILING_REF_REGEX.matchEntire(remaining)
            val bodyPart = trailRef?.groupValues?.get(1) ?: remaining
            var cursor = 0
            for (m in INLINE_SPEAKER_REGEX.findAll(bodyPart)) {
                if (m.range.first > cursor) {
                    append(bodyPart.substring(cursor, m.range.first))
                }
                withStyle(labelStyle) {
                    append(m.value)
                }
                cursor = m.range.last + 1
            }
            if (cursor < bodyPart.length) {
                append(bodyPart.substring(cursor))
            }
            if (trailRef != null) {
                withStyle(labelStyle) {
                    append(trailRef.groupValues[2])
                }
            }
        }
        if (i < lines.lastIndex) append('\n')
    }
}

private fun formatNotesAnnotated(text: String, labelColor: Color) = buildAnnotatedString {
    val labelStyle = SpanStyle(fontWeight = FontWeight.SemiBold, color = labelColor)
    val lines = text.lines()
    lines.forEachIndexed { i, line ->
        val m = NOTE_LABEL_REGEX.matchEntire(line)
        if (m != null) {
            withStyle(labelStyle) {
                append(m.groupValues[1])
            }
            append(m.groupValues[2])
        } else {
            append(line)
        }
        if (i < lines.lastIndex) append('\n')
    }
}
