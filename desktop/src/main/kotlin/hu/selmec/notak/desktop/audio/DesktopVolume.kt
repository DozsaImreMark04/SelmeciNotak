package hu.selmec.notak.desktop.audio

import hu.selmec.notak.data.CatalogRepository
import hu.selmec.notak.player.VolumeControl
import kotlinx.coroutines.flow.MutableStateFlow

internal class DesktopVolume(
    private val repository: CatalogRepository,
    private val applyGain: (Float) -> Unit,
) : VolumeControl {
    override val level = MutableStateFlow(repository.getVolume())
    override val muted = MutableStateFlow(false)

    init {
        update()
    }

    override fun setLevel(level: Float) {
        this.level.value = level.coerceIn(0f, 1f)
        muted.value = false
        repository.saveVolume(this.level.value)
        update()
    }

    override fun toggleMute() {
        muted.value = !muted.value
        update()
    }

    // Loudness isn't linear to the ear: squaring makes the middle of the slider sound like half
    private fun update() = applyGain(if (muted.value) 0f else level.value * level.value)
}
