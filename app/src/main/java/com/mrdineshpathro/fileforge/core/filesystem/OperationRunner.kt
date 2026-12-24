package com.mrdineshpathro.fileforge.core.filesystem

import com.mrdineshpathro.fileforge.core.common.ConflictPolicy
import com.mrdineshpathro.fileforge.core.common.FfException
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.common.Names
import com.mrdineshpathro.fileforge.core.database.FileOperation
import com.mrdineshpathro.fileforge.core.database.OperationsDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ConflictDecision { REPLACE, SKIP, KEEP_BOTH, CANCEL }

data class ConflictRequest(
    val sourcePath: String,
    val destPath: String,
    val sourceIsDirectory: Boolean
)

data class OpProgress(
    val type: String,
    val totalFiles: Int,
    val processedFiles: Int,
    val totalBytes: Long,
    val processedBytes: Long,
    val currentName: String?,
    val bytesPerSecond: Long,
    val remainingMillis: Long?
)

data class OpOutcome(
    val processed: Int,
    val skipped: Int,
    val failed: Int,
    val bytes: Long,
    val cancelled: Boolean,
    val errors: List<String> = emptyList()
)

/**
 * Executes copy/move/delete/restore with real progress, cancellation, conflict
 * resolution and a persistent journal for crash recovery. One operation runs at
 * a time; concurrent callers wait for the lock.
 */
