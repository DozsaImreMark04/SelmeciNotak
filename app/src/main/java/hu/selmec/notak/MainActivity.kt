package hu.selmec.notak

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import hu.selmec.notak.ui.MainViewModel
import hu.selmec.notak.ui.components.AppUpdateDialog
import hu.selmec.notak.ui.screens.SongDetailScreen
import hu.selmec.notak.ui.screens.SongListScreen
import hu.selmec.notak.ui.theme.SelmeciNotakTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SelmeciNotakApp()
        }
    }
}

@Composable
private fun SelmeciNotakApp(vm: MainViewModel = viewModel()) {
    val darkPref by vm.darkTheme.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val isDark = darkPref ?: systemDark

    val listState by vm.listUiState.collectAsState()
    val playback by vm.playbackState.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val lyricsFontSize by vm.lyricsFontSize.collectAsState()
    val keepScreenOn by vm.keepScreenOn.collectAsState()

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
        SystemBarsAppearanceEffect(isDark = isDark)
        val navController = rememberNavController()

        AppUpdateDialog(
            state = updateState,
            onDismiss = vm::closeUpdateDialog,
            onRetryCheck = { vm.checkForUpdates(manual = true) },
            onStartDownload = vm::startUpdateDownloadAndInstall,
            onCancelDownload = vm::cancelUpdateDownload,
            onOpenPermissionSettings = vm::openInstallPermissionSettings,
            onLaunchInstaller = vm::launchDownloadedApkInstaller,
            onOpenInBrowser = vm::openReleaseInBrowser,
        )

        NavHost(
            navController = navController,
            startDestination = "list",
        ) {
            composable("list") {
                SongListScreen(
                    uiState = listState,
                    playback = playback,
                    updateState = updateState,
                    isDarkTheme = isDark,
                    onQueryChange = vm::setQuery,
                    onSelectCategory = vm::selectCategory,
                    onToggleAudioFilter = vm::toggleOnlyWithAudio,
                    onToggleSheetFilter = vm::toggleOnlyWithSheets,
                    onToggleMultiVersionFilter = vm::toggleOnlyMultiVersion,
                    onCycleSort = vm::cycleSortMode,
                    onToggleDarkTheme = { vm.toggleDarkTheme(isDark) },
                    onCheckOrOpenUpdate = vm::onTopBarUpdateClick,
                    onDismissUpdateBanner = vm::dismissUpdateBanner,
                    onToggleFavorite = vm::toggleFavorite,
                    onOpenSong = { songId ->
                        navController.navigate("detail/$songId")
                    },
                    onQuickPlaySong = { song ->
                        vm.playSong(song, 0)
                    },
                    onTogglePlayPause = vm.playerController::togglePlayPause,
                    onStopPlayback = vm.playerController::stop,
                )
            }

            composable(
                route = "detail/{songId}",
                arguments = listOf(navArgument("songId") { type = NavType.StringType }),
            ) { entry ->
                val songId = entry.arguments?.getString("songId") ?: return@composable
                val song = vm.songById(songId)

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
                        onTogglePlayPause = vm.playerController::togglePlayPause,
                        onSeekTo = vm.playerController::seekTo,
                        onSeekBy = vm.playerController::seekBy,
                        onPreviousVersion = vm.playerController::previousVersion,
                        onNextVersion = vm.playerController::nextVersion,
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
}

@Composable
private fun SystemBarsAppearanceEffect(isDark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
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
