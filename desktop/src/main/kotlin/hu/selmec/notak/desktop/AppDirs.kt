package hu.selmec.notak.desktop

import java.io.File

internal val isWindows = System.getProperty("os.name").startsWith("Windows")

/** Per-user folders, following the platform's conventions. */
internal object AppDirs {
    private val home = File(System.getProperty("user.home"))

    val config: File =
        if (isWindows) envDir("APPDATA", "AppData/Roaming").resolve("SelmeciNotak")
        else envDir("XDG_CONFIG_HOME", ".config").resolve("selmeci-notak")

    val cache: File =
        if (isWindows) envDir("LOCALAPPDATA", "AppData/Local").resolve("SelmeciNotak/cache")
        else envDir("XDG_CACHE_HOME", ".cache").resolve("selmeci-notak")

    private fun envDir(variable: String, fallback: String): File =
        System.getenv(variable)?.takeIf { it.isNotBlank() }?.let(::File) ?: home.resolve(fallback)
}
