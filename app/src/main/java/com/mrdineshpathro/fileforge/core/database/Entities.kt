package com.mrdineshpathro.fileforge.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class FavoriteFile(
    @PrimaryKey val path: String,
    val name: String,
    val isDirectory: Boolean,
    val addedAt: Long
)

@Entity(tableName = "recent_files")
data class RecentFile(
    @PrimaryKey val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val extension: String,
    val accessedAt: Long
)

@Entity(tableName = "search_history")
data class SearchHistory(
    @PrimaryKey val query: String,
    val usedAt: Long
)

@Entity(tableName = "saved_searches")
data class SavedSearch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val query: String,
    val filtersJson: String,
    val createdAt: Long
)

@Entity(tableName = "trash_items")
data class TrashItem(
    /** Absolute path of the file while it sits in the trash folder. */
    @PrimaryKey val trashPath: String,
    val originalPath: String,
    val originalName: String,
    val sizeBytes: Long,
    val isDirectory: Long,
    val deletedAt: Long,
    val volumeRoot: String
)

@Entity(tableName = "file_operations")
data class FileOperation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val sourcePaths: String,
    val destinationPath: String? = null,
    val totalFiles: Int = 0,
    val totalBytes: Long = 0,
    val processedFiles: Int = 0,
    val processedBytes: Long = 0,
    val status: String = STATUS_RUNNING,
    val error: String? = null,
    val currentDestPath: String? = null,
    val startedAt: Long = 0,
    val finishedAt: Long? = null
) {
    companion object {
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
        const val STATUS_INTERRUPTED = "INTERRUPTED"

        const val TYPE_COPY = "COPY"
        const val TYPE_MOVE = "MOVE"
        const val TYPE_DELETE = "DELETE"
        const val TYPE_RESTORE = "RESTORE"
        const val TYPE_CREATE = "CREATE"
        const val TYPE_RENAME = "RENAME"
        const val TYPE_EXTRACT = "EXTRACT"
    }
}

@Entity(tableName = "storage_snapshots")
data class StorageSnapshot(
    @PrimaryKey val volumePath: String,
    val totalBytes: Long,
    val usableBytes: Long,
    val categoriesJson: String,
    val capturedAt: Long
)

@Entity(tableName = "update_history")
data class UpdateHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val versionName: String,
    val versionCode: Long,
    val checkedAt: Long,
    val result: String,
    val detail: String? = null
) {
    companion object {
        const val RESULT_AVAILABLE = "AVAILABLE"
        const val RESULT_UP_TO_DATE = "UP_TO_DATE"
        const val RESULT_ERROR = "ERROR"
        const val RESULT_INSTALLED = "INSTALLED"
        const val RESULT_SKIPPED = "SKIPPED"
    }
}

@Entity(tableName = "download_state")
data class DownloadState(
    @PrimaryKey val id: Int = 1,
    val versionName: String,
    val versionCode: Long,
    val url: String,
    val filePath: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val sha256Expected: String? = null,
    val status: String,
    val updatedAt: Long
) {
    companion object {
        const val STATUS_DOWNLOADING = "DOWNLOADING"
        const val STATUS_PAUSED = "PAUSED"
        const val STATUS_VERIFIED = "VERIFIED"
        const val STATUS_FAILED = "FAILED"
    }
}
