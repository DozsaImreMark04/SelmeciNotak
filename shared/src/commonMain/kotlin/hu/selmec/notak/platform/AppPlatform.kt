package hu.selmec.notak.platform

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.InstallLaunchResult
import hu.selmec.notak.player.AudioPlayerController
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.io.InputStream

/** Everything the shared code needs from the host (Android app or desktop app). */
interface AppPlatform {
    val isDesktop: Boolean
    val assets: AssetSource
    val preferences: PreferenceStore
    val updateInstaller: UpdateInstaller

    fun createPlayerController(
        scope: CoroutineScope,
        repository: CatalogRepository,
    ): AudioPlayerController

    /** Mouse users need a visible scrollbar, touch users don't. */
    @Composable
    fun BoxScope.ListScrollbar(state: LazyListState) = Unit
}

/** Read-only access to the bundled `assets/` directory. */
interface AssetSource {
    fun open(path: String): InputStream
    fun loadBitmap(path: String): ImageBitmap
}

interface PreferenceStore {
    fun contains(key: String): Boolean
    fun getString(key: String): String?
    fun getStringSet(key: String): Set<String>
    fun getBoolean(key: String, default: Boolean): Boolean
    fun getInt(key: String, default: Int): Int
    fun getLong(key: String, default: Long): Long
    fun getFloat(key: String, default: Float): Float

    /** Supported value types: String, Set<String>, Boolean, Int, Long, Float. */
    fun put(vararg entries: Pair<String, Any>)
}

/** The platform-specific half of the updater: which release file is ours and how to install it. */
interface UpdateInstaller {
    val currentVersion: String
    val userAgent: String
    val updatesDir: File

    /** Suffix of our file in the GitHub release, or null if this build can't update itself. */
    val packageSuffix: String?

    fun canInstall(): Boolean
    fun install(packageFile: File): InstallLaunchResult
    fun openPermissionSettings()
    fun openInBrowser(url: String)
}

val LocalAppPlatform = staticCompositionLocalOf<AppPlatform> {
    error("LocalAppPlatform is not provided")
}
