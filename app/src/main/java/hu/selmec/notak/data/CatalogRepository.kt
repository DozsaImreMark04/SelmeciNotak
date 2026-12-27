package hu.selmec.notak.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class CatalogRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val prefs = context.getSharedPreferences("selmeci_notak_prefs", Context.MODE_PRIVATE)

    suspend fun loadCatalog(): List<Song> = withContext(Dispatchers.IO) {
        context.assets.open("catalog.json").bufferedReader(Charsets.UTF_8).use { reader ->
            json.decodeFromString<CatalogData>(reader.readText()).songs
        }
    }

    fun getFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun saveFavorites(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, ids).apply()
    }

    fun getDarkThemePreference(): Boolean? =
        if (prefs.contains(KEY_DARK_THEME)) prefs.getBoolean(KEY_DARK_THEME, false) else null

    fun saveDarkThemePreference(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    fun getLyricsFontSize(): Float = prefs.getFloat(KEY_FONT_SIZE, 17f)

    fun saveLyricsFontSize(sizeSp: Float) {
        prefs.edit().putFloat(KEY_FONT_SIZE, sizeSp).apply()
    }

    fun getKeepScreenOn(): Boolean = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)

    fun saveKeepScreenOn(keepOn: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, keepOn).apply()
    }

    fun getLastUpdateCheckMs(): Long = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)

    fun saveLastUpdateCheckMs(tsMs: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, tsMs).apply()
    }

    fun getDismissedUpdateVersion(): String? = prefs.getString(KEY_DISMISSED_UPDATE_VERSION, null)

    fun saveDismissedUpdateVersion(version: String) {
        prefs.edit().putString(KEY_DISMISSED_UPDATE_VERSION, version).apply()
    }

    companion object {
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_FONT_SIZE = "lyrics_font_size"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_DISMISSED_UPDATE_VERSION = "dismissed_update_version"
    }
}
