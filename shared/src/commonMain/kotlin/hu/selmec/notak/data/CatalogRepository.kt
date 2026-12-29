package hu.selmec.notak.data

import hu.selmec.notak.platform.AssetSource
import hu.selmec.notak.platform.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class CatalogRepository(
    private val prefs: PreferenceStore,
    private val assets: AssetSource,
) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun loadCatalog(): List<Song> = withContext(Dispatchers.IO) {
        assets.open("catalog.json").bufferedReader(Charsets.UTF_8).use { reader ->
            json.decodeFromString<CatalogData>(reader.readText()).songs
        }
    }

    fun getFavorites(): Set<String> = prefs.getStringSet(KEY_FAVORITES)

    fun saveFavorites(ids: Set<String>) {
        prefs.put(KEY_FAVORITES to ids)
    }

    fun getDarkThemePreference(): Boolean? =
        if (prefs.contains(KEY_DARK_THEME)) prefs.getBoolean(KEY_DARK_THEME, false) else null

    fun saveDarkThemePreference(dark: Boolean) {
        prefs.put(KEY_DARK_THEME to dark)
    }

    fun getLyricsFontSize(): Float = prefs.getFloat(KEY_FONT_SIZE, 17f)

    fun saveLyricsFontSize(sizeSp: Float) {
        prefs.put(KEY_FONT_SIZE to sizeSp)
    }

    fun getKeepScreenOn(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)

    fun saveKeepScreenOn(keepOn: Boolean) {
        prefs.put(KEY_KEEP_SCREEN_ON to keepOn)
    }

    fun getDismissedUpdateVersion(): String? = prefs.getString(KEY_DISMISSED_UPDATE_VERSION)

    fun getDismissedUpdateAtMs(): Long = prefs.getLong(KEY_DISMISSED_UPDATE_AT_MS, 0L)

    fun saveDismissedUpdate(version: String, tsMs: Long) {
        prefs.put(KEY_DISMISSED_UPDATE_VERSION to version, KEY_DISMISSED_UPDATE_AT_MS to tsMs)
    }

    fun getPlaylists(): List<UserPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS_JSON) ?: return emptyList()
        return runCatching {
            json.decodeFromString<PlaylistsStorage>(raw).playlists
        }.getOrDefault(emptyList())
    }

    fun savePlaylists(playlists: List<UserPlaylist>) {
        val encoded = json.encodeToString(
            PlaylistsStorage.serializer(),
            PlaylistsStorage(version = 1, playlists = playlists),
        )
        prefs.put(KEY_PLAYLISTS_JSON to encoded)
    }

    fun getRepeatMode(): Int = prefs.getInt(KEY_REPEAT_MODE, 0)

    fun saveRepeatMode(mode: Int) {
        prefs.put(KEY_REPEAT_MODE to mode)
    }

    fun getVolume(): Float = prefs.getFloat(KEY_VOLUME, 1f).coerceIn(0f, 1f)

    fun saveVolume(level: Float) {
        prefs.put(KEY_VOLUME to level)
    }

    fun getShuffleEnabled(): Boolean = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)

    fun saveShuffleEnabled(enabled: Boolean) {
        prefs.put(KEY_SHUFFLE_ENABLED to enabled)
    }

    companion object {
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_FONT_SIZE = "lyrics_font_size"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_DISMISSED_UPDATE_VERSION = "dismissed_update_version"
        private const val KEY_DISMISSED_UPDATE_AT_MS = "dismissed_update_at_ms"
        private const val KEY_PLAYLISTS_JSON = "user_playlists_json"
        private const val KEY_REPEAT_MODE = "repeat_mode"
        private const val KEY_VOLUME = "volume"
        private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    }
}
