package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.filesystem.FileCategory
import com.mrdineshpathro.fileforge.core.filesystem.FsEntry
import com.mrdineshpathro.fileforge.core.search.SearchFilters
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFiltersTest {

    private fun entry(
        name: String,
        isDir: Boolean = false,
        size: Long = 1000,
        modified: Long = 1_700_000_000_000,
        hidden: Boolean = false
    ) = FsEntry(
        name = name,
        path = "/storage/emulated/0/$name",
        isDirectory = isDir,
        sizeBytes = size,
        lastModified = modified,
        hidden = hidden,
        canRead = true,
        canWrite = true
    )

    @Test
    fun plainNameMatchingIsCaseInsensitiveByDefault() {
        val filters = SearchFilters(query = "Report")
        assertTrue(filters.matches(entry("annual report.pdf"), null))
        assertFalse(filters.matches(entry("notes.txt"), null))
    }

    @Test
    fun caseSensitiveMatching() {
        val filters = SearchFilters(query = "Report", caseSensitive = true)
        assertTrue(filters.matches(entry("Report.pdf"), null))
        assertFalse(filters.matches(entry("report.pdf"), null))
    }

    @Test
    fun extensionFilter() {
        val filters = SearchFilters(extension = "pdf")
        assertTrue(filters.matches(entry("doc.pdf"), null))
        assertFalse(filters.matches(entry("doc.txt"), null))
        assertFalse(filters.matches(entry("folder", isDir = true), null))
        // Leading dot tolerated
        assertTrue(SearchFilters(extension = ".pdf").matches(entry("doc.pdf"), null))
    }

    @Test
    fun categoryFilter() {
        val filters = SearchFilters(category = FileCategory.IMAGE)
        assertTrue(filters.matches(entry("photo.jpg"), null))
        assertFalse(filters.matches(entry("song.mp3"), null))
    }

    @Test
    fun sizeRangeFilter() {
        val filters = SearchFilters(minBytes = 1000, maxBytes = 5000)
        assertTrue(filters.matches(entry("a", size = 2000), null))
        assertFalse(filters.matches(entry("b", size = 999), null))
        assertFalse(filters.matches(entry("c", size = 5001), null))
        // Directories are not size-filtered
        assertTrue(filters.matches(entry("d", isDir = true, size = 0), null))
    }

    @Test
    fun dateRangeFilter() {
        val filters = SearchFilters(modifiedAfter = 1_600_000_000_000, modifiedBefore = 1_800_000_000_000)
        assertTrue(filters.matches(entry("in-range", modified = 1_700_000_000_000), null))
        assertFalse(filters.matches(entry("old", modified = 1_500_000_000_000), null))
        assertFalse(filters.matches(entry("new", modified = 1_900_000_000_000), null))
    }

    @Test
    fun hiddenFilesExcludedUnlessEnabled() {
        val hidden = entry(".secret", hidden = true)
        assertFalse(SearchFilters().matches(hidden, null))
        assertTrue(SearchFilters(includeHidden = true).matches(hidden, null))
    }

    @Test
    fun regexMatching() {
        val filters = SearchFilters(query = "^IMG_\\d+$", useRegex = true)
        val regex = filters.compiledRegex()
        assertNotNull(regex)
        assertTrue(filters.matches(entry("IMG_0042"), regex))
        assertFalse(filters.matches(entry("video_0042"), regex))
    }

    @Test
    fun invalidRegexYieldsNull() {
        val filters = SearchFilters(query = "([unclosed", useRegex = true)
        assertNull(filters.compiledRegex())
    }

    @Test
    fun foldersOnlyFilter() {
        val filters = SearchFilters(foldersOnly = true)
        assertTrue(filters.matches(entry("Documents", isDir = true), null))
        assertFalse(filters.matches(entry("file.txt"), null))
    }
}
