package dev.sweetlogostudio.app.data.audio

import androidx.compose.runtime.Immutable
import java.io.File

/**
 * Filter options for the Sound library header chips.
 */
enum class SoundFilter(val label: String) {
    All("All Sounds"),
    Startup("Startup"),
    Mechanical("Mechanical"),
    Game("Game"),
    Mine("Mine"),
    Active("Active"),
}

/** Which shelf a built-in sound sits on; imports are [Custom]. Keys match `category` in index.json. */
enum class SoundCategory(val key: String, val label: String) {
    Startup("startup", "Startup"),
    Mechanical("mechanical", "Mechanical"),
    Game("game", "Game"),
    Custom("custom", "Custom");

    companion object {
        fun fromKey(key: String?): SoundCategory = entries.firstOrNull { it.key == key } ?: Startup
    }
}

/** The sounds a filter chip shows. */
fun List<SoundItem>.filterBy(filter: SoundFilter): List<SoundItem> = when (filter) {
    SoundFilter.All -> this
    SoundFilter.Startup -> filter { it.isBuiltIn && it.category == SoundCategory.Startup }
    SoundFilter.Mechanical -> filter { it.category == SoundCategory.Mechanical }
    SoundFilter.Game -> filter { it.category == SoundCategory.Game }
    SoundFilter.Mine -> filter { !it.isBuiltIn }
    SoundFilter.Active -> filter { it.isActive }
}

/**
 * Sort options for the Sound library.
 */
enum class SoundSort(val label: String) {
    Newest("Newest first"),
    Title("Title A-Z"),
    Duration("Duration"),
}

/**
 * Supported audio formats for boot audio.
 */
enum class SoundFormat(val extension: String, val mimeType: String, val label: String) {
    Mp3("mp3", "audio/mpeg", "MP3"),
    Wav("wav", "audio/wav", "WAV"),
    M4a("m4a", "audio/mp4", "M4A"),
    Ogg("ogg", "audio/ogg", "OGG");

    companion object {
        fun fromFileName(name: String): SoundFormat {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "mp3" -> Mp3
                "wav" -> Wav
                "m4a", "aac" -> M4a
                "ogg", "oga" -> Ogg
                else -> Mp3
            }
        }

        val supportedMimeTypes = arrayOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/wav",
            "audio/x-wav",
            "audio/wave",
            "audio/mp4",
            "audio/x-m4a",
            "audio/aac",
            "audio/ogg",
            "application/ogg",
            "audio/*",
        )
    }
}

/**
 * Represents a single audio sound track in the library.
 */
@Immutable
data class SoundItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val author: String = "Sweet Studio",
    val format: SoundFormat = SoundFormat.Mp3,
    val durationMs: Long = 0L,
    val fileSize: Long = 0L,
    val isBuiltIn: Boolean = false,
    val isActive: Boolean = false,
    val category: SoundCategory = SoundCategory.Custom,
    val localPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val waveformPeaks: List<Float> = emptyList(),
) {
    val durationFormatted: String get() = formatDuration(durationMs)
    val sizeFormatted: String get() = formatAudioSize(fileSize)

    val file: File? get() = localPath?.let { File(it) }
}

/**
 * Audio playback state emitted by [AudioPlayerController].
 */
@Immutable
data class PlaybackState(
    val currentSound: SoundItem? = null,
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progress: Float = 0f,
    val isLooping: Boolean = false,
    val isLoaded: Boolean = false,
) {
    val positionFormatted: String get() = formatDuration(currentPositionMs)
    val remainingFormatted: String get() {
        val rem = (durationMs - currentPositionMs).coerceAtLeast(0L)
        return "-${formatDuration(rem)}"
    }
}

/**
 * Formats milliseconds as mm:ss (or m:ss if under 10 minutes).
 */
fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

/**
 * Human readable file size formatter.
 */
fun formatAudioSize(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L * 1024L -> "${(bytes / 1024.0).let { "%.1f".format(it) }} KB"
    else -> "${(bytes / (1024.0 * 1024.0)).let { "%.1f".format(it) }} MB"
}
