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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.SportsBar
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.ui.components.FullscreenSheetDialog
import hu.selmec.notak.ui.components.MiniPlayerBar
import hu.selmec.notak.ui.components.SheetMusicCard
import hu.selmec.notak.ui.components.SongPlayerDock

private enum class DetailTab { LYRICS, TRANSLATIONS, SHEETS, VERSIONS }

private val SPEAKER_REGEX = Regex(
    "^((?:Szóló|Kar|Kórus|Ref\\.?|Refrén|Korsómester|Alvég|Felvég|Elnök|Praeses|Balek|Firma|Mind|Másik fordítás)\\s*:)(.*)$"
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
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPreviousVersion: () -> Unit,
    onNextVersion: () -> Unit,
    onStopPlayback: () -> Unit,
    onOpenPlayingSong: (String) -> Unit,
) {
    val availableTabs = remember(song.id) {
        buildList {
            if (song.hasLyrics) add(DetailTab.LYRICS)
            if (song.hasTranslations) add(DetailTab.TRANSLATIONS)
            if (song.hasSheets) add(DetailTab.SHEETS)
            if (song.hasRecordings) add(DetailTab.VERSIONS)
        }
    }

    var selectedTabIndex by rememberSaveable(song.id) { mutableIntStateOf(0) }
    val safeTabIndex = selectedTabIndex.coerceIn(0, (availableTabs.size - 1).coerceAtLeast(0))
    val currentTab = availableTabs.getOrNull(safeTabIndex)

    var selectedLyricsVersion by rememberSaveable(song.id) { mutableIntStateOf(0) }
    var selectedTranslationVersion by rememberSaveable(song.id) { mutableIntStateOf(0) }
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
            if (song.hasRecordings) {
                SongPlayerDock(
                    song = song,
                    playback = playback,
                    onPlayVersion = onPlayVersion,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    onPreviousVersion = onPreviousVersion,
                    onNextVersion = onNextVersion,
                )
            } else if (playback.song != null) {
                MiniPlayerBar(
                    playback = playback,
                    onOpenSong = onOpenPlayingSong,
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
            if (availableTabs.size > 1) {
                val compactTabs = availableTabs.size >= 4
                PrimaryTabRow(
                    selectedTabIndex = safeTabIndex,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    availableTabs.forEachIndexed { idx, tab ->
                        val (label, icon) = when (tab) {
                            DetailTab.LYRICS -> "Szöveg" to Icons.Outlined.Description
                            DetailTab.TRANSLATIONS -> (if (song.translations.size > 1) "Visszaitatás (${song.translations.size})" else "Visszaitatás") to Icons.Filled.SportsBar
                            DetailTab.SHEETS -> (if (song.sheets.size > 1) "Kotta (${song.sheets.size})" else "Kotta") to Icons.AutoMirrored.Filled.QueueMusic
                            DetailTab.VERSIONS -> "Verziók (${song.recordings.size})" to Icons.Filled.LibraryMusic
                        }
                        if (compactTabs) {
                            Tab(
                                selected = safeTabIndex == idx,
                                onClick = { selectedTabIndex = idx },
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        } else {
                            Tab(
                                selected = safeTabIndex == idx,
                                onClick = { selectedTabIndex = idx },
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
            }

            when (currentTab) {
                DetailTab.LYRICS -> LyricsTabContent(
                    song = song,
                    selectedVersion = selectedLyricsVersion,
                    onSelectVersion = { selectedLyricsVersion = it },
                    fontSizeSp = lyricsFontSize,
                    onChangeFontSize = onChangeFontSize,
                    onJumpToSheets = if (song.hasSheets) {
                        {
                            val sheetsIdx = availableTabs.indexOf(DetailTab.SHEETS)
                            if (sheetsIdx >= 0) selectedTabIndex = sheetsIdx
                        }
                    } else {
                        null
                    },
                )

                DetailTab.TRANSLATIONS -> TranslationsTabContent(
                    song = song,
                    selectedVersion = selectedTranslationVersion,
                    onSelectVersion = { selectedTranslationVersion = it },
                    fontSizeSp = lyricsFontSize,
                    onChangeFontSize = onChangeFontSize,
                )

                DetailTab.SHEETS -> SheetsTabContent(
                    song = song,
                    onOpenFullscreen = { fullscreenSheet = it },
                )

                DetailTab.VERSIONS -> VersionsTabContent(
                    song = song,
                    playback = playback,
                    onPlayVersion = onPlayVersion,
                )

                null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Ehhez a tételhez nincs megjeleníthető tartalom.")
                }
            }
        }
    }
}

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

        // Ha több szövegforrás van (pl. Nóták 2023 + Kollegalitás), forrásválasztó
        if (song.lyrics.size > 1) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(song.lyrics) { index, lv ->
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
                    SelectionContainer {
                        Text(
                            text = song.notes,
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
private fun TranslationsTabContent(
    song: Song,
    selectedVersion: Int,
    onSelectVersion: (Int) -> Unit,
    fontSizeSp: Float,
    onChangeFontSize: (Float) -> Unit,
) {
    val scrollState = rememberScrollState()
    val safeIndex = selectedVersion.coerceIn(0, (song.translations.size - 1).coerceAtLeast(0))
    val trans = song.translations.getOrNull(safeIndex) ?: return
    val accentColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SportsBar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (song.translations.size > 1) {
                        "${song.translations.size} visszaitatás"
                    } else {
                        "Visszaitatás"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                )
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

        if (song.translations.size > 1) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(song.translations) { index, tr ->
                    FilterChip(
                        selected = index == safeIndex,
                        onClick = { onSelectVersion(index) },
                        label = {
                            Text(
                                text = tr.source,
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

        val styled = remember(trans.text, accentColor) {
            formatLyricsAnnotated(trans.text, accentColor)
        }

        SelectionContainer {
            Text(
                text = styled,
                fontFamily = FontFamily.Serif,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.52f).sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "Forrás: ${trans.source}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
                text = "Koppints a kottára a teljes képernyős, nagyítható nézethez.",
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
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = if (song.recordings.size > 1) {
                    "${song.recordings.size} különböző felvétel található a gépedről:"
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
                        Text(
                            text = rec.album,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (rec.title.lowercase() != song.title.lowercase()) {
                            Text(
                                text = "Fájlcím: ${rec.title}",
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
                }
            }
        }
    }
}

private fun formatLyricsAnnotated(text: String, accentColor: Color) = buildAnnotatedString {
    val lines = text.lines()
    lines.forEachIndexed { i, line ->
        val trimmed = line.trimStart()
        val match = SPEAKER_REGEX.matchEntire(trimmed)
        if (match != null) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor)) {
                append(match.groupValues[1])
            }
            append(match.groupValues[2])
        } else {
            append(line)
        }
        if (i < lines.lastIndex) append('\n')
    }
}
