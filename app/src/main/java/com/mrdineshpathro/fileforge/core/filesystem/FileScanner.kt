package com.mrdineshpathro.fileforge.core.filesystem

import com.mrdineshpathro.fileforge.core.common.FfException
import com.mrdineshpathro.fileforge.core.common.SortKey
import java.io.File
import java.io.IOException

/**
 * Low-level directory listing with sorting, hidden-file filtering and
 * cooperative cancellation. All calls are main-safe (they hop to [io] internally
 * only through the caller's dispatcher choice; these functions are plain and
 * meant to be invoked from a background dispatcher).
 */
object FileScanner {

    /** Lists [dir]; throws [FfException.PermissionDenied] / [FfException.NotFound] on failure. */
    fun list(
        dir: File,
        showHidden: Boolean,
        sort: SortConfig,
        shouldCancel: () -> Boolean = { false }
    ): List<FsEntry> {
        if (!dir.exists()) throw FfException.NotFound(dir.absolutePath)
        if (!dir.isDirectory) throw FfException.InvalidOperation("Not a directory: ${dir.path}")
        val children = dir.listFiles() ?: throw FfException.PermissionDenied(dir.absolutePath)
        if (shouldCancel()) throw FfException.Cancelled()

        val entries = ArrayList<FsEntry>(children.size)
        for (child in children) {
            if (shouldCancel()) throw FfException.Cancelled()
            val hidden = child.name.startsWith(".") || child.isDirectory && File(child, ".nomedia").exists()
            if (hidden && !showHidden) continue
            entries += FsEntry(
                name = child.name,
                path = child.absolutePath,
                isDirectory = child.isDirectory,
                sizeBytes = if (child.isDirectory) 0L else child.length(),
                lastModified = child.lastModified(),
                hidden = hidden,
                canRead = child.canRead(),
                canWrite = child.canWrite()
            )
        }
        return sort(entries, sort)
    }

    fun sort(entries: List<FsEntry>, config: SortConfig): List<FsEntry> {
        val dirFactor = if (config.foldersFirst) 0 else 1
        val cmp = Comparator<FsEntry> { a, b ->
            val aGroup = if (a.isDirectory) dirFactor else dirFactor + 1
            val bGroup = if (b.isDirectory) dirFactor else dirFactor + 1
            val group = aGroup.compareTo(bGroup)
            if (group != 0) return@Comparator group
            when (config.key) {
                SortKey.NAME -> a.name.compareTo(b.name, ignoreCase = true)
                SortKey.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
                SortKey.EXTENSION -> a.extension.compareTo(b.extension, ignoreCase = true)
                    .takeIf { it != 0 } ?: a.name.compareTo(b.name, ignoreCase = true)
                SortKey.MODIFIED -> a.lastModified.compareTo(b.lastModified)
            }
        }
        val sorted = entries.sortedWith(cmp)
        return if (config.descending) sorted.reversed() else sorted
    }

    /** Recursive total size of a folder (files only), with cancellation. */
    fun sizeOf(dir: File, shouldCancel: () -> Boolean = { false }): Long {
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty()) {
            if (shouldCancel()) throw FfException.Cancelled()
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) stack.addLast(child)
                else total += child.length()
            }
        }
        return total
    }

    /** Verifies a source/destination pair after a copy. */
    fun verifiedCopy(source: File, dest: File): Boolean {
        if (!dest.exists()) return false
        if (source.length() != dest.length()) return false
        return true
    }

    fun requireExists(file: File) {
        if (!file.exists()) throw FfException.NotFound(file.absolutePath)
    }

    fun requireWritable(file: File) {
        if (!file.canWrite()) throw FfException.PermissionDenied(file.absolutePath)
    }

    fun ensureDirectory(dir: File) {
        if (dir.isDirectory) return
        if (dir.exists()) throw FfException.InvalidOperation("A file already exists at ${dir.path}")
        if (!dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Could not create directory ${dir.absolutePath}")
        }
    }
}
