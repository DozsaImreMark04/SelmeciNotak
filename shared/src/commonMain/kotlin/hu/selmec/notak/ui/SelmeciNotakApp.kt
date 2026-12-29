package hu.selmec.notak.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.savedstate.read
import hu.selmec.notak.platform.AppPlatform
import hu.selmec.notak.platform.LocalAppPlatform
import hu.selmec.notak.ui.components.AddToPlaylistSheet
import hu.selmec.notak.ui.components.AddToPlaylistTarget
import hu.selmec.notak.ui.components.AppUpdateDialog
import hu.selmec.notak.ui.components.DesktopPlayerBar
import hu.selmec.notak.ui.components.QueueBottomSheet
import hu.selmec.notak.ui.screens.PlaylistDetailScreen
import hu.selmec.notak.ui.screens.SongDetailScreen
import hu.selmec.notak.ui.screens.SongListScreen
import hu.selmec.notak.ui.theme.SelmeciNotakTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val LIST_PANE_WIDTH = 420.dp
private val TWO_PANE_MIN_WIDTH = 900.dp

private val NO_PENDING_OPEN: StateFlow<Boolean> = MutableStateFlow(false)

@Composable
fun SelmeciNotakApp(
    platform: AppPlatform,
    vm: MainViewModel,
    openNowPlayingPending: StateFlow<Boolean> = NO_PENDING_OPEN,
    onConsumeOpenNowPlaying: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    systemBarsEffect: @Composable (isDark: Boolean, background: Color) -> Unit = { _, _ -> },
    keepScreenOnEffect: @Composable (enabled: Boolean) -> Unit = {},
) {
    CompositionLocalProvider(LocalAppPlatform provides platform) {
        AppContent(
            isDesktop = platform.isDesktop,
            vm = vm,
            openNowPlayingPending = openNowPlayingPending,
            onConsumeOpenNowPlaying = onConsumeOpenNowPlaying,
            onRequestNotificationPermission = onRequestNotificationPermission,
            searchFocusRequester = searchFocusRequester,
            systemBarsEffect = systemBarsEffect,
            keepScreenOnEffect = keepScreenOnEffect,
        )
    }
}