@Singleton
class OperationRunner @Inject constructor(
    private val operationsDao: OperationsDao,
    private val trashManager: TrashManager,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val json: Json
) {

    private val mutex = Mutex()

    private val _progress = MutableStateFlow<OpProgress?>(null)
    val progress: StateFlow<OpProgress?> = _progress.asStateFlow()

    private val _conflict = MutableStateFlow<ConflictRequest?>(null)
    val conflict: StateFlow<ConflictRequest?> = _conflict.asStateFlow()

    private var pendingConflict: kotlinx.coroutines.CompletableDeferred<ConflictDecision>? = null

    /** Called by the UI when the user answers the conflict dialog. */
    fun resolveConflict(decision: ConflictDecision, applyToAll: Boolean = false) {
        pendingApplyToAll = if (applyToAll) decision else null
        pendingConflict?.complete(decision)
        pendingConflict = null
        _conflict.value = null
    }

    private var pendingApplyToAll: ConflictDecision? = null

    val isBusy: Boolean get() = mutex.isLocked

    suspend fun copy(sources: List<File>, destDir: File): OpOutcome = mutex.withLock {
        withContext(io) { runCopyMove(FileOperation.TYPE_COPY, sources, destDir) }
    }

    suspend fun move(sources: List<File>, destDir: File): OpOutcome = mutex.withLock {
        withContext(io) { runCopyMove(FileOperation.TYPE_MOVE, sources, destDir) }
    }

    suspend fun deleteToTrash(files: List<File>): OpOutcome = mutex.withLock {
        withContext(io) {
            val journalId = startJournal(FileOperation.TYPE_DELETE, files, null)
            try {
                val result = trashManager.moveToTrash(files)
                finishJournal(journalId, FileOperation.STATUS_COMPLETED, result.failed.firstOrNull())
                OpOutcome(
                    processed = result.moved,
                    skipped = 0,
                    failed = result.failed.size,
                    bytes = 0,
                    cancelled = false,
                    errors = result.failed
                )
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    finishJournal(journalId, FileOperation.STATUS_CANCELLED, null)
                }
                throw e
            } catch (e: Throwable) {
                finishJournal(journalId, FileOperation.STATUS_FAILED, e.message)
                throw e
            } finally {
                _progress.value = null
            }
        }
    }

    suspend fun restore(item: com.mrdineshpathro.fileforge.core.database.TrashItem, destination: File): OpOutcome =
        mutex.withLock {
            withContext(io) {
                val journalId = startJournal(FileOperation.TYPE_RESTORE, listOf(File(item.trashPath)), destination)
                try {
                    trashManager.restore(item, destination)
                    finishJournal(journalId, FileOperation.STATUS_COMPLETED, null)
                    OpOutcome(1, 0, 0, item.sizeBytes, cancelled = false)
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        finishJournal(journalId, FileOperation.STATUS_CANCELLED, null)
                    }
                    throw e
                } catch (e: Throwable) {
                    finishJournal(journalId, FileOperation.STATUS_FAILED, e.message)
                    throw e
                } finally {
                    _progress.value = null
                }
            }
        }

    suspend fun createFolder(parent: File, name: String): File = withContext(io) {
        if (!Names.isValid(name)) throw FfException.InvalidName(name)
        val dir = File(parent, name)
        if (dir.exists()) throw FfException.AlreadyExists(dir.absolutePath)
        FileScanner.ensureDirectory(dir)
        dir
    }

    suspend fun createFile(parent: File, name: String): File = withContext(io) {
        if (!Names.isValid(name)) throw FfException.InvalidName(name)
        val file = File(parent, name)
        if (file.exists()) throw FfException.AlreadyExists(file.absolutePath)
        if (!file.createNewFile()) throw FfException.IoFailure(IOException("Could not create $name"))
        file
    }

    suspend fun rename(target: File, newName: String): File = withContext(io) {
        if (!Names.isValid(newName)) throw FfException.InvalidName(newName)
        if (newName == target.name) return@withContext target
        val dest = File(target.parentFile, newName)
        if (dest.exists()) throw FfException.AlreadyExists(dest.absolutePath)
        if (!target.renameTo(dest)) {
            throw FfException.IoFailure(IOException("Rename failed for ${target.name}"))
        }
        dest
    }

    suspend fun deleteForever(files: List<File>): OpOutcome = withContext(io) {
        var failed = 0
        val errors = mutableListOf<String>()
        for (file in files) {
            try {
                FileTree.delete(file)
            } catch (e: Throwable) {
                failed++
                errors += "${file.name}: ${e.message}"
            }
        }
        OpOutcome(files.size - failed, 0, failed, 0, cancelled = false, errors = errors)
    }

    // ---------------------------------------------------------------- internals

    private suspend fun runCopyMove(type: String, sources: List<File>, destDir: File): OpOutcome {
        val journalId = startJournal(type, sources, destDir)
        var processed = 0
        var skipped = 0
        var failed = 0
        var bytes = 0L
        val errors = mutableListOf<String>()
        val startTime = System.currentTimeMillis()
        val totalFiles = sources.sumOf { if (it.isDirectory) FileTree.countFiles(it) else 1 }
        var totalBytes = 0L
        for (src in sources) {
            totalBytes += if (src.isDirectory) FileScanner.sizeOf(src) else src.length()
        }
        var processedBytes = 0L
        var lastEmit = 0L
        var currentDest: String? = null
        var applyPolicy: ConflictDecision? = pendingApplyToAll
        pendingApplyToAll = null

        fun emit(currentName: String?) {
            val now = System.currentTimeMillis()
            if (now - lastEmit < 150 && currentName == null) return
            lastEmit = now
            val elapsed = (now - startTime).coerceAtLeast(1)
            val speed = processedBytes * 1000 / elapsed
            val remaining = if (speed > 0) (totalBytes - processedBytes) * 1000 / speed else -1
            _progress.value = OpProgress(
                type = type,
                totalFiles = totalFiles,
                processedFiles = processed,
                totalBytes = totalBytes,
                processedBytes = processedBytes,
                currentName = currentName,
                bytesPerSecond = speed,
                remainingMillis = remaining.takeIf { it in 0..86_400_000 }
            )
        }

        try {
            for (src in sources) {
                FileTree.ensureActive()
                if (!src.exists()) {
                    failed++; errors += "Missing: ${src.name}"; continue
                }
                if (FileTree.isInside(destDir, src)) {
                    failed++; errors += "Cannot copy a folder into itself: ${src.name}"; continue
                }
                var dest = File(destDir, src.name)

                // Conflict handling for the top-level entry.
                if (dest.exists()) {
                    if (applyPolicy == null && pendingApplyToAll != null) {
                        applyPolicy = pendingApplyToAll
                        pendingApplyToAll = null
                    }
                    val decision = applyPolicy ?: awaitConflict(src, dest)
                    when (decision) {
                        ConflictDecision.CANCEL -> {
                            finishJournal(journalId, FileOperation.STATUS_CANCELLED, null)
                            return OpOutcome(processed, skipped, failed, bytes, cancelled = true, errors)
                        }
                        ConflictDecision.SKIP -> { skipped++; continue }
                        ConflictDecision.REPLACE -> {
                            try { FileTree.delete(dest) } catch (e: Throwable) {
                                failed++; errors += "${src.name}: ${e.message}"; continue
                            }
                        }
                        ConflictDecision.KEEP_BOTH -> {
                            dest = File(destDir, Names.uniqueName(src.name) { File(destDir, it).exists() })
                        }
                    }
                }

                try {
                    processed += copyTree(src, dest, type) { p, size ->
                        currentDest = p
                        processedBytes += size
                        emit(File(p).name)
                        updateJournalProgress(journalId, processed, processedBytes, p)
                    }
                    currentDest = null
                    updateJournalProgress(journalId, processed, processedBytes, null)
                    bytes += if (src.isDirectory) FileScanner.sizeOf(dest) else dest.length()

                    // Move: only remove the original after a verified copy.
                    if (type == FileOperation.TYPE_MOVE && src.exists()) {
                        FileTree.delete(src)
                    }
                } catch (e: CancellationException) {
                    cleanupPartial(currentDest)
                    withContext(NonCancellable) {
                        finishJournal(journalId, FileOperation.STATUS_CANCELLED, null)
                    }
                    throw e
                } catch (e: FfException.Cancelled) {
                    cleanupPartial(currentDest)
                    withContext(NonCancellable) {
                        finishJournal(journalId, FileOperation.STATUS_CANCELLED, null)
                    }
                    return OpOutcome(processed, skipped, failed, bytes, cancelled = true, errors)
                } catch (e: Throwable) {
                    cleanupPartial(currentDest)
                    currentDest = null
                    failed++
                    errors += "${src.name}: ${e.message}"
                }
            }
            finishJournal(journalId, FileOperation.STATUS_COMPLETED, errors.firstOrNull())
            return OpOutcome(processed, skipped, failed, bytes, cancelled = false, errors)
        } finally {
            _progress.value = null
        }
    }

    private suspend fun awaitConflict(src: File, dest: File): ConflictDecision {
        val deferred = kotlinx.coroutines.CompletableDeferred<ConflictDecision>()
        pendingConflict = deferred
        _conflict.value = ConflictRequest(src.absolutePath, dest.absolutePath, src.isDirectory)
        val decision = deferred.await()
        pendingConflict = null
        _conflict.value = null
        return decision
    }

    /** Copies one tree, verifying each file's size before reporting success. */
    private suspend fun copyTree(
        source: File,
        dest: File,
        type: String,
        onBytes: suspend (destPath: String, bytes: Long) -> Unit
    ): Int {
        var target = dest
        if (source.isDirectory) {
            FileScanner.ensureDirectory(target)
            var count = 0
            val children = source.listFiles() ?: throw FfException.PermissionDenied(source.absolutePath)
            for (child in children) {
                FileTree.ensureActive()
                count += copyTree(child, File(target, child.name), type, onBytes)
            }
            return count
        }

        target.parentFile?.let { FileScanner.ensureDirectory(it) }
        if (target.exists() && type == FileOperation.TYPE_COPY) {
            // Nested conflicts inside a directory: keep both automatically.
            target = File(target.parentFile, Names.uniqueName(target.name) { File(target.parentFile, it).exists() })
        }

        val buffer = ByteArray(BUFFER_SIZE)
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output ->
                    while (true) {
                        FileTree.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        onBytes(target.absolutePath, read.toLong())
                    }
                    output.flush()
                }
            }
        } catch (e: CancellationException) {
            runCatching { target.delete() }
            throw e
        } catch (e: java.io.FileNotFoundException) {
            runCatching { target.delete() }
            throw FfException.NotFound(source.absolutePath)
        } catch (e: SecurityException) {
            runCatching { target.delete() }
            throw FfException.PermissionDenied(source.absolutePath)
        } catch (e: IOException) {
            runCatching { target.delete() }
            throw FfException.IoFailure(e)
        }

        // Verification: destination must match the source length.
        if (target.length() != source.length()) {
            runCatching { target.delete() }
            throw FfException.IoFailure(IOException("Verification failed for ${source.name}"))
        }
        return 1
    }

    private fun cleanupPartial(path: String?) {
        if (path == null) return
        val file = File(path)
        if (file.exists()) runCatching { file.delete() }
    }

    // ----------------------------------------------------------- journal helpers

    private suspend fun startJournal(type: String, sources: List<File>, destDir: File?): Long {
        val id = operationsDao.insert(
            FileOperation(
                type = type,
                sourcePaths = json.encodeToString(sources.map { it.absolutePath }),
                destinationPath = destDir?.absolutePath,
                startedAt = System.currentTimeMillis(),
                status = FileOperation.STATUS_RUNNING
            )
        )
        return id
    }

    private var lastJournalUpdate = 0L

    private suspend fun updateJournalProgress(id: Long, files: Int, bytes: Long, currentDest: String?) {
        val now = System.currentTimeMillis()
        if (now - lastJournalUpdate < 1000) {
            // Still record the current destination promptly: crash recovery depends on it.
            if (currentDest != null) {
                val row = operationsDao.getById(id) ?: return
                if (row.currentDestPath != currentDest) {
                    operationsDao.update(row.copy(currentDestPath = currentDest))
                }
            }
            return
        }
        lastJournalUpdate = now
        val row = operationsDao.getById(id) ?: return
        operationsDao.update(
            row.copy(
                processedFiles = files,
                processedBytes = bytes,
                currentDestPath = currentDest
            )
        )
    }

    private suspend fun finishJournal(id: Long, status: String, error: String?) {
        val row = operationsDao.getById(id) ?: return
        operationsDao.update(
            row.copy(
                status = status,
                error = error,
                currentDestPath = null,
                finishedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Called once at startup: marks journal rows still marked RUNNING as
     * INTERRUPTED and removes any partially copied destination file, which is
     * safe because sources are never deleted before verification.
     */
    suspend fun recoverInterrupted(): Int {
        val running = operationsDao.findRunning()
        for (row in running) {
            val partial = row.currentDestPath
            if (partial != null && (row.type == FileOperation.TYPE_COPY || row.type == FileOperation.TYPE_MOVE)) {
                val file = File(partial)
                if (file.exists()) runCatching { file.delete() }
            }
            operationsDao.update(
                row.copy(
                    status = FileOperation.STATUS_INTERRUPTED,
                    error = "Application was closed while this operation was running",
                    currentDestPath = null,
                    finishedAt = System.currentTimeMillis()
                )
            )
        }
        return running.size
    }

    companion object {
        private const val BUFFER_SIZE = 64 * 1024
    }
}
