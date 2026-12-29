package hu.selmec.notak.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.selmec.notak.BuildConfig
import hu.selmec.notak.data.AppUpdater
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.CheckReleaseResult
import hu.selmec.notak.data.InstallLaunchResult
import hu.selmec.notak.data.PlaylistEntry
import hu.selmec.notak.data.ReleaseInfo
import hu.selmec.notak.data.SECTION_ORDER
import hu.selmec.notak.data.Song
import hu.selmec.notak.data.UserPlaylist
import hu.selmec.notak.data.normalizeForSearch
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.player.PlaybackUiState
import hu.selmec.notak.player.QueueTrack
import hu.selmec.notak.player.RepeatMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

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
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val needsInstallPermission: Boolean = false,
    val errorMessage: String? = null,
)

const val CATEGORY_ALL = "Összes"
const val CATEGORY_FAVORITES = "Kedvencek"
private const val UPDATE_SNOOZE_MS = 12L * 60L * 60L * 1000L // 12 óra

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CatalogRepository(application)
    private val updater = AppUpdater(application)
    val playerController = AudioPlayerController(application, viewModelScope, repository)

    private var downloadJob: Job? = null

    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())
    val allSongs: StateFlow<List<Song>> = _allSongs.asStateFlow()

    private val isLoading = MutableStateFlow(true)
    private val filterState = MutableStateFlow(FilterState())
    private val favorites = MutableStateFlow(repository.getFavorites())

    private val _playlists = MutableStateFlow(repository.getPlaylists())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _darkTheme = MutableStateFlow(repository.getDarkThemePreference())
    val darkTheme: StateFlow<Boolean?> = _darkTheme.asStateFlow()

    private val _lyricsFontSize = MutableStateFlow(repository.getLyricsFontSize())
    val lyricsFontSize: StateFlow<Float> = _lyricsFontSize.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(repository.getKeepScreenOn())
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    val listUiState: StateFlow<SongListUiState> = combine(
        _allSongs,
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
            _allSongs.value = loaded
            playerController.updateCatalog(loaded)
            isLoading.value = false
        }
        viewModelScope.launch(Dispatchers.IO) {
            updater.cleanupOldApks()
            checkForUpdatesSilently()
        }
    }

    fun songById(id: String): Song? = _allSongs.value.firstOrNull { it.id == id }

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

    // ---- Lejátszás & Sor & Ismétlés ----

    fun playSong(song: Song, recordingIndex: Int = 0) {
        playerController.playSongVersion(song, recordingIndex)
    }

    fun playNextInQueue(song: Song, recordingIndex: Int = 0) {
        if (!song.hasRecordings) return
        val wasEmpty = playbackState.value.queue.isEmpty()
        playerController.playNext(song, recordingIndex)
        emitMessage(if (wasEmpty) "Lejátszás elindítva" else "Következőnek betéve: ${song.title}")
    }

    fun addToQueue(song: Song, recordingIndex: Int = 0) {
        if (!song.hasRecordings) return
        val wasEmpty = playbackState.value.queue.isEmpty()
        playerController.addToQueue(song, recordingIndex)
        emitMessage(if (wasEmpty) "Lejátszás elindítva" else "Sor végére téve: ${song.title}")
    }

    fun cycleRepeatMode() {
        val mode = playerController.cycleRepeatMode()
        val msg = when (mode) {
            RepeatMode.OFF -> "Ismétlés kikapcsolva"
            RepeatMode.ALL -> "Teljes lista ismétlése"
            RepeatMode.ONE -> "Aktuális dal ismétlése"
        }
        emitMessage(msg)
    }

    fun toggleShuffle() {
        val enabled = playerController.toggleShuffle()
        emitMessage(if (enabled) "Keverés bekapcsolva" else "Keverés kikapcsolva")
    }

    fun playFilteredSongs(shuffle: Boolean = false) {
        val ui = listUiState.value
        val playable = ui.filteredSongs.filter { it.hasRecordings }
        if (playable.isEmpty()) {
            emitMessage("Nincs lejátszható felvétel a szűrt listában.")
            return
        }
        val title = when {
            ui.filter.query.isNotBlank() -> "Keresés: „${ui.filter.query.trim()}”"
            ui.filter.selectedCategory != CATEGORY_ALL -> ui.filter.selectedCategory
            else -> "Daloskönyv"
        }
        val tracks = playable.map { song ->
            QueueTrack(
                queueId = UUID.randomUUID().toString(),
                song = song,
                recordingIndex = 0,
            )
        }
        playerController.playQueue(
            tracks = tracks,
            startIndex = 0,
            queueTitle = title,
            activePlaylistId = null,
            shuffle = shuffle,
        )
    }

    fun playFavorites(shuffle: Boolean = false) {
        val favIds = favorites.value
        val playable = _allSongs.value.filter { it.id in favIds && it.hasRecordings }
        if (playable.isEmpty()) {
            emitMessage("Nincs hanggal rendelkező kedvenc nótád.")
            return
        }
        val tracks = playable.map { song ->
            QueueTrack(UUID.randomUUID().toString(), song, 0)
        }
        playerController.playQueue(
            tracks = tracks,
            startIndex = 0,
            queueTitle = CATEGORY_FAVORITES,
            activePlaylistId = null,
            shuffle = shuffle,
        )
    }

    fun playAllAudioSongs(shuffle: Boolean = false) {
        val playable = _allSongs.value.filter { it.hasRecordings }
        if (playable.isEmpty()) return
        val tracks = playable.map { song ->
            QueueTrack(UUID.randomUUID().toString(), song, 0)
        }
        playerController.playQueue(
            tracks = tracks,
            startIndex = 0,
            queueTitle = "Összes hangos nóta",
            activePlaylistId = null,
            shuffle = shuffle,
        )
    }

    // ---- Lejátszási listák (Playlist CRUD) ----

    fun createPlaylist(
        name: String,
        initialSong: Song? = null,
        initialRecordingIndex: Int = 0,
    ): UserPlaylist? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val initialItems = if (initialSong != null && initialSong.hasRecordings) {
            val safeRec = initialRecordingIndex.coerceIn(0, initialSong.recordings.lastIndex)
            listOf(
                PlaylistEntry(
                    entryId = UUID.randomUUID().toString(),
                    songId = initialSong.id,
                    recordingIndex = safeRec,
                ),
            )
        } else {
            emptyList()
        }
        val created = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            items = initialItems,
            createdAtMs = System.currentTimeMillis(),
        )
        mutatePlaylists { list -> listOf(created) + list }
        emitMessage(
            if (initialSong != null) {
                "„$trimmed” létrehozva és hozzáadva: ${initialSong.title}"
            } else {
                "Lejátszási lista létrehozva: $trimmed"
            },
        )
        return created
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        mutatePlaylists { list ->
            list.map { pl -> if (pl.id == playlistId) pl.copy(name = trimmed) else pl }
        }
        emitMessage("Átnevezve: $trimmed")
    }

    fun deletePlaylist(playlistId: String) {
        val existing = _playlists.value.firstOrNull { it.id == playlistId } ?: return
        mutatePlaylists { list -> list.filterNot { it.id == playlistId } }
        emitMessage("Lista törölve: ${existing.name}")
    }

    fun addSongToPlaylist(playlistId: String, song: Song, recordingIndex: Int = 0) {
        if (!song.hasRecordings) return
        val safeRec = recordingIndex.coerceIn(0, song.recordings.lastIndex)
        val target = _playlists.value.firstOrNull { it.id == playlistId } ?: return
        val entry = PlaylistEntry(
            entryId = UUID.randomUUID().toString(),
            songId = song.id,
            recordingIndex = safeRec,
        )
        mutatePlaylists { list ->
            list.map { pl ->
                if (pl.id == playlistId) pl.copy(items = pl.items + entry) else pl
            }
        }
        emitMessage("Hozzáadva a „${target.name}” listához")
    }

    fun removeEntryFromPlaylist(playlistId: String, entryId: String) {
        mutatePlaylists { list ->
            list.map { pl ->
                if (pl.id == playlistId) {
                    pl.copy(items = pl.items.filterNot { it.entryId == entryId })
                } else {
                    pl
                }
            }
        }
    }

    fun movePlaylistEntry(playlistId: String, fromIndex: Int, toIndex: Int) {
        mutatePlaylists { list ->
            list.map { pl ->
                if (pl.id == playlistId &&
                    fromIndex in pl.items.indices &&
                    toIndex in pl.items.indices &&
                    fromIndex != toIndex
                ) {
                    val mutable = pl.items.toMutableList()
                    val moved = mutable.removeAt(fromIndex)
                    mutable.add(toIndex, moved)
                    pl.copy(items = mutable)
                } else {
                    pl
                }
            }
        }
    }

    fun updatePlaylistEntryVersion(playlistId: String, entryId: String, recordingIndex: Int) {
        mutatePlaylists { list ->
            list.map { pl ->
                if (pl.id == playlistId) {
                    pl.copy(
                        items = pl.items.map { item ->
                            if (item.entryId == entryId) {
                                item.copy(recordingIndex = recordingIndex)
                            } else {
                                item
                            }
                        },
                    )
                } else {
                    pl
                }
            }
        }
    }

    fun saveCurrentQueueAsPlaylist(name: String) {
        val trimmed = name.trim()
        val queue = playbackState.value.queue
        if (trimmed.isEmpty() || queue.isEmpty()) return
        val entries = queue.map { track ->
            PlaylistEntry(
                entryId = UUID.randomUUID().toString(),
                songId = track.song.id,
                recordingIndex = track.recordingIndex,
            )
        }
        val created = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            items = entries,
            createdAtMs = System.currentTimeMillis(),
        )
        mutatePlaylists { list -> listOf(created) + list }
        emitMessage("Lejátszási sor mentve: $trimmed (${entries.size} nóta)")
    }

    fun playPlaylist(
        playlistId: String,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ) {
        val playlist = _playlists.value.firstOrNull { it.id == playlistId } ?: return
        val songsMap = _allSongs.value.associateBy { it.id }
        val tracks = buildList {
            playlist.items.forEach { entry ->
                val song = songsMap[entry.songId] ?: return@forEach
                if (!song.hasRecordings) return@forEach
                val safeRec = entry.recordingIndex.coerceIn(0, song.recordings.lastIndex)
                add(QueueTrack(queueId = entry.entryId, song = song, recordingIndex = safeRec))
            }
        }
        if (tracks.isEmpty()) {
            emitMessage("Ez a lejátszási lista üres.")
            return
        }
        playerController.playQueue(
            tracks = tracks,
            startIndex = startIndex.coerceIn(0, tracks.lastIndex),
            queueTitle = playlist.name,
            activePlaylistId = playlist.id,
            shuffle = shuffle,
        )
    }

    private fun mutatePlaylists(transform: (List<UserPlaylist>) -> List<UserPlaylist>) {
        _playlists.update { cur ->
            val next = transform(cur)
            repository.savePlaylists(next)
            next
        }
    }

    private fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    // ---- Automatikus frissítés ----

    private suspend fun checkForUpdatesSilently() {
        val result = updater.checkLatestRelease()
        if (result !is CheckReleaseResult.UpdateAvailable) return

        val rel = result.release
        val now = System.currentTimeMillis()
        val isSnoozed = repository.getDismissedUpdateVersion() == rel.version &&
            (now - repository.getDismissedUpdateAtMs()) < UPDATE_SNOOZE_MS
        if (isSnoozed) return

        val cached = updater.cachedApkFile(rel.version)
        val hasCached = cached.exists() && rel.apkSizeBytes > 0L && cached.length() == rel.apkSizeBytes
        _updateState.update {
            it.copy(
                availableRelease = rel,
                showDialog = true,
                downloadedApkPath = if (hasCached) cached.absolutePath else null,
                needsInstallPermission = false,
                errorMessage = null,
            )
        }
    }

    fun dismissUpdateDialog() {
        val ver = _updateState.value.availableRelease?.version
        if (ver != null) {
            repository.saveDismissedUpdate(ver, System.currentTimeMillis())
        }
        _updateState.update { it.copy(showDialog = false, errorMessage = null) }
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
