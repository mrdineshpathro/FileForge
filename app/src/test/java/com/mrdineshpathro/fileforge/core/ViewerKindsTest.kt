package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.filesystem.ViewerKinds
import com.mrdineshpathro.fileforge.core.filesystem.ViewerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerKindsTest {

    @Test
    fun imagesRouteToImageViewer() {
        assertEquals(ViewerKind.IMAGE, ViewerKinds.of("photo.JPG"))
        assertEquals(ViewerKind.IMAGE, ViewerKinds.of("anim.webp"))
        assertEquals(ViewerKind.IMAGE, ViewerKinds.of("icon.svg"))
    }

    @Test
    fun textFilesRouteToEditor() {
        assertEquals(ViewerKind.TEXT, ViewerKinds.of("notes.txt"))
        assertEquals(ViewerKind.TEXT, ViewerKinds.of("Main.kt"))
        assertEquals(ViewerKind.TEXT, ViewerKinds.of("script.py"))
        assertEquals(ViewerKind.TEXT, ViewerKinds.of("data.JSON"))
    }

    @Test
    fun mediaRoutesToPlayer() {
        assertEquals(ViewerKind.MEDIA, ViewerKinds.of("clip.mp4"))
        assertEquals(ViewerKind.MEDIA, ViewerKinds.of("song.FLAC"))
        assertEquals(ViewerKind.MEDIA, ViewerKinds.of("podcast.opus"))
    }

    @Test
    fun pdfRoutesToPdfViewer() {
        assertEquals(ViewerKind.PDF, ViewerKinds.of("manual.pdf"))
    }

    @Test
    fun unknownAndExtensionlessGoExternal() {
        assertNull(ViewerKinds.of("archive.7z"))
        assertNull(ViewerKinds.of("binary.exe"))
        assertNull(ViewerKinds.of("README"))
        assertNull(ViewerKinds.of("noextension"))
    }

    @Test
    fun dottedNamesWithoutExtensionAreExternal() {
        // ".gitignore" -> substringAfterLast('.') == ".gitignore" itself
        assertNull(ViewerKinds.of(".gitignore"))
    }

    @Test
    fun isTextFileMatchesEditorRouting() {
        assertTrue(ViewerKinds.isTextFile("a.md"))
        assertTrue(!ViewerKinds.isTextFile("a.png"))
    }
}
