package com.mrdineshpathro.fileforge.core.filesystem

import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.database.StorageDao
import com.mrdineshpathro.fileforge.core.database.StorageSnapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CategoryStat(val category: String, val count: Int, val bytes: Long)

@Serializable
data class LargeFileStat(val path: String, val name: String, val bytes: Long, val modifiedAt: Long)

@Serializable
data class ScanResult(
    val categories: List<CategoryStat>,
    val largeFiles: List<LargeFileStat>,
    val downloadsBytes: Long,
    val downloadsCount: Int,
    val totalFiles: Int,
    val totalBytes: Long,
    val durationMs: Long
) {
    fun bytesFor(category: FileCategory): Long =
        categories.firstOrNull { it.category == category.name }?.bytes ?: 0L

    fun countFor(category: FileCategory): Int =
        categories.firstOrNull { it.category == category.name }?.count ?: 0
}

/**
 * Single-pass storage scan producing dashboard category statistics.
 * Skips the trash folder, hidden folders (unless enabled) and unreadable dirs.
 */
@Singleton
class StorageAnalyzer @Inject constructor(
    private val storageDao: StorageDao,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher
) {

    suspend fun scan(
        root: File,
        showHidden: Boolean,
        largeFileThresholdBytes: Long = 100L * 1024 * 1024,
        shouldCancel: () -> Boolean = { false },
        onProgress: (String) -> Unit = {}
    ): ScanResult = withContext(io) {
        val started = System.currentTimeMillis()
        val counts = HashMap<String, Int>()
        val sizes = HashMap<String, Long>()
        val large = ArrayList<LargeFileStat>()
        val downloadsDir = File(root, "Download").takeIf { it.exists() } ?: File(root, "Downloads")
        var downloadsBytes = 0L
        var downloadsCount = 0
        var totalFiles = 0
        var totalBytes = 0L
        var scannedDirs = 0

        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            if (shouldCancel()) throw com.mrdineshpathro.fileforge.core.common.FfException.Cancelled()
            val dir = stack.removeLast()
            scannedDirs++
            if (scannedDirs % 500 == 0) onProgress("${totalFiles} files scanned")

            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    if (child.name == TrashManager.TRASH_DIR) continue
                    if (!showHidden && child.name.startsWith(".")) continue
                    if (child.name == "Android" && (dir == root)) {
                        // App-private trees are not user files and are usually unreadable.
                        stack.addLast(child) // still descend: Android/media is readable
                        continue
                    }
                    stack.addLast(child)
                } else {
                    val category = MimeTypes.categoryOf(child.name, false).name
                    val length = child.length()
                    counts[category] = (counts[category] ?: 0) + 1
                    sizes[category] = (sizes[category] ?: 0L) + length
                    totalFiles++
                    totalBytes += length

                    if (downloadsDir.exists() && FileTree.isInside(child, downloadsDir)) {
                        downloadsBytes += length
                        downloadsCount++
                    }
                    if (length >= largeFileThresholdBytes) {
                        large += LargeFileStat(child.absolutePath, child.name, length, child.lastModified())
                    }
                }
            }
        }

        val categories = counts.keys.map { key ->
            CategoryStat(key, counts[key] ?: 0, sizes[key] ?: 0L)
        }.sortedByDescending { it.bytes }

        val result = ScanResult(
            categories = categories,
            largeFiles = large.sortedByDescending { it.bytes }.take(50),
            downloadsBytes = downloadsBytes,
            downloadsCount = downloadsCount,
            totalFiles = totalFiles,
            totalBytes = totalBytes,
            durationMs = System.currentTimeMillis() - started
        )
        result
    }

    suspend fun cacheSnapshot(volumePath: String, totalBytes: Long, usableBytes: Long, result: ScanResult) {
        storageDao.upsert(
            StorageSnapshot(
                volumePath = volumePath,
                totalBytes = totalBytes,
                usableBytes = usableBytes,
                categoriesJson = json.encodeToString(ScanResult.serializer(), result),
                capturedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun cachedSnapshot(volumePath: String): ScanResult? {
        val snapshot = storageDao.get(volumePath) ?: return null
        return runCatching {
            json.decodeFromString(ScanResult.serializer(), snapshot.categoriesJson)
        }.getOrNull()
    }
}
