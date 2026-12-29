package hu.selmec.notak.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.desktop.audio.DesktopPlayerController
import hu.selmec.notak.platform.AppPlatform
import hu.selmec.notak.platform.AssetSource
import hu.selmec.notak.platform.PreferenceStore
import hu.selmec.notak.platform.UpdateInstaller
import hu.selmec.notak.player.AudioPlayerController
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.skia.Image
import java.io.File

internal class DesktopPlatform(version: String, quit: () -> Unit) : AppPlatform {
    private val files = FileAssetSource(assetsDir())

    override val isDesktop = true
    override val assets: AssetSource = files
    override val preferences: PreferenceStore = JsonPreferenceStore(AppDirs.config.resolve("settings.json"))
    override val updateInstaller: UpdateInstaller = DesktopInstaller(version, quit)

    override fun createPlayerController(
        scope: CoroutineScope,
        repository: CatalogRepository,
    ): AudioPlayerController = DesktopPlayerController(scope, repository, files::resolve)

    @Composable
    override fun BoxScope.ListScrollbar(state: LazyListState) {
        val color = MaterialTheme.colorScheme.outline
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(state),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            style = defaultScrollbarStyle().copy(
                unhoverColor = color.copy(alpha = 0.35f),
                hoverColor = color.copy(alpha = 0.8f),
            ),
        )
    }

    private companion object {
        /** Set by the Compose Gradle plugin, both for `run` and in the packaged app. */
        fun assetsDir(): File {
            val resources = checkNotNull(System.getProperty("compose.application.resources.dir")) {
                "Start the app with ./gradlew :desktop:run"
            }
            return File(resources, "assets")
        }
    }
}

private class FileAssetSource(private val root: File) : AssetSource {
    fun resolve(path: String): File = root.resolve(path)
    override fun open(path: String) = resolve(path).inputStream()
    override fun loadBitmap(path: String): ImageBitmap =
        Image.makeFromEncoded(resolve(path).readBytes()).toComposeImageBitmap()
}
