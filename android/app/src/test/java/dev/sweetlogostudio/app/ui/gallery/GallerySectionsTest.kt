package dev.sweetlogostudio.app.ui.gallery

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class GallerySectionsTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 30)

    private fun at(text: String, zone: ZoneId = utc): Long =
        LocalDateTime.parse(text).atZone(zone).toEpochSecond()

    private fun item(id: String, created: Long, builtIn: Boolean = false) = GalleryItem(
        id = id, stamp = id, title = id, subtitle = "", isCurrent = false, deletable = true,
        created = created, builtIn = builtIn,
    )

    private val mixed = listOf(
        item("today", at("2026-11-30T09:00:00")),
        item("orig", at("2026-11-30T08:00:00"), builtIn = true),
        item("undated", 0L),
        item("lastYear", at("2025-11-28T10:00:00")),
        item("pack", 0L, builtIn = true),
        item("yesterday", at("2026-11-29T23:59:59")),
        item("day", at("2026-11-28T00:00:00")),
    )

    @Test fun oldestFirstPutsBuiltInsAndUndatedOnTop() {
        assertEquals(
            listOf("orig", "pack", "undated", "lastYear", "day", "yesterday", "today"),
            orderForGallery(mixed, GallerySort.OldestFirst).map { it.id },
        )
    }

    @Test fun newestFirstPutsThemAtTheBottomInTheirOwnOrder() {
        assertEquals(
            listOf("today", "yesterday", "day", "lastYear", "undated", "orig", "pack"),
            orderForGallery(mixed, GallerySort.NewestFirst).map { it.id },
        )
    }

    @Test fun sectionsAreTitledLikePhotos() {
        val sections = gallerySections(orderForGallery(mixed, GallerySort.OldestFirst), today, utc)
        assertEquals(
            listOf("Built-in & original", "No date", "28 November 2025", "28 November", "Yesterday", "Today"),
            sections.map { it.title },
        )
        assertEquals(listOf(2, 1, 1, 1, 1, 1), sections.map { it.items.size })
        assertEquals(sections.size, sections.map { it.key }.toSet().size)
    }

    @Test fun sectionsKeepTheOrderTheViewerPagesThrough() {
        for (sort in GallerySort.entries) {
            val ordered = orderForGallery(mixed, sort)
            assertEquals(ordered, gallerySections(ordered, today, utc).flatMap { it.items })
        }
    }

    @Test fun oneDayHoldsAllItsItems() {
        val ordered = orderForGallery(
            listOf(item("b", at("2026-11-30T23:00:00")), item("a", at("2026-11-30T00:00:00"))),
            GallerySort.OldestFirst,
        )
        val sections = gallerySections(ordered, today, utc)
        assertEquals(listOf(listOf("a", "b")), sections.map { s -> s.items.map { it.id } })
    }

    @Test fun daysFollowTheDeviceZone() {
        val late = listOf(item("a", at("2026-11-29T20:00:00")))
        assertEquals("Yesterday", gallerySections(late, today, utc).single().title)
        assertEquals("Today", gallerySections(late, today, ZoneOffset.ofHours(5)).single().title)
    }

    @Test fun yesterdayAcrossNewYear() {
        assertEquals("Yesterday", sectionTitle(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 1)))
        assertEquals("30 December 2025", sectionTitle(LocalDate.of(2025, 12, 30), LocalDate.of(2026, 1, 1)))
    }

    @Test fun pagesSkipOverSectionHeaders() {
        // Grid with header in top bar: header, p0, p1, header, p2, header, p3, p4
        val sizes = listOf(2, 1, 2)
        assertEquals(listOf(1, 2, 4, 6, 7), (0..4).map { gridIndexOfPage(sizes, it) })
    }

    @Test fun pageMappingMatchesTheSectionsItCameFrom() {
        val sections = gallerySections(orderForGallery(mixed, GallerySort.NewestFirst), today, utc)
        val grid = buildList {
            sections.forEach { s ->
                add("header")
                s.items.forEach { add(it.id) }
            }
        }
        val pages = sections.flatMap { it.items }
        val sizes = sections.map { it.items.size }
        pages.forEachIndexed { page, item -> assertEquals(item.id, grid[gridIndexOfPage(sizes, page)]) }
    }

    @Test fun emptyLibraryHasNoSections() {
        assertEquals(emptyList<GallerySection>(), gallerySections(emptyList(), today, utc))
    }
}
