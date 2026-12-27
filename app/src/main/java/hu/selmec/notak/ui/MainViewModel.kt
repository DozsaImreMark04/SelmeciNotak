package hu.selmec.notak.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.selmec.notak.BuildConfig
import hu.selmec.notak.data.AppUpdater
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.CheckReleaseResult
import hu.selmec.notak.data.InstallLaunchResult
import hu.selmec.notak.data.ReleaseInfo
import hu.selmec.notak.data.SECTION_ORDER
import hu.selmec.notak.data.Song
import hu.selmec.notak.data.normalizeForSearch
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.player.PlaybackUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class SortMode(val label: String) {
    ALPHABETICAL("ABC sorrend"),
    MOST_VERSIONS("Legtöbb felvétel"),
    WITH_SHEETS_FIRST("Kottás elöl"),
}

data class FilterState(
    val query: String = "",
    val selectedCategory: String = CATEGORY_ALL,
    val onlyWithAudio: Boolean = false,
    val onlyWithSheets: Boolean = false,
    val onlyMultiVersion: Boolean = false,
    val sortMode: SortMode = SortMode.ALPHABETICAL,
)

data class SongListUiState(
    val isLoading: Boolean = true,
    val totalSongs: Int = 0,
    val totalRecordings: Int = 0,
    val totalWithSheets: Int = 0,
    val categories: List<String> = emptyList(),
    val filteredSongs: List<Song> = emptyList(),
    val filter: FilterState = FilterState(),
    val favorites: Set<String> = emptySet(),
)

data class UpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val availableRelease: ReleaseInfo? = null,
    val isBannerDismissed: Boolean = false,
    val showDialog: Boolean = false,
    val isChecking: Boolean = false,
    val statusMessage: String? = null,
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val needsInstallPermission: Boolean = false,
    val errorMessage: String? = null,
) {
    val hasUpdate: Boolean get() = availableRelease != null
    val showBanner: Boolean get() = availableRelease != null && !isBannerDismissed
}

