package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.filesystem.FileCategory
import com.mrdineshpathro.fileforge.core.search.SearchFilters
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchFiltersCodecTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun roundTripPreservesEveryField() {
        val original = SearchFilters(
            query = "report",
            useRegex = true,
            caseSensitive = true,
            extension = "pdf",
            category = FileCategory.DOCUMENT,
            minBytes = 1024L,
            maxBytes = 4096L,
            modifiedAfter = 1_700_000_000_000L,
            modifiedBefore = 1_800_000_000_000L,
            includeHidden = true,
            contentQuery = "invoice",
            foldersOnly = true,
            excludedDirs = listOf("/sdcard/Android", "/sdcard/Download/tmp")
        )
        val decoded = json.decodeFromString<SearchFilters>(json.encodeToString(original))
        assertEquals(original, decoded)
    }

    @Test
    fun defaultsDecodeFromEmptyObject() {
        val decoded = json.decodeFromString<SearchFilters>("{}")
        assertEquals(SearchFilters(), decoded)
    }
}
