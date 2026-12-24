package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.common.ConflictPolicy
import com.mrdineshpathro.fileforge.core.common.Names
import com.mrdineshpathro.fileforge.core.filesystem.FileTree
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrashAndPolicyTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun conflictPolicyEnumCoversAllSpecifiedModes() {
        val names = ConflictPolicy.entries.map { it.name }.toSet()
        assertTrue(names.containsAll(setOf("ASK", "REPLACE", "SKIP", "KEEP_BOTH")))
        assertTrue(ConflictPolicy.entries.size == 4)
    }

    @Test
    fun isInsideDetectsNesting() {
        val parent = File("/storage/emulated/0/Download")
        val child = File("/storage/emulated/0/Download/report.pdf")
        val sibling = File("/storage/emulated/0/DCIM")
        val self = File("/storage/emulated/0/Download")
        assertTrue(FileTree.isInside(child, parent))
        assertTrue(FileTree.isInside(self, parent))
        assertFalse(FileTree.isInside(sibling, parent))
        assertFalse(FileTree.isInside(File("/storage/emulated/0/Download2/x"), parent))
    }

    @Test
    fun recursiveDeleteRemovesTree() {
        val root = tmp.newFolder("tree")
        File(root, "sub").mkdirs()
        File(root, "sub/a.txt").writeText("a")
        File(root, "b.txt").writeText("b")
        FileTree.delete(root)
        assertFalse(root.exists())
    }

    @Test
    fun deletingMissingFileIsNoOp() {
        File(File(tmp.root, "does-not-exist")).let { FileTree.delete(it) }
        // No exception = pass
        assertTrue(true)
    }

    @Test
    fun countFilesCountsOnlyFiles() {
        val root = tmp.newFolder("counted")
        File(root, "one.txt").writeText("1")
        File(root, "two.txt").writeText("2")
        File(root, "inner").mkdirs()
        File(root, "inner/three.txt").writeText("3")
        assertTrue(FileTree.countFiles(root) == 3)
    }

    @Test
    fun keepBothNamingProducesValidUniqueNames() {
        val existing = setOf("photo.jpg", "photo (1).jpg")
        val next = Names.uniqueName("photo.jpg") { it in existing }
        assertTrue(next == "photo (2).jpg")
        assertTrue(Names.isValid(next))
    }
}