@Composable
private fun AppContent(
    isDesktop: Boolean,
    vm: MainViewModel,
    openNowPlayingPending: StateFlow<Boolean>,
    onConsumeOpenNowPlaying: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    searchFocusRequester: FocusRequester,
    systemBarsEffect: @Composable (isDark: Boolean, background: Color) -> Unit,
    keepScreenOnEffect: @Composable (enabled: Boolean) -> Unit,
) {
    val darkPref by vm.darkTheme.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val isDark = darkPref ?: systemDark

    val listState by vm.listUiState.collectAsState()
    val allSongs by vm.allSongs.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val playback by vm.playbackState.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val lyricsFontSize by vm.lyricsFontSize.collectAsState()
    val keepScreenOn by vm.keepScreenOn.collectAsState()
    val shouldOpenNowPlaying by openNowPlayingPending.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var addToPlaylistTarget by remember { mutableStateOf<AddToPlaylistTarget?>(null) }
    var showQueueSheet by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.playerController.setOnPlaybackStartedListener(onRequestNotificationPermission)
    }

    LaunchedEffect(vm) {
        vm.snackbarMessages.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short,
            )
        }
    }

    SelmeciNotakTheme(darkThemeOverride = darkPref) {
        val bgColor = MaterialTheme.colorScheme.background
        systemBarsEffect(isDark, bgColor)
        val navController = rememberNavController()

        // Értesítési lejátszó widgetre koppintva nyissuk meg az épp szóló nótát
        LaunchedEffect(shouldOpenNowPlaying, playback.song?.id) {
            val playingId = playback.song?.id
            if (shouldOpenNowPlaying && playingId != null) {
                onConsumeOpenNowPlaying()
                navController.navigate("detail/$playingId") {
                    launchSingleTop = true
                }
            }
        }

        AppUpdateDialog(
            state = updateState,
            onDismiss = vm::dismissUpdateDialog,
            onStartDownload = vm::startUpdateDownloadAndInstall,
            onCancelDownload = vm::cancelUpdateDownload,
            onOpenPermissionSettings = vm::openInstallPermissionSettings,
            onLaunchInstaller = vm::launchDownloadedInstaller,
            onOpenInBrowser = vm::openReleaseInBrowser,
        )

        addToPlaylistTarget?.let { target ->
            AddToPlaylistSheet(
                target = target,
                playlists = playlists,
                onDismiss = { addToPlaylistTarget = null },
                onPlayNext = vm::playNextInQueue,
                onAddToQueue = vm::addToQueue,
                onAddToExistingPlaylist = vm::addSongToPlaylist,
                onCreatePlaylistWithSong = { name, song, recIdx ->
                    vm.createPlaylist(name, song, recIdx)
                },
            )
        }

        if (showQueueSheet && playback.song != null) {
            QueueBottomSheet(
                playback = playback,
                onDismiss = { showQueueSheet = false },
                onOpenSong = { songId ->
                    navController.navigate("detail/$songId") {
                        launchSingleTop = true
                    }
                },
                onTogglePlayPause = vm.playerController::togglePlayPause,
                onSeekTo = vm.playerController::seekTo,
                onPreviousTrack = vm.playerController::previousTrackOrVersion,
                onNextTrack = vm.playerController::nextTrackOrVersion,
                onCycleRepeat = vm::cycleRepeatMode,
                onToggleShuffle = vm::toggleShuffle,
                onJumpToIndex = vm.playerController::jumpToQueueIndex,
                onRemoveAt = vm.playerController::removeFromQueue,
                onMoveItem = vm.playerController::moveQueueItem,
                onSaveQueueAsPlaylist = vm::saveCurrentQueueAsPlaylist,
                onStop = vm.playerController::stop,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor),
        ) {
            val twoPane = isDesktop && maxWidth >= TWO_PANE_MIN_WIDTH

            // With the list always visible, picking another item replaces the open one instead of
            // piling up on the back stack.
            val navigateFromList: (String) -> Unit = { route ->
                navController.navigate(route) {
                    launchSingleTop = true
                    if (twoPane) popUpTo("list")
                }
            }
            val openSong: (String) -> Unit = { songId -> navigateFromList("detail/$songId") }
            val openPlaylist: (String) -> Unit = { playlistId -> navigateFromList("playlist/$playlistId") }

            val songList: @Composable () -> Unit = {
                SongListScreen(
                    uiState = listState,
                    allSongs = allSongs,
                    playlists = playlists,
                    playback = playback,
                    isDarkTheme = isDark,
                    onQueryChange = vm::setQuery,
                    onSelectCategory = vm::selectCategory,
                    onToggleAudioFilter = vm::toggleOnlyWithAudio,
                    onToggleSheetFilter = vm::toggleOnlyWithSheets,
                    onToggleMultiVersionFilter = vm::toggleOnlyMultiVersion,
                    onCycleSort = vm::cycleSortMode,
                    onToggleDarkTheme = { vm.toggleDarkTheme(isDark) },
                    onToggleFavorite = vm::toggleFavorite,
                    onOpenSong = openSong,
                    onQuickPlaySong = { song ->
                        vm.playSong(song, 0)
                    },
                    onAddSongToPlaylist = { song ->
                        addToPlaylistTarget = AddToPlaylistTarget(song, 0)
                    },
                    onCreatePlaylist = { name ->
                        val created = vm.createPlaylist(name)
                        if (created != null) {
                            openPlaylist(created.id)
                        }
                    },
                    onOpenPlaylist = openPlaylist,
                    onPlayPlaylist = { playlistId, shuffle ->
                        vm.playPlaylist(playlistId, startIndex = 0, shuffle = shuffle)
                    },
                    onPlayFavorites = vm::playFavorites,
                    onPlayAllAudio = vm::playAllAudioSongs,
                    onOpenQueue = { showQueueSheet = true },
                    onTogglePlayPause = vm.playerController::togglePlayPause,
                    onStopPlayback = vm.playerController::stop,
                    showMiniPlayer = !isDesktop,
                    searchFocusRequester = searchFocusRequester,
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (twoPane) {
                        Box(modifier = Modifier.width(LIST_PANE_WIDTH).fillMaxHeight()) {
                            songList()
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    NavHost(
                        navController = navController,
                        startDestination = "list",
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        enterTransition = { fadeIn(animationSpec = tween(160)) },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { fadeOut(animationSpec = tween(140)) },
                    ) {
                        composable("list") {
                            if (twoPane) {
                                EmptyDetailPane()
                            } else {
                                songList()
                            }
                        }

                        composable(
                            route = "playlist/{playlistId}",
                            arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
                        ) { entry ->
                            val playlistId = entry.arguments?.read { getStringOrNull("playlistId") } ?: return@composable
                            val playlist = playlists.firstOrNull { it.id == playlistId }
                            if (playlist != null) {
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    allSongs = allSongs,
                                    favorites = listState.favorites,
                                    playback = playback,
                                    onBack = { navController.popBackStack() },
                                    onRenamePlaylist = { newName -> vm.renamePlaylist(playlist.id, newName) },
                                    onDeletePlaylist = { vm.deletePlaylist(playlist.id) },
                                    onPlayPlaylist = { startIdx, shuffle ->
                                        vm.playPlaylist(playlist.id, startIndex = startIdx, shuffle = shuffle)
                                    },
                                    onAddSong = { song, recIdx ->
                                        vm.addSongToPlaylist(playlist.id, song, recIdx)
                                    },
                                    onRemoveEntry = { entryId ->
                                        vm.removeEntryFromPlaylist(playlist.id, entryId)
                                    },
                                    onMoveEntry = { from, to ->
                                        vm.movePlaylistEntry(playlist.id, from, to)
                                    },
                                    onUpdateEntryVersion = { entryId, recIdx ->
                                        vm.updatePlaylistEntryVersion(playlist.id, entryId, recIdx)
                                    },
                                    onPlayNext = vm::playNextInQueue,
                                    onOpenSong = { songId ->
                                        navController.navigate("detail/$songId")
                                    },
                                    onTogglePlayPause = vm.playerController::togglePlayPause,
                                    onOpenQueue = { showQueueSheet = true },
                                    onStopPlayback = vm.playerController::stop,
                                )
                            }
                        }

                        composable(
                            route = "detail/{songId}",
                            arguments = listOf(navArgument("songId") { type = NavType.StringType }),
                        ) { entry ->
                            val songId = entry.arguments?.read { getStringOrNull("songId") } ?: return@composable
                            val song = allSongs.firstOrNull { it.id == songId } ?: vm.songById(songId)

                            // A dal részleteinél ébren tartható a képernyő nótázás közben
                            keepScreenOnEffect(keepScreenOn)

                            if (song != null) {
                                SongDetailScreen(
                                    song = song,
                                    playback = playback,
                                    isFavorite = song.id in listState.favorites,
                                    lyricsFontSize = lyricsFontSize,
                                    keepScreenOn = keepScreenOn,
                                    onBack = { navController.popBackStack() },
                                    onToggleFavorite = { vm.toggleFavorite(song.id) },
                                    onChangeFontSize = vm::changeLyricsFontSize,
                                    onToggleKeepScreenOn = vm::toggleKeepScreenOn,
                                    onPlayVersion = { idx -> vm.playSong(song, idx) },
                                    onAddVersionToPlaylist = { idx ->
                                        addToPlaylistTarget = AddToPlaylistTarget(song, idx)
                                    },
                                    onTogglePlayPause = vm.playerController::togglePlayPause,
                                    onSeekTo = vm.playerController::seekTo,
                                    onSeekBy = vm.playerController::seekBy,
                                    onPreviousTrack = vm.playerController::previousTrackOrVersion,
                                    onNextTrack = vm.playerController::nextTrackOrVersion,
                                    onCycleRepeat = vm::cycleRepeatMode,
                                    onToggleShuffle = vm::toggleShuffle,
                                    onOpenQueue = { showQueueSheet = true },
                                    onStopPlayback = vm.playerController::stop,
                                    onOpenPlayingSong = { playingId ->
                                        if (playingId != song.id) {
                                            navController.navigate("detail/$playingId") {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (isDesktop) {
                    DesktopPlayerBar(
                        playback = playback,
                        player = vm.playerController,
                        onOpenSong = openSong,
                        onOpenQueue = { showQueueSheet = true },
                        onCycleRepeat = vm::cycleRepeatMode,
                        onToggleShuffle = vm::toggleShuffle,
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 80.dp, start = 12.dp, end = 12.dp),
            )
        }
    }
}

/** Right pane of the two-pane layout while no song or playlist is open. */
@Composable
private fun EmptyDetailPane() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Válassz egy nótát a listából",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
