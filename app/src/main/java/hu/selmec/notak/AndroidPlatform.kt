package hu.selmec.notak

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.data.InstallLaunchResult
import hu.selmec.notak.platform.AppPlatform
import hu.selmec.notak.platform.AssetSource
import hu.selmec.notak.platform.PreferenceStore
import hu.selmec.notak.platform.UpdateInstaller
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.player.Media3PlayerController
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.io.IOException
import java.io.InputStream

class AndroidPlatform(private val context: Context) : AppPlatform {
    override val isDesktop = false
    override val assets: AssetSource = AndroidAssetSource(context)
    override val preferences: PreferenceStore = SharedPreferenceStore(context)
    override val updateInstaller: UpdateInstaller = ApkInstaller(context)

    override fun createPlayerController(
        scope: CoroutineScope,
        repository: CatalogRepository,
    ): AudioPlayerController = Media3PlayerController(context, scope, repository)
}

/** For components that live outside the activity, like the playback service. */
fun androidCatalogRepository(context: Context) =
    CatalogRepository(SharedPreferenceStore(context), AndroidAssetSource(context))

private class AndroidAssetSource(private val context: Context) : AssetSource {
    override fun open(path: String): InputStream = context.assets.open(path)

    override fun loadBitmap(path: String): ImageBitmap =
        open(path).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            ?: throw IOException("Cannot decode $path")
}

private class SharedPreferenceStore(context: Context) : PreferenceStore {
    // Same file as before the shared module existed, so favorites and playlists survive the update
    private val prefs: SharedPreferences =
        context.getSharedPreferences("selmeci_notak_prefs", Context.MODE_PRIVATE)

    override fun contains(key: String) = prefs.contains(key)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun getStringSet(key: String): Set<String> =
        prefs.getStringSet(key, null)?.toSet() ?: emptySet()

    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun getInt(key: String, default: Int) = prefs.getInt(key, default)
    override fun getLong(key: String, default: Long) = prefs.getLong(key, default)
    override fun getFloat(key: String, default: Float) = prefs.getFloat(key, default)

    override fun put(vararg entries: Pair<String, Any>) {
        val editor = prefs.edit()
        for ((key, value) in entries) {
            when (value) {
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.map { it as String }.toSet())
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                else -> throw IllegalArgumentException("Unsupported preference type for $key")
            }
        }
        editor.apply()
    }
}

private class ApkInstaller(private val context: Context) : UpdateInstaller {
    override val currentVersion: String = BuildConfig.VERSION_NAME
    override val userAgent = "SelmeciNotak-Android/$currentVersion"
    override val updatesDir: File get() = File(context.cacheDir, "updates")
    override val packageSuffix = ".apk"

    override fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    override fun install(packageFile: File): InstallLaunchResult {
        if (!packageFile.exists() || packageFile.length() == 0L) return InstallLaunchResult.MISSING_FILE
        if (!canInstall()) return InstallLaunchResult.NEEDS_PERMISSION

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            packageFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return InstallLaunchResult.LAUNCHED
    }

    override fun openPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    override fun openInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
