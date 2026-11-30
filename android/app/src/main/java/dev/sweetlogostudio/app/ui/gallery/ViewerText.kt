package dev.sweetlogostudio.app.ui.gallery

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ClockTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val FullDate = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH)

/** A date worth showing: a built-in picture's is only when the app set it up. */
private fun GalleryItem.hasDate(): Boolean = !builtIn && created > 0L

/** The line under the viewer's title: "Today, 14:05", or what the item is when it has no date. */
internal fun viewerDateLine(item: GalleryItem, today: LocalDate, zone: ZoneId): String {
    if (!item.hasDate()) return item.subtitle
    val at = Instant.ofEpochSecond(item.created).atZone(zone)
    val line = "${sectionTitle(at.toLocalDate(), today)}, ${at.format(ClockTime)}"
    return if (item.logo != null && item.isCurrent) "$line · On phone" else line
}

internal fun byteLabel(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${(bytes + 512L) / 1024L} KB"
    else -> "${bytes.coerceAtLeast(0L)} B"
}

/** Label and value rows of the Info sheet. [dimensions] is null until the picture has been read. */
internal fun infoRows(item: GalleryItem, dimensions: Pair<Int, Int>?, zone: ZoneId): List<Pair<String, String>> =
    buildList {
        add("Name" to item.title)
        if (item.hasDate()) add("Added" to Instant.ofEpochSecond(item.created).atZone(zone).format(FullDate))
        add("Dimensions" to (dimensions?.let { "${it.first} × ${it.second}" } ?: "—"))
        item.logo?.let { logo ->
            add("Source" to logo.sourceLabel)
            if (logo.sourceFile.isNotBlank()) add("File" to logo.sourceFile)
        }
        item.anim?.let { anim ->
            add("Source" to anim.sourceFile.ifBlank { "Boot animation" })
            add("Duration" to String.format(Locale.US, "%.1f s", anim.durationSec))
            add("Frame rate" to "${anim.fps} fps")
            add("Frames" to anim.frames.toString())
            add("Size" to byteLabel(anim.size))
        }
    }

private val UnsafeNameChars = Regex("[^\\p{L}\\p{N}._-]+")
private const val MAX_NAME_LENGTH = 60

/** File name of a shared picture; [frame] (0-based) is set for a video frame. */
internal fun shareFileName(title: String, frame: Int?): String {
    val base = title.replace(UnsafeNameChars, "_").trim('_', '.').take(MAX_NAME_LENGTH).ifBlank { "picture" }
    return if (frame == null) "$base.png" else "${base}_frame_${frame + 1}.png"
}
