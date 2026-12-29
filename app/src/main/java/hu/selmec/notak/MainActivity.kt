package hu.selmec.notak

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import hu.selmec.notak.player.PlaybackService
import hu.selmec.notak.ui.MainViewModel
import hu.selmec.notak.ui.components.AddToPlaylistSheet
import hu.selmec.notak.ui.components.AddToPlaylistTarget
import hu.selmec.notak.ui.components.AppUpdateDialog
import hu.selmec.notak.ui.components.QueueBottomSheet
import hu.selmec.notak.ui.screens.PlaylistDetailScreen
import hu.selmec.notak.ui.screens.SongDetailScreen
import hu.selmec.notak.ui.screens.SongListScreen
import hu.selmec.notak.ui.theme.SelmeciNotakTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private var askedNotificationPermission = false
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    private val _openNowPlayingPending = MutableStateFlow(false)
    private val openNowPlayingPending: StateFlow<Boolean> = _openNowPlayingPending.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge()
        setContent {
            SelmeciNotakApp(
                openNowPlayingPending = openNowPlayingPending,
                onConsumeOpenNowPlaying = { _openNowPlayingPending.value = false },
                onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == PlaybackService.ACTION_OPEN_NOW_PLAYING) {
            _openNowPlayingPending.value = true
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (askedNotificationPermission) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            askedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun SelmeciNotakApp(
    openNowPlayingPending: StateFlow<Boolean>,
    onConsumeOpenNowPlaying: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    vm: MainViewModel = viewModel(),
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

    val view = LocalView.current
    DisposableEffect(view) {
        val activity = view.context as? ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.onAppResumed()
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose {
            activity?.lifecycle?.removeObserver(observer)
        }
    }

    SelmeciNotakTheme(darkThemeOverride = darkPref) {
        val bgColor = MaterialTheme.colorScheme.background
        SystemBarsAppearanceEffect(isDark = isDark, backgroundColor = bgColor)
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
            onLaunchInstaller = vm::launchDownloadedApkInstaller,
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor),
        ) {
            NavHost(
                navController = navController,
                startDestination = "list",
                enterTransition = { fadeIn(animationSpec = tween(160)) },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { fadeOut(animationSpec = tween(140)) },
            ) {
                composable("list") {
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
                        onOpenSong = { songId ->
                            navController.navigate("detail/$songId")
                        },
                        onQuickPlaySong = { song ->
                            vm.playSong(song, 0)
                        },
                        onAddSongToPlaylist = { song ->
                            addToPlaylistTarget = AddToPlaylistTarget(song, 0)
                        },
                        onCreatePlaylist = { name ->
                            val created = vm.createPlaylist(name)
                            if (created != null) {
                                navController.navigate("playlist/${created.id}")
                            }
                        },
                        onOpenPlaylist = { playlistId ->
                            navController.navigate("playlist/$playlistId")
                        },
                        onPlayPlaylist = { playlistId, shuffle ->
                            vm.playPlaylist(playlistId, startIndex = 0, shuffle = shuffle)
                        },
                        onPlayFavorites = vm::playFavorites,
                        onPlayAllAudio = vm::playAllAudioSongs,
                        onOpenQueue = { showQueueSheet = true },
                        onTogglePlayPause = vm.playerController::togglePlayPause,
                        onStopPlayback = vm.playerController::stop,
                    )
                }

                composable(
                    route = "playlist/{playlistId}",
                    arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
                ) { entry ->
                    val playlistId = entry.arguments?.getString("playlistId") ?: return@composable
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
                    val songId = entry.arguments?.getString("songId") ?: return@composable
                    val song = allSongs.firstOrNull { it.id == songId } ?: vm.songById(songId)

                    // A dal részleteinél ébren tartható a képernyő nótázás közben
                    KeepScreenOnEffect(enabled = keepScreenOn)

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

@Composable
private fun SystemBarsAppearanceEffect(isDark: Boolean, backgroundColor: Color) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
        window.decorView.setBackgroundColor(backgroundColor.toArgb())
        WindowInsetsControllerCompat(window, view).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}

@Composable
private fun KeepScreenOnEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val window = (view.context as? ComponentActivity)?.window
        if (enabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
