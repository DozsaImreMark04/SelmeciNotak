package hu.selmec.notak.data

import kotlinx.serialization.Serializable
import java.text.Normalizer
import kotlin.math.roundToInt

@Serializable
data class CatalogData(
    val version: Int = 1,
    val songs: List<Song> = emptyList(),
)

@Serializable
data class Song(
    val id: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val section: String = "Egyéb",
    val firstLine: String = "",
    val notes: String = "",
    val lyrics: List<LyricsVersion> = emptyList(),
    val sheets: List<SheetMusic> = emptyList(),
    val recordings: List<Recording> = emptyList(),
    val search: String = "",
) {
    val hasLyrics: Boolean get() = lyrics.isNotEmpty()
    val hasSheets: Boolean get() = sheets.isNotEmpty()
    val hasRecordings: Boolean get() = recordings.isNotEmpty()
    val hasMultipleVersions: Boolean get() = recordings.size > 1
}

@Serializable
data class LyricsVersion(
    val source: String,
    val text: String,
) {
    val shortSource: String
        get() = when {
            source.startsWith("Nóták 2023 daloskönyv – ") ->
                "Nóták 2023 – " + source.substringAfter(" – ")
            source.startsWith("Nóták 2023 daloskönyv (") ->
                "Nóták 2023 – " + source.substringAfter("(").removeSuffix(")")
            source.contains("2023") -> "Nóták 2023"
            source.contains("Kollegalitás") && source.contains(" – ") ->
                "Kollegalitás – " + source.substringAfter(" – ")
            source.contains("Kollegalitás") -> "Kollegalitás"
            source.endsWith(" (hangfelvétel alapján)") ->
                source.removeSuffix(" (hangfelvétel alapján)")
            else -> source
        }
}

@Serializable
data class SheetMusic(
    val file: String,
    val source: String,
)

@Serializable
data class Recording(
    val file: String,
    val title: String,
    val album: String,
    val artist: String,
    val duration: Double = 0.0,
) {
    val shortLabel: String
        get() = when {
            artist.contains("GEO") && album.contains("2003") -> "GEO 2003"
            artist.contains("GEO") && album.contains("30") -> "GEO 30 éves"
            artist.contains("GEO") -> "GEO"
            artist.contains("Salgótarján") -> "Salgótarján"
            artist.contains("Tatabánya") -> "Tatabánya"
            artist.contains("Dudujka") -> "Dudujka Rókák"
            artist.contains("Bacsó") -> "Bacsó Adrián"
            artist.contains("Sopron") -> "Sopron"
            artist.contains("Bursch") -> "Bursch"
            artist.contains("Szakestély") -> "Szakestély"
            artist.contains("Közösségi") -> "Közösségi"
            artist.contains("Vasból-vagyon") -> "MIJOG férfikar"
            artist.contains("Szólista és cigányzenekar") -> "Hagyományos"
            artist.contains("Miskolczi Pincék") -> "MPA (Miskolc)"
            artist.contains("Olajbányász") -> "Olajbányász Fúvószenekar"
            artist.contains("Harry Steier") -> "Harry Steier (1929)"
            artist.contains("Cooper Joseph Kendall") -> "Cooper Joseph Kendall"
            artist.contains("Lena Lövdahl") -> "Lena Lövdahl"
            artist == "Ismeretlen" && album.isNotBlank() -> album
            else -> artist
        }

    val durationText: String
        get() = formatDurationSeconds(duration.roundToInt())
}

val SECTION_ORDER = listOf(
    "Himnuszok",
    "Szakestélyek dalai",
    "Szaknóták",
    "További Bursch-nóták",
    "Egyéb nóták",
    "Kollegalitás daljegyzet",
    "Csak felvétel",
)

fun normalizeForSearch(input: String): String {
    val decomposed = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
    val sb = StringBuilder(decomposed.length)
    var lastWasSpace = true
    for (ch in decomposed) {
        if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
        if (ch in 'a'..'z' || ch in '0'..'9') {
            sb.append(ch)
            lastWasSpace = false
        } else if (!lastWasSpace) {
            sb.append(' ')
            lastWasSpace = true
        }
    }
    return sb.toString().trim()
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return formatDurationSeconds(totalSec)
}

fun formatDurationSeconds(totalSec: Int): String {
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%d:%02d".format(mins, secs)
}
