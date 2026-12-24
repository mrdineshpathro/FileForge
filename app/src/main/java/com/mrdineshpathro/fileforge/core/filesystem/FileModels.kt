package com.mrdineshpathro.fileforge.core.filesystem

import com.mrdineshpathro.fileforge.core.common.SortKey
import java.io.File

/** A single entry returned by the directory scanner. */
data class FsEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val hidden: Boolean,
    val canRead: Boolean,
    val canWrite: Boolean
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
}

data class SortConfig(
    val key: SortKey = SortKey.NAME,
    val descending: Boolean = false,
    val foldersFirst: Boolean = true
)

/** File categories used by the dashboard, search filters and analyzers. */
enum class FileCategory { IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, APK, OTHER }

object MimeTypes {
    private val byExtension = mapOf(
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png",
        "webp" to "image/webp", "gif" to "image/gif", "bmp" to "image/bmp",
        "heic" to "image/heic", "heif" to "image/heif", "svg" to "image/svg+xml",
        "mp4" to "video/mp4", "mkv" to "video/x-matroska", "avi" to "video/x-msvideo",
        "mov" to "video/quicktime", "webm" to "video/webm", "3gp" to "video/3gpp",
        "mp3" to "audio/mpeg", "wav" to "audio/wav", "ogg" to "audio/ogg",
        "flac" to "audio/flac", "m4a" to "audio/mp4", "aac" to "audio/aac",
        "pdf" to "application/pdf", "txt" to "text/plain", "md" to "text/markdown",
        "csv" to "text/csv", "json" to "application/json", "xml" to "application/xml",
        "log" to "text/plain", "html" to "text/html", "htm" to "text/html",
        "doc" to "application/msword", "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel", "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint", "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "zip" to "application/zip", "tar" to "application/x-tar", "gz" to "application/gzip",
        "bz2" to "application/x-bzip2", "xz" to "application/x-xz", "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar", "apk" to "application/vnd.android.package-archive",
        "epub" to "application/epub+zip", "rtf" to "application/rtf"
    )

    private val archiveExtensions = setOf("zip", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar")
    private val documentExtensions = setOf(
        "pdf", "txt", "md", "csv", "json", "xml", "log", "html", "htm", "doc", "docx",
        "xls", "xlsx", "ppt", "pptx", "rtf", "epub", "ini", "conf", "yml", "yaml", "kt", "java", "py", "sh"
    )

    fun mimeFor(entry: FsEntry): String =
        if (entry.isDirectory) "inode/directory" else byExtension[entry.extension] ?: "application/octet-stream"

    fun categoryOf(name: String, isDirectory: Boolean): FileCategory {
        if (isDirectory) return FileCategory.OTHER
        return when (val ext = name.substringAfterLast('.', "").lowercase()) {
            in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg") -> FileCategory.IMAGE
            in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp") -> FileCategory.VIDEO
            in setOf("mp3", "wav", "ogg", "flac", "m4a", "aac") -> FileCategory.AUDIO
            in archiveExtensions -> FileCategory.ARCHIVE
            "apk" -> FileCategory.APK
            in documentExtensions -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    fun isArchive(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in archiveExtensions
}
