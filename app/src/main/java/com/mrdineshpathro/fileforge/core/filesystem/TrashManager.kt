package com.mrdineshpathro.fileforge.core.filesystem

import com.mrdineshpathro.fileforge.core.common.FfException
import com.mrdineshpathro.fileforge.core.common.Names
import com.mrdineshpathro.fileforge.core.database.TrashDao
import com.mrdineshpathro.fileforge.core.database.TrashItem
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recoverable deletion. Trash files live in a hidden `.FileForgeTrash` folder on
 * the same volume they were deleted from, so large files are moved instantly and
 * the data survives application uninstallation (metadata lives in Room and does
 * not survive uninstall — see PRIVACY.md).
 */
@Singleton
class TrashManager @Inject constructor(
    private val trashDao: TrashDao,
    private val storageVolumes: StorageVolumes,
    @ApplicationContext private val context: Context
) {

    data class TrashMoveResult(val moved: Int, val failed: List<String>)

    fun trashRootFor(volumeRoot: File): File = File(volumeRoot, TRASH_DIR)

    suspend fun moveToTrash(files: List<File>): TrashMoveResult = withContext(Dispatchers.IO) {
        val moved = mutableListOf<Int>()
        val failed = mutableListOf<String>()
        for (file in files) {
            try {
                moveToTrash(file)
                moved += 1
            } catch (e: FfException) {
                failed += "${file.name}: ${e.message}"
            } catch (e: SecurityException) {
                failed += "${file.name}: permission denied"
            }
        }
        TrashMoveResult(moved.size, failed)
    }

    private suspend fun moveToTrash(file: File) {
        if (!file.exists()) throw FfException.NotFound(file.absolutePath)
        val volume = storageVolumes.volumeFor(file.absolutePath)
        val trashRoot = trashRootFor(volume.root)
        FileScanner.ensureDirectory(trashRoot)
        val nomedia = File(trashRoot, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }

        val safeName = file.name.replace('/', '_')
        val target = File(trashRoot, "ff_${UUID.randomUUID()}_$safeName")
        if (target.exists()) throw FfException.AlreadyExists(target.absolutePath)

        // Capture metadata before the file disappears from its original path.
        val originalPath = file.absolutePath
        val originalName = file.name
        val isDirectory = file.isDirectory
        val sizeBytes = if (isDirectory) 0L else file.length()

        val movedOk = try {
            file.renameTo(target)
        } catch (e: SecurityException) {
            false
        }
        if (!movedOk) {
            // Rare cross-device or filesystem quirk: copy then verify then delete.
            try {
                FileTree.copy(file, target)
                if (FileScanner.sizeOf(target) != FileScanner.sizeOf(file)) {
                    FileTree.delete(target)
                    throw FfException.IoFailure(java.io.IOException("Verification failed for ${file.name}"))
                }
                FileTree.delete(file)
            } catch (e: FfException) {
                runCatching { FileTree.delete(target) }
                throw e
            }
        }

        trashDao.upsert(
            TrashItem(
                trashPath = target.absolutePath,
                originalPath = originalPath,
                originalName = originalName,
                sizeBytes = sizeBytes,
                isDirectory = if (isDirectory) 1L else 0L,
                deletedAt = System.currentTimeMillis(),
                volumeRoot = volume.root.absolutePath
            )
        )
    }

    /** Restores an item to [destination]; the caller resolves conflicts first. */
    suspend fun restore(item: TrashItem, destination: File): Unit = withContext(Dispatchers.IO) {
        val source = File(item.trashPath)
        if (!source.exists()) {
            trashDao.remove(item.trashPath)
            throw FfException.NotFound(item.trashPath)
        }
        destination.parentFile?.let { FileScanner.ensureDirectory(it) }
        if (destination.exists()) throw FfException.AlreadyExists(destination.absolutePath)

        val ok = source.renameTo(destination)
        if (!ok) {
            FileTree.copy(source, destination)
            if (FileScanner.sizeOf(destination) != FileScanner.sizeOf(source)) {
                FileTree.delete(destination)
                throw FfException.IoFailure(java.io.IOException("Restore verification failed"))
            }
            FileTree.delete(source)
        }
        trashDao.remove(item.trashPath)
    }

    suspend fun deleteForever(item: TrashItem): Unit = withContext(Dispatchers.IO) {
        val file = File(item.trashPath)
        if (file.exists()) FileTree.delete(file)
        trashDao.remove(item.trashPath)
    }

    suspend fun emptyAll(): Int = withContext(Dispatchers.IO) {
        val items = trashDao.getAll()
        for (item in items) {
            runCatching { FileTree.delete(File(item.trashPath)) }
            trashDao.remove(item.trashPath)
        }
        items.size
    }

    /** Removes entries older than the retention window (0/never = -1 disables). */
    suspend fun purgeExpired(retentionDays: Int): Int {
        if (retentionDays <= 0) return 0
        val cutoff = System.currentTimeMillis() - retentionDays * DAY_MS
        val expired = trashDao.findExpired(cutoff)
        for (item in expired) {
            try {
                deleteForever(item)
            } catch (_: Exception) {
                // Keep the row if the file could not be removed; retried next purge.
            }
        }
        return expired.size
    }

    companion object {
        const val TRASH_DIR = ".FileForgeTrash"
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
