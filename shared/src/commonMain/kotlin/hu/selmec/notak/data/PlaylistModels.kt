package hu.selmec.notak.data

import kotlinx.serialization.Serializable

@Serializable
data class PlaylistEntry(
    val entryId: String,
    val songId: String,
    val recordingIndex: Int = 0,
)

@Serializable
data class UserPlaylist(
    val id: String,
    val name: String,
    val items: List<PlaylistEntry> = emptyList(),
    val createdAtMs: Long = 0L,
)

@Serializable
data class PlaylistsStorage(
    val version: Int = 1,
    val playlists: List<UserPlaylist> = emptyList(),
)
