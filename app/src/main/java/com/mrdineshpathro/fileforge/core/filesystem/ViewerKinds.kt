package com.mrdineshpathro.fileforge.core.filesystem

/** Which built-in viewer should open a file (null = hand off to another app). */
enum class ViewerKind { IMAGE, TEXT, MEDIA, PDF }

object ViewerKinds {

    private val IMAGE = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif", "svg"
    )
    private val TEXT = setOf(
        "txt", "md", "log", "csv", "json", "xml", "yaml", "yml", "toml", "ini",
        "conf", "cfg", "properties", "env", "diff", "patch",
        "sh", "bash", "zsh", "bat", "cmd", "ps1",
        "kt", "kts", "java", "gradle", "groovy", "py", "rb", "pl", "lua",
        "js", "jsx", "ts", "tsx", "html", "htm", "css", "scss", "sql",
        "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "swift", "m", "r"
    )
    private val VIDEO = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "flv", "ts"
    )
    private val AUDIO = setOf(
        "mp3", "flac", "ogg", "oga", "opus", "m4a", "aac", "wav", "wma", "amr", "mid"
    )

    /** Built-in viewer for [fileName], or null when no viewer claims it. */
    fun of(fileName: String): ViewerKind? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty() || ext == fileName.lowercase()) return null
        return when {
            ext in IMAGE -> ViewerKind.IMAGE
            ext in TEXT -> ViewerKind.TEXT
            ext in VIDEO || ext in AUDIO -> ViewerKind.MEDIA
            ext == "pdf" -> ViewerKind.PDF
            else -> null
        }
    }

    fun isTextFile(fileName: String): Boolean = of(fileName) == ViewerKind.TEXT
}
