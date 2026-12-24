package com.mrdineshpathro.fileforge.core.search

import com.mrdineshpathro.fileforge.core.common.FfException
import com.mrdineshpathro.fileforge.core.filesystem.FileCategory
import com.mrdineshpathro.fileforge.core.filesystem.FsEntry
import com.mrdineshpathro.fileforge.core.filesystem.MimeTypes
import com.mrdineshpathro.fileforge.core.filesystem.TrashManager
import java.io.File
import java.io.IOException
import kotlinx.serialization.Serializable

@Serializable
data class SearchFilters(
    val query: String = "",
    val useRegex: Boolean = false,
    val caseSensitive: Boolean = false,
    val extension: String = "",
    val category: FileCategory? = null,
    val minBytes: Long? = null,
    val maxBytes: Long? = null,
    val modifiedAfter: Long? = null,
    val modifiedBefore: Long? = null,
    val includeHidden: Boolean = false,
    val contentQuery: String? = null,
    val foldersOnly: Boolean = false,
    val excludedDirs: List<String> = emptyList()
) {
    fun compiledRegex(): Regex? {
        if (!useRegex || query.isBlank()) return null
        return try {
            Regex(query, if (caseSensitive) emptySet<RegexOption>() else setOf(RegexOption.IGNORE_CASE))
        } catch (e: Exception) {
            null
        }
    }

    fun matches(entry: FsEntry, regex: Regex?): Boolean {
        if (foldersOnly && !entry.isDirectory) return false
        if (!includeHidden && entry.hidden) return false

        if (query.isNotBlank() && regex == null) {
            val needle = if (caseSensitive) query else query.lowercase()
            val haystack = if (caseSensitive) entry.name else entry.name.lowercase()
            if (!haystack.contains(needle)) return false
        }
        if (regex != null && !regex.containsMatchIn(entry.name)) return false

        if (extension.isNotBlank()) {
            val ext = extension.removePrefix(".").lowercase()
            if (entry.isDirectory || !entry.extension.equals(ext, ignoreCase = true)) return false
        }
        if (category != null && !entry.isDirectory) {
            if (MimeTypes.categoryOf(entry.name, false) != category) return false
        }
        minBytes?.let { if (!entry.isDirectory && entry.sizeBytes < it) return false }
        maxBytes?.let { if (!entry.isDirectory && entry.sizeBytes > it) return false }
        modifiedAfter?.let { if (entry.lastModified < it) return false }
        modifiedBefore?.let { if (entry.lastModified > it) return false }
        return true
    }

    fun matchesContent(file: File, contentQuery: String): Boolean {
        if (file.isDirectory || !file.canRead()) return false
        // Only reasonably sized text-like files are searched for content.
        if (file.length() > 2L * 1024 * 1024) return false
        val textExt = setOf(
            "txt", "md", "csv", "json", "xml", "log", "html", "htm", "ini",
            "conf", "yml", "yaml", "kt", "java", "py", "sh", "gradle", "properties"
        )
        if (file.extension.lowercase() !in textExt) return false
        return try {
            val text = file.readText(Charsets.UTF_8)
            val needle = if (caseSensitive) contentQuery else contentQuery.lowercase()
            val haystack = if (caseSensitive) text else text.lowercase()
            haystack.contains(needle)
        } catch (e: IOException) {
            false
        } catch (e: OutOfMemoryError) {
            false
        }
    }
}

data class SearchStats(var scanned: Int = 0, var matched: Int = 0)

/**
 * Deterministic local search. No queries or file names ever leave the device.
 */
object SearchEngine {

    const val MAX_RESULTS = 2000

    fun search(
        roots: List<File>,
        filters: SearchFilters,
        shouldCancel: () -> Boolean = { false },
        onResult: (FsEntry) -> Unit
    ): SearchStats {
        val stats = SearchStats()
        val regex = filters.compiledRegex()
        if (regex == null && filters.useRegex && filters.query.isNotBlank()) {
            return stats // invalid regex: no matches, UI explains
        }
        val contentQuery = filters.contentQuery?.takeIf { it.isNotBlank() }

        val stack = ArrayDeque<File>()
        roots.filter { it.exists() && it.isDirectory }.forEach { stack.addLast(it) }
        val visited = HashSet<String>()

        while (stack.isNotEmpty()) {
            if (shouldCancel()) throw FfException.Cancelled()
            val dir = stack.removeLast()
            if (dir.absolutePath in visited) continue
            visited += dir.absolutePath

            if (filters.excludedDirs.any { dir.absolutePath == it || dir.absolutePath.startsWith("$it/") }) {
                continue
            }

            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (shouldCancel()) throw FfException.Cancelled()
                stats.scanned++
                val hidden = child.name.startsWith(".")
                if (child.name == TrashManager.TRASH_DIR) continue
                if (hidden && !filters.includeHidden) continue

                val entry = FsEntry(
                    name = child.name,
                    path = child.absolutePath,
                    isDirectory = child.isDirectory,
                    sizeBytes = if (child.isDirectory) 0L else child.length(),
                    lastModified = child.lastModified(),
                    hidden = hidden,
                    canRead = child.canRead(),
                    canWrite = child.canWrite()
                )

                val nameMatches = filters.matches(entry, regex)
                val contentMatches = if (!nameMatches && contentQuery != null && !child.isDirectory) {
                    filters.matchesContent(child, contentQuery)
                } else {
                    false
                }

                if ((nameMatches && (contentQuery == null || child.isDirectory)) ||
                    (contentQuery != null && contentMatches)
                ) {
                    stats.matched++
                    onResult(entry)
                    if (stats.matched >= MAX_RESULTS) return stats
                }

                if (child.isDirectory) stack.addLast(child)
            }
        }
        return stats
    }
}
