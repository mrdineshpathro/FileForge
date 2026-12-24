package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.common.Names
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NamesTest {

    @Test
    fun validNamesAccepted() {
        assertTrue(Names.isValid("report.pdf"))
        assertTrue(Names.isValid("My Folder 2"))
        assertTrue(Names.isValid("no-extension"))
        assertTrue(Names.isValid("with.dots.in.name.txt"))
    }

    @Test
    fun invalidNamesRejected() {
        assertFalse(Names.isValid(""))
        assertFalse(Names.isValid("   "))
        assertFalse(Names.isValid("."))
        assertFalse(Names.isValid(".."))
        assertFalse(Names.isValid("a/b"))
        assertFalse(Names.isValid(" leading"))
        assertFalse(Names.isValid("trailing "))
        assertFalse(Names.isValid("CON"))
        assertFalse(Names.isValid("nul.txt"))
        assertFalse(Names.isValid("x".repeat(300)))
        assertFalse(Names.isValid("bad\u0000name"))
    }

    @Test
    fun uniqueNameReturnsOriginalWhenFree() {
        assertEquals("file.txt", Names.uniqueName("file.txt") { false })
    }

    @Test
    fun uniqueNameAppendsCounter() {
        val existing = setOf("file.txt", "file (1).txt")
        assertEquals("file (2).txt", Names.uniqueName("file.txt") { it in existing })
    }

    @Test
    fun uniqueNameHandlesExtensionlessNames() {
        val existing = setOf("folder")
        assertEquals("folder (1)", Names.uniqueName("folder") { it in existing })
    }

    @Test
    fun uniqueNameHandlesHiddenFiles() {
        val existing = setOf(".nomedia")
        assertEquals(".nomedia (1)", Names.uniqueName(".nomedia") { it in existing })
    }
}
