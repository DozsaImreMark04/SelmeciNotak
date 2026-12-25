package hu.selmec.notak.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.SECTION_ORDER
import hu.selmec.notak.data.Song
import hu.selmec.notak.data.normalizeForSearch
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.player.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

const val CATEGORY_ALL = "Összes"
const val CATEGORY_FAVORITES = "Kedvencek"

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CatalogRepository(application)
    val playerController = AudioPlayerController(application, viewModelScope)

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

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }
}
