package hu.selmec.notak.desktop

import hu.selmec.notak.data.InstallLaunchResult
import hu.selmec.notak.platform.UpdateInstaller
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Linux: overwrites the running AppImage with the new one and restarts it.
 * Windows: starts the downloaded setup .exe and quits, so it can replace our files.
 */
internal class DesktopInstaller(
    override val currentVersion: String,
    private val quit: () -> Unit,
    private val appImage: File? = System.getenv("APPIMAGE")?.let(::File),
    private val windows: Boolean = isWindows,
    private val launch: (List<String>) -> Unit = { ProcessBuilder(it).inheritIO().start() },
) : UpdateInstaller {
    override val userAgent = "SelmeciNotak-Desktop/$currentVersion"
    override val updatesDir: File = AppDirs.cache.resolve("updates")

    /** Null when started from Gradle or an unpacked folder: there is nothing to replace then. */
    override val packageSuffix: String? = when {
        windows && System.getProperty("jpackage.app-path") != null -> ".exe"
        !windows && appImage != null -> ".AppImage"
        else -> null
    }

    override fun canInstall() = true

    override fun install(packageFile: File): InstallLaunchResult {
        if (!packageFile.exists() || packageFile.length() == 0L) return InstallLaunchResult.MISSING_FILE
        return runCatching {
            if (windows) {
                launch(listOf(packageFile.absolutePath))
            } else {
                val target = checkNotNull(appImage)
                replaceAppImage(packageFile, target)
                launch(listOf(target.absolutePath))
            }
            quit()
            InstallLaunchResult.LAUNCHED
        }.getOrDefault(InstallLaunchResult.FAILED)
    }

    private fun replaceAppImage(source: File, target: File) {
        // The rename is atomic only within one file system, so copy next to the target first.
        // The running app keeps using the old file until it exits.
        val staged = File(target.path + ".new")
        try {
            Files.copy(source.toPath(), staged.toPath(), StandardCopyOption.REPLACE_EXISTING)
            check(staged.setExecutable(true)) { "Cannot make $staged executable" }
            Files.move(staged.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            staged.delete()
        }
    }

    /** Android-only concept: desktop systems have no such switch. */
    override fun openPermissionSettings() = Unit

    override fun openInBrowser(url: String) {
        val opened = runCatching { Desktop.getDesktop().browse(URI(url)) }.isSuccess
        // AWT can't open links on every Linux desktop
        if (!opened && !windows) runCatching { launch(listOf("xdg-open", url)) }
    }
}
