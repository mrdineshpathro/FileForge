package com.mrdineshpathro.fileforge.core.filesystem

import com.mrdineshpathro.fileforge.core.common.FfException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

/** Recursive tree helpers with cancellation and honest failure reporting. */
object FileTree {

    fun delete(file: File) {
        if (!file.exists()) return
        val ok = file.deleteRecursively()
        if (!ok && file.exists()) {
            throw FfException.IoFailure(IOException("Could not delete ${file.absolutePath}"))
        }
    }

    /** Copies a file tree. Returns number of files copied. */
    suspend fun copy(
        source: File,
        dest: File,
        onFile: suspend (src: File, dst: File) -> Unit = { _, _ -> }
    ): Int {
        if (source.isDirectory) {
            FileScanner.ensureDirectory(dest)
            var count = 0
            val children = source.listFiles() ?: throw FfException.PermissionDenied(source.absolutePath)
            for (child in children) {
                count += copy(child, File(dest, child.name), onFile)
            }
            return count
        }
        dest.parentFile?.let { FileScanner.ensureDirectory(it) }
        onFile(source, dest)
        return 1
    }

    fun countFiles(dir: File): Int {
        var count = 0
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) stack.addLast(child) else count++
            }
        }
        return count
    }

    /** Throws [FfException.Cancelled] when the surrounding coroutine is cancelled. */
    suspend fun ensureActive() {
        currentCoroutineContext().ensureActive()
    }

    fun isInside(child: File, parent: File): Boolean {
        val childPath = child.absolutePath.trimEnd('/')
        val parentPath = parent.absolutePath.trimEnd('/')
        return childPath == parentPath || childPath.startsWith("$parentPath/")
    }
}
