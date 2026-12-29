package hu.selmec.notak.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import hu.selmec.notak.player.AudioPlayerController
import hu.selmec.notak.ui.MainViewModel
import hu.selmec.notak.ui.SelmeciNotakApp
import org.jetbrains.skia.Image
import java.awt.Dimension

private const val SEEK_STEP_MS = 10_000L

fun main() = application {
    val vm = remember {
        val version = System.getProperty("selmec.version") ?: "0.0.0"
        MainViewModel(DesktopPlatform(version, ::exitApplication))
    }
    val searchFocus = remember { FocusRequester() }
    val icon = remember {
        val bytes = checkNotNull(object {}.javaClass.getResourceAsStream("/icon.png")).use { it.readBytes() }
        BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Selmeci Nóták",
        icon = icon,
        state = rememberWindowState(
            size = DpSize(1280.dp, 820.dp),
            position = WindowPosition(Alignment.Center),
        ),
        onKeyEvent = { event -> handleShortcut(event, vm.playerController, searchFocus) },
    ) {
        remember { window.minimumSize = Dimension(420, 560) }
        SelmeciNotakApp(
            platform = vm.platform,
            vm = vm,
            searchFocusRequester = searchFocus,
        )
    }
}

/** Only sees the events nobody handled, so typing a space in the search field stays a space. */
private fun handleShortcut(
    event: KeyEvent,
    player: AudioPlayerController,
    searchFocus: FocusRequester,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    when {
        event.isCtrlPressed && event.key == Key.F -> runCatching { searchFocus.requestFocus() }
        event.isCtrlPressed && event.key == Key.DirectionLeft -> player.previousTrackOrVersion()
        event.isCtrlPressed && event.key == Key.DirectionRight -> player.nextTrackOrVersion()
        event.key == Key.DirectionLeft -> player.seekBy(-SEEK_STEP_MS)
        event.key == Key.DirectionRight -> player.seekBy(SEEK_STEP_MS)
        event.key == Key.Spacebar || event.key == Key.MediaPlayPause -> player.togglePlayPause()
        else -> return false
    }
    return true
}
