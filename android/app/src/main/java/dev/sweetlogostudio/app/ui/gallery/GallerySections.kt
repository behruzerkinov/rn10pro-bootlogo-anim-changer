package dev.sweetlogostudio.app.ui.gallery

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure date ordering and grouping for the gallery, like the iOS Photos library. The viewer pages
 * through the same ordered list the grid shows, section after section.
 */

enum class GallerySort(val label: String) { OldestFirst("Oldest first"), NewestFirst("Newest first") }

/** One run of tiles under a header. */
data class GallerySection(val key: String, val title: String, val items: List<GalleryItem>)

/** Grid items before the first section (header is hosted in top bar). */
internal const val GALLERY_HEADER_ITEMS = 0

private const val BUILT_IN_KEY = "builtin"
private const val UNDATED_KEY = "undated"

private val ThisYear = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val OtherYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

/**
 * Items in grid order. Built-in pictures, then ones without a date, count as the oldest: they lead
 * with [GallerySort.OldestFirst] and trail with [GallerySort.NewestFirst], keeping their own order.
 */
internal fun orderForGallery(items: List<GalleryItem>, sort: GallerySort): List<GalleryItem> {
    val (builtIn, own) = items.partition { it.builtIn }
    val (dated, undated) = own.partition { it.created > 0L }
    val oldest = dated.sortedWith(compareBy<GalleryItem> { it.created }.thenBy { it.id })
    return when (sort) {
        GallerySort.OldestFirst -> builtIn + undated + oldest
        GallerySort.NewestFirst -> oldest.asReversed() + undated + builtIn
    }
}

internal fun sectionTitle(day: LocalDate, today: LocalDate): String = when {
    day == today -> "Today"
    day == today.minusDays(1) -> "Yesterday"
    day.year == today.year -> day.format(ThisYear)
    else -> day.format(OtherYear)
}

/** Splits an [ordered] list (see [orderForGallery]) into runs of one local day in [zone]. */
internal fun gallerySections(ordered: List<GalleryItem>, today: LocalDate, zone: ZoneId): List<GallerySection> {
    val sections = ArrayList<GallerySection>()
    val used = HashMap<String, Int>()
    var start = 0
    fun dayOf(item: GalleryItem): LocalDate = Instant.ofEpochSecond(item.created).atZone(zone).toLocalDate()
    fun bucket(item: GalleryItem): String = when {
        item.builtIn -> BUILT_IN_KEY
        item.created <= 0L -> UNDATED_KEY
        else -> dayOf(item).toString()
    }
    while (start < ordered.size) {
        val name = bucket(ordered[start])
        var end = start + 1
        while (end < ordered.size && bucket(ordered[end]) == name) end++
        val title = when (name) {
            BUILT_IN_KEY -> "Built-in & original"
            UNDATED_KEY -> "No date"
            else -> sectionTitle(dayOf(ordered[start]), today)
        }
        // Lazy keys must stay unique even if a clock change ever splits one day in two.
        val seen = used.merge(name, 1, Int::plus) ?: 1
        sections += GallerySection(if (seen == 1) name else "$name#$seen", title, ordered.subList(start, end))
        start = end
    }
    return sections
}

/**
 * Grid index of viewer page [page], given the tile count of each section in order. Each section
 * puts one header before its tiles, after [leading] items.
 */
internal fun gridIndexOfPage(sectionSizes: List<Int>, page: Int, leading: Int = GALLERY_HEADER_ITEMS): Int {
    var before = 0
    sectionSizes.forEachIndexed { section, size ->
        if (page < before + size) return leading + page + section + 1
        before += size
    }
    return leading + page + sectionSizes.size
}
