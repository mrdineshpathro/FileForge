package com.mrdineshpathro.fileforge.core.common

import kotlinx.serialization.Serializable

/** Shared enums used across preferences, UI and file operations. */
@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED, DYNAMIC }

@Serializable
enum class AccentColor { GREEN, BLUE, PURPLE, ORANGE, TEAL, RED }

@Serializable
enum class SortKey { NAME, SIZE, EXTENSION, MODIFIED }

@Serializable
enum class ViewMode { LIST, GRID, DETAILED }

@Serializable
enum class ThumbSize { SMALL, MEDIUM, LARGE }

@Serializable
enum class ConflictPolicy { ASK, REPLACE, SKIP, KEEP_BOTH }

@Serializable
enum class UpdateChannel { STABLE, BETA }

/** Safety check for user-supplied file/folder names. */
object Names {
    private val reserved = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun isValid(name: String): Boolean {
        if (name.isBlank()) return false
        if (name == "." || name == "..") return false
        if (name.contains('/')) return false
        if (name.contains('\u0000')) return false
        if (name.length > 255) return false
        if (name.trim() != name) return false
        if (name.substringBefore('.').uppercase() in reserved) return false
        return true
    }

    /** Returns a non-colliding name like "report (1).pdf". */
    fun uniqueName(base: String, exists: (String) -> Boolean): String {
        if (!exists(base)) return base
        val dot = base.lastIndexOf('.')
        val stem = if (dot > 0) base.substring(0, dot) else base
        val ext = if (dot > 0) base.substring(dot) else ""
        var i = 1
        while (i < 10_000) {
            val candidate = "$stem ($i)$ext"
            if (!exists(candidate)) return candidate
            i++
        }
        return "$stem (${System.currentTimeMillis()})$ext"
    }
}
