package com.mrdineshpathro.fileforge.core

import com.mrdineshpathro.fileforge.core.filesystem.BatchRenamer
import com.mrdineshpathro.fileforge.core.filesystem.RenameSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchRenamerTest {

    @Test
    fun prefixKeepsExtension() {
        val spec = RenameSpec(RenameSpec.Mode.PREFIX, text = "trip_")
        assertEquals("trip_photo.jpg", BatchRenamer.rename("photo.jpg", spec, 0))
    }

    @Test
    fun suffixInsertsBeforeExtension() {
        val spec = RenameSpec(RenameSpec.Mode.SUFFIX, text = "_final")
        assertEquals("report_final.pdf", BatchRenamer.rename("report.pdf", spec, 0))
        assertEquals("README_final", BatchRenamer.rename("README", spec, 0))
    }

    @Test
    fun replaceLiteral() {
        val spec = RenameSpec(RenameSpec.Mode.REPLACE, text = " ", replacement = "_")
        assertEquals("my_file_name.txt", BatchRenamer.rename("my file name.txt", spec, 0))
    }

    @Test
    fun replaceRegex() {
        val spec = RenameSpec(RenameSpec.Mode.REPLACE, text = "\\d+", replacement = "N", useRegex = true)
        assertEquals("img_N.jpg", BatchRenamer.rename("img_0042.jpg", spec, 0))
    }

    @Test
    fun numberModePadsAndKeepsExtension() {
        val spec = RenameSpec(RenameSpec.Mode.NUMBER, text = "_", startNumber = 1, padWidth = 3)
        assertEquals("img_001.jpg", BatchRenamer.rename("img.jpg", spec, 0))
        assertEquals("img_012.jpg", BatchRenamer.rename("img.jpg", spec, 11))
    }

    @Test
    fun planMatchesOrder() {
        val spec = RenameSpec(RenameSpec.Mode.PREFIX, text = "a_")
        val planned = BatchRenamer.plan(listOf("x.txt", "y.txt"), spec)
        assertEquals(listOf("a_x.txt", "a_y.txt"), planned)
    }

    @Test
    fun validateAcceptsGoodPlan() {
        val originals = listOf("a.txt", "b.txt")
        val planned = BatchRenamer.plan(originals, RenameSpec(RenameSpec.Mode.PREFIX, text = "n_"))
        assertTrue(BatchRenamer.validate(originals, planned).isEmpty())
    }

    @Test
    fun validateFlagsDuplicates() {
        val originals = listOf("a.txt", "b.txt")
        val planned = listOf("same.txt", "same.txt")
        val errors = BatchRenamer.validate(originals, planned)
        assertTrue(errors.any { it.contains("Duplicate") })
    }

    @Test
    fun validateFlagsNoChange() {
        val originals = listOf("a.txt")
        val errors = BatchRenamer.validate(originals, originals)
        assertTrue(errors.any { it.contains("Nothing would change") })
    }

    @Test
    fun validateFlagsBlankAndSeparators() {
        val errors = BatchRenamer.validate(listOf("a.txt"), listOf("../x"))
        assertTrue(errors.isNotEmpty())
        val blank = BatchRenamer.validate(listOf("a.txt"), listOf(""))
        assertTrue(blank.any { it.contains("empty") })
    }

    @Test
    fun hiddenFileSuffixKeepsNameIntact() {
        val spec = RenameSpec(RenameSpec.Mode.SUFFIX, text = "x")
        // ".gitignore" has no base before the first dot -> suffix appends at end
        assertEquals(".gitignorex", BatchRenamer.rename(".gitignore", spec, 0))
    }
}
