package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.common.SortKey
import com.mrdineshpathro.fileforge.core.filesystem.FileScanner
import com.mrdineshpathro.fileforge.core.filesystem.FsEntry
import com.mrdineshpathro.fileforge.core.filesystem.SortConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileScannerSortTest {

    private fun e(name: String, isDir: Boolean = false, size: Long = 0, modified: Long = 0) = FsEntry(
        name = name,
        path = "/x/$name",
        isDirectory = isDir,
        sizeBytes = size,
        lastModified = modified,
        hidden = false,
        canRead = true,
        canWrite = true
    )

    private val entries = listOf(
        e("b.txt", size = 10, modified = 300),
        e("a.txt", size = 30, modified = 100),
        e("c.txt", size = 20, modified = 200),
        e("Zfolder", isDir = true),
        e("Afolder", isDir = true)
    )

    @Test
    fun foldersFirstByNameAscending() {
        val result = FileScanner.sort(entries, SortConfig(SortKey.NAME, descending = false, foldersFirst = true))
        assertEquals(listOf("Afolder", "Zfolder", "a.txt", "b.txt", "c.txt"), result.map { it.name })
    }

    @Test
    fun descendingName() {
        val result = FileScanner.sort(entries, SortConfig(SortKey.NAME, descending = true, foldersFirst = true))
        assertEquals(listOf("Zfolder", "Afolder", "c.txt", "b.txt", "a.txt"), result.map { it.name })
    }

    @Test
    fun foldersLastWhenDisabled() {
        val result = FileScanner.sort(entries, SortConfig(SortKey.NAME, descending = false, foldersFirst = false))
        assertEquals("a.txt", result.first().name)
        assertTrue(result.last().isDirectory)
    }

    @Test
    fun sortBySize() {
        val result = FileScanner.sort(entries, SortConfig(SortKey.SIZE, descending = true, foldersFirst = true))
        val files = result.filter { !it.isDirectory }
        assertEquals(listOf("a.txt", "c.txt", "b.txt"), files.map { it.name })
    }

    @Test
    fun sortByModified() {
        val result = FileScanner.sort(entries, SortConfig(SortKey.MODIFIED, descending = false, foldersFirst = true))
        val files = result.filter { !it.isDirectory }
        assertEquals(listOf("a.txt", "c.txt", "b.txt"), files.map { it.name })
    }

    @Test
    fun sortByExtensionFallsBackToName() {
        val mixed = listOf(e("z.log"), e("a.log"), e("m.pdf"))
        val result = FileScanner.sort(mixed, SortConfig(SortKey.EXTENSION, descending = false, foldersFirst = true))
        assertEquals(listOf("a.log", "z.log", "m.pdf"), result.map { it.name })
    }
}
