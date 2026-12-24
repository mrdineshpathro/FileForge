package com.mrdineshpathro.fileforge.core.common

import java.io.IOException
import java.io.FileNotFoundException

/** Central application error hierarchy. Every failed operation surfaces one of these. */
sealed class FfException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class PermissionDenied(val path: String? = null) :
        FfException(if (path != null) "Permission denied: $path" else "Permission denied")

    class NotFound(val path: String) : FfException("Not found: $path")
    class AlreadyExists(val path: String) : FfException("Already exists: $path")
    class InvalidName(val name: String) : FfException("Invalid name: \"$name\"")
    class StorageUnavailable(val path: String) : FfException("Storage unavailable: $path")
    class InsufficientSpace(val neededBytes: Long, val availableBytes: Long) :
        FfException("Not enough space (need $neededBytes, have $availableBytes)")

    class InvalidOperation(detail: String) : FfException(detail)
    class NotSupported(detail: String) : FfException(detail)
    class Cancelled : FfException("Operation cancelled")
    class IoFailure(cause: Throwable) : FfException("I/O error: ${cause.message}", cause)
}

/** Maps any throwable to a short, user-facing message. */
fun Throwable.toUserMessage(): String = when (this) {
    is FfException -> message ?: "Operation failed"
    is SecurityException -> "Permission denied"
    is FileNotFoundException -> "File not found"
    is IOException -> if (message?.contains("ENOSPC") == true) {
        "Not enough storage space"
    } else {
        "Storage error: ${message ?: "I/O failure"}"
    }
    else -> message ?: "Unexpected error"
}
