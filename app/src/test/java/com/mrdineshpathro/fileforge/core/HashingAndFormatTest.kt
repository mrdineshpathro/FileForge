package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.filesystem.FileSizeFormatter
import com.mrdineshpathro.fileforge.core.filesystem.Hashing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HashingAndFormatTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun sha256HexKnownVector() {
        // NIST vector: SHA-256("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256Hex("abc".toByteArray())
        )
    }

    @Test
    fun sha256OfFileMatchesBytes() {
        val file: File = tmp.newFile("data.bin")
        file.writeBytes("abc".toByteArray())
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256(file)
        )
    }

    @Test
    fun sha256OfEmptyFile() {
        val file: File = tmp.newFile("empty.bin")
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashing.sha256(file)
        )
    }

    @Test
    fun sizeFormatting() {
        assertEquals("0 B", FileSizeFormatter.format(0))
        assertEquals("999 B", FileSizeFormatter.format(999))
        assertEquals("1 KB", FileSizeFormatter.format(1000))
        assertEquals("1.5 KB", FileSizeFormatter.format(1500))
        assertEquals("2.35 MB", FileSizeFormatter.format((2.35 * 1000 * 1000).toLong()))
        assertEquals("1.5 GB", FileSizeFormatter.format((1.5 * 1000 * 1000 * 1000).toLong()))
    }

    @Test
    fun durationFormatting() {
        assertEquals("—", FileSizeFormatter.formatDuration(0))
        assertEquals("1:05", FileSizeFormatter.formatDuration(65_000))
        assertEquals("1:01:01", FileSizeFormatter.formatDuration(3_661_000))
    }

    @Test
    fun relativeDates() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", FileSizeFormatter.formatRelative(now - 10_000, now))
        assertEquals("5 min ago", FileSizeFormatter.formatRelative(now - 5 * 60_000, now))
        assertEquals("3 h ago", FileSizeFormatter.formatRelative(now - 3 * 3_600_000, now))
        assertEquals("2 d ago", FileSizeFormatter.formatRelative(now - 2 * 86_400_000, now))
    }

    @Test
    fun futureTimestampDoesNotCrash() {
        assertTrue(FileSizeFormatter.formatDate(0) == "—")
        assertTrue(FileSizeFormatter.formatRelative(0) == "—")
    }
}