const val CATEGORY_ALL = "Összes"
const val CATEGORY_FAVORITES = "Kedvencek"
private const val AUTO_UPDATE_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 óra

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CatalogRepository(application)
    private val updater = AppUpdater(application)
    val playerController = AudioPlayerController(application, viewModelScope)

    private var downloadJob: Job? = null

    private val allSongs = MutableStateFlow<List<Song>>(emptyList())
    private val isLoading = MutableStateFlow(true)
    private val filterState = MutableStateFlow(FilterState())
    private val favorites = MutableStateFlow(repository.getFavorites())

    private val _darkTheme = MutableStateFlow(repository.getDarkThemePreference())
    val darkTheme: StateFlow<Boolean?> = _darkTheme.asStateFlow()

    private val _lyricsFontSize = MutableStateFlow(repository.getLyricsFontSize())
    val lyricsFontSize: StateFlow<Float> = _lyricsFontSize.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(repository.getKeepScreenOn())
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    val listUiState: StateFlow<SongListUiState> = combine(
        allSongs,
        isLoading,
        filterState,
        favorites,
    ) { songs, loading, filter, favs ->
        val presentSections = songs.map { it.section }.toSet()
        val orderedSections = SECTION_ORDER.filter { it in presentSections } +
            (presentSections - SECTION_ORDER.toSet()).sorted()
        val categories = buildList {
            add(CATEGORY_ALL)
            if (favs.isNotEmpty()) add(CATEGORY_FAVORITES)
            addAll(orderedSections)
        }

        val normalizedQuery = normalizeForSearch(filter.query)
        val queryTokens = if (normalizedQuery.isBlank()) emptyList() else normalizedQuery.split(" ")

        val filtered = songs.filter { song ->
            val matchesCategory = when (filter.selectedCategory) {
                CATEGORY_ALL -> true
                CATEGORY_FAVORITES -> song.id in favs
                else -> song.section == filter.selectedCategory
            }
            if (!matchesCategory) return@filter false
            if (filter.onlyWithAudio && !song.hasRecordings) return@filter false
            if (filter.onlyWithSheets && !song.hasSheets) return@filter false
            if (filter.onlyMultiVersion && !song.hasMultipleVersions) return@filter false

            if (queryTokens.isNotEmpty()) {
                val hay = song.search
                queryTokens.all { tok -> hay.contains(tok) }
            } else {
                true
            }
        }

        val sorted = when (filter.sortMode) {
            SortMode.ALPHABETICAL -> filtered
            SortMode.MOST_VERSIONS -> filtered.sortedWith(
                compareByDescending<Song> { it.recordings.size }
                    .thenByDescending { it.sheets.size }
            )
            SortMode.WITH_SHEETS_FIRST -> filtered.sortedWith(
                compareByDescending<Song> { it.hasSheets }
                    .thenByDescending { it.recordings.size }
            )
        }

        SongListUiState(
            isLoading = loading,
            totalSongs = songs.size,
            totalRecordings = songs.sumOf { it.recordings.size },
            totalWithSheets = songs.count { it.hasSheets },
            categories = categories,
            filteredSongs = sorted,
            filter = filter,
            favorites = favs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SongListUiState(),
    )

    init {
        viewModelScope.launch {
            val loaded = repository.loadCatalog()
            allSongs.value = loaded
            isLoading.value = false
        }
        viewModelScope.launch(Dispatchers.IO) {
            updater.cleanupOldApks()
            val now = System.currentTimeMillis()
            val last = repository.getLastUpdateCheckMs()
            if (now - last >= AUTO_UPDATE_INTERVAL_MS) {
                checkForUpdatesInternal(manual = false)
            }
        }
    }

    fun songById(id: String): Song? = allSongs.value.firstOrNull { it.id == id }

    fun setQuery(query: String) {
        filterState.update { it.copy(query = query) }
    }

    fun selectCategory(category: String) {
        filterState.update { it.copy(selectedCategory = category) }
    }

    fun toggleOnlyWithAudio() {
        filterState.update {
            val next = !it.onlyWithAudio
            it.copy(
                onlyWithAudio = next,
                onlyMultiVersion = if (!next) false else it.onlyMultiVersion,
            )
        }
    }

    fun toggleOnlyWithSheets() {
        filterState.update { it.copy(onlyWithSheets = !it.onlyWithSheets) }
    }

    fun toggleOnlyMultiVersion() {
        filterState.update {
            val next = !it.onlyMultiVersion
            it.copy(
                onlyMultiVersion = next,
                onlyWithAudio = if (next) true else it.onlyWithAudio,
            )
        }
    }

    fun cycleSortMode() {
        val values = SortMode.entries
        filterState.update { cur ->
            val next = values[(cur.sortMode.ordinal + 1) % values.size]
            cur.copy(sortMode = next)
        }
    }

    fun toggleFavorite(songId: String) {
        favorites.update { cur ->
            val next = if (songId in cur) cur - songId else cur + songId
            repository.saveFavorites(next)
            next
        }
        // Ha kiürült a Kedvencek kategória és azon álltunk, váltsunk vissza Összesre
        if (favorites.value.isEmpty() && filterState.value.selectedCategory == CATEGORY_FAVORITES) {
            filterState.update { it.copy(selectedCategory = CATEGORY_ALL) }
        }
    }

    fun toggleDarkTheme(currentlyDark: Boolean) {
        val next = !currentlyDark
        _darkTheme.value = next
        repository.saveDarkThemePreference(next)
    }

    fun changeLyricsFontSize(delta: Float) {
        val next = (_lyricsFontSize.value + delta).coerceIn(13f, 28f)
        _lyricsFontSize.value = next
        repository.saveLyricsFontSize(next)
    }

    fun toggleKeepScreenOn() {
        val next = !_keepScreenOn.value
        _keepScreenOn.value = next
        repository.saveKeepScreenOn(next)
    }

    fun playSong(song: Song, recordingIndex: Int = 0) {
        playerController.playSongVersion(song, recordingIndex)
    }

    fun onTopBarUpdateClick() {
        val cur = _updateState.value
        if (cur.availableRelease != null || cur.isDownloading) {
            _updateState.update { it.copy(showDialog = true, errorMessage = null) }
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        viewModelScope.launch {
            checkForUpdatesInternal(manual = manual)
        }
    }

    private suspend fun checkForUpdatesInternal(manual: Boolean) {
        if (_updateState.value.isChecking || _updateState.value.isDownloading) return
        _updateState.update {
            it.copy(
                isChecking = true,
                showDialog = if (manual) true else it.showDialog,
                statusMessage = null,
                errorMessage = null,
            )
        }
        val result = updater.checkLatestRelease()
        val now = System.currentTimeMillis()
        when (result) {
            is CheckReleaseResult.UpdateAvailable -> {
                repository.saveLastUpdateCheckMs(now)
                val rel = result.release
                val cached = updater.cachedApkFile(rel.version)
                val hasCached = cached.exists() && rel.apkSizeBytes > 0L && cached.length() == rel.apkSizeBytes
                val dismissed = !manual && repository.getDismissedUpdateVersion() == rel.version
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        availableRelease = rel,
                        isBannerDismissed = dismissed,
                        downloadedApkPath = if (hasCached) cached.absolutePath else null,
                        needsInstallPermission = false,
                        errorMessage = null,
                    )
                }
            }
            CheckReleaseResult.UpToDate -> {
                repository.saveLastUpdateCheckMs(now)
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        availableRelease = null,
                        statusMessage = if (manual) "A legfrissebb verziót használod (v${it.currentVersion})." else null,
                        errorMessage = null,
                    )
                }
            }
            is CheckReleaseResult.Error -> {
                _updateState.update {
                    it.copy(
                        isChecking = false,
                        errorMessage = if (manual) result.message else null,
                    )
                }
            }
        }
    }

    fun openUpdateDialog() {
        _updateState.update { it.copy(showDialog = true, errorMessage = null) }
    }

    fun closeUpdateDialog() {
        _updateState.update { it.copy(showDialog = false, errorMessage = null) }
    }

    fun dismissUpdateBanner() {
        val ver = _updateState.value.availableRelease?.version
        if (ver != null) {
            repository.saveDismissedUpdateVersion(ver)
        }
        _updateState.update { it.copy(isBannerDismissed = true) }
    }

    fun startUpdateDownloadAndInstall() {
        val release = _updateState.value.availableRelease ?: return
        if (_updateState.value.isDownloading) return

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _updateState.update {
                it.copy(
                    isDownloading = true,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    needsInstallPermission = false,
                    errorMessage = null,
                )
            }
            try {
                val apkFile = updater.downloadApk(release) { done, total ->
                    _updateState.update {
                        it.copy(downloadedBytes = done, totalBytes = total)
                    }
                }
                _updateState.update {
                    it.copy(
                        isDownloading = false,
                        downloadedApkPath = apkFile.absolutePath,
                    )
                }
                launchInstallerFor(apkFile)
            } catch (ce: CancellationException) {
                _updateState.update {
                    it.copy(isDownloading = false, downloadedBytes = 0L)
                }
            } catch (e: Exception) {
                _updateState.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = "Letöltési hiba: ${e.message ?: "ellenőrizd az internetkapcsolatot."}",
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _updateState.update { it.copy(isDownloading = false, downloadedBytes = 0L) }
    }

    fun openInstallPermissionSettings() {
        updater.openInstallPermissionSettings()
    }

    fun launchDownloadedApkInstaller() {
        val path = _updateState.value.downloadedApkPath ?: return
        launchInstallerFor(File(path))
    }

    fun onAppResumed() {
        val cur = _updateState.value
        if (cur.needsInstallPermission && cur.downloadedApkPath != null && updater.canInstallPackages()) {
            launchInstallerFor(File(cur.downloadedApkPath))
        }
    }

    fun openReleaseInBrowser() {
        val url = _updateState.value.availableRelease?.htmlUrl
            ?: "https://github.com/DozsaImreMark04/SelmeciNotak/releases/latest"
        updater.openInBrowser(url)
    }

    private fun launchInstallerFor(apkFile: File) {
        when (updater.launchApkInstaller(apkFile)) {
            InstallLaunchResult.LAUNCHED -> {
                _updateState.update { it.copy(needsInstallPermission = false, errorMessage = null) }
            }
            InstallLaunchResult.NEEDS_PERMISSION -> {
                _updateState.update { it.copy(needsInstallPermission = true, showDialog = true) }
            }
            InstallLaunchResult.MISSING_FILE -> {
                _updateState.update {
                    it.copy(
                        downloadedApkPath = null,
                        needsInstallPermission = false,
                        errorMessage = "A letöltött telepítőfájl nem található, próbáld újra letölteni.",
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        downloadJob?.cancel()
        playerController.release()
    }
}
