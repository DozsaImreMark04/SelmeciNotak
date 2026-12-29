package hu.selmec.notak.player

import hu.selmec.notak.data.Recording
import hu.selmec.notak.data.Song

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class QueueTrack(
    val queueId: String,
    val song: Song,
    val recordingIndex: Int,
) {
    val recording: Recording?
        get() = song.recordings.getOrNull(recordingIndex)
}

data class PlaybackUiState(
    val song: Song? = null,
    val recordingIndex: Int = 0,
    val queue: List<QueueTrack> = emptyList(),
    val currentQueueIndex: Int = -1,
    val queueTitle: String? = null,
    val activePlaylistId: String? = null,
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val canSkipNext: Boolean = false,
    val errorMessage: String? = null,
) {
    val currentRecording: Recording?
        get() = song?.recordings?.getOrNull(recordingIndex)

    val isQueueMode: Boolean
        get() = queue.size > 1

    val hasPreviousVersion: Boolean
        get() = song != null && recordingIndex > 0

    val hasNextVersion: Boolean
        get() = song != null && recordingIndex < song.recordings.lastIndex
}

/** Next state of the repeat button. A single song has no list to repeat, so ALL is skipped there. */
fun RepeatMode.next(isQueue: Boolean): RepeatMode = when (this) {
    RepeatMode.OFF -> if (isQueue) RepeatMode.ALL else RepeatMode.ONE
    RepeatMode.ALL -> if (isQueue) RepeatMode.ONE else RepeatMode.OFF
    RepeatMode.ONE -> RepeatMode.OFF
}

// The stored numbers match the Media3 Player.REPEAT_MODE_* constants.
fun Int.toRepeatMode(): RepeatMode = when (this) {
    1 -> RepeatMode.ONE
    2 -> RepeatMode.ALL
    else -> RepeatMode.OFF
}

fun RepeatMode.toStoredInt(): Int = when (this) {
    RepeatMode.OFF -> 0
    RepeatMode.ONE -> 1
    RepeatMode.ALL -> 2
}
