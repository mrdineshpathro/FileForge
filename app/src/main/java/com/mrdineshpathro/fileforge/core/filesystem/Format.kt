package com.mrdineshpathro.fileforge.core.filesystem

import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object FileSizeFormatter {
    private val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")
    private val format = DecimalFormat("#.##")

    fun format(bytes: Long): String {
        if (bytes <= 0) return if (bytes == 0L) "0 B" else format.format(bytes) + " B"
        val digit = (log10(bytes.toDouble()) / 3).toInt().coerceAtMost(units.size - 1)
        val value = bytes / 1000.0.pow(digit)
        return format.format(value) + " " + units[digit]
    }

    fun formatSpeed(bytesPerSecond: Long): String = format(bytesPerSecond) + "/s"

    fun formatDuration(millis: Long): String {
        if (millis <= 0) return "—"
        val totalSeconds = millis / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return when {
            h > 0 -> String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            else -> String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatDate(timestamp: Long): String {
        if (timestamp <= 0) return "—"
        return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(timestamp))
    }

    fun formatRelative(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        if (timestamp <= 0) return "—"
        val diff = now - timestamp
        return when {
            diff < 60_000 -> "Just now"
            diff < 3_600_000 -> "${diff / 60_000} min ago"
            diff < 86_400_000 -> "${diff / 3_600_000} h ago"
            diff < 7 * 86_400_000 -> "${diff / 86_400_000} d ago"
            else -> formatDate(timestamp)
        }
    }
}

object Hashing {
    fun sha256(file: java.io.File, bufferSize: Int = 64 * 1024, shouldCancel: () -> Boolean = { false }): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(bufferSize)
        java.io.FileInputStream(file).use { input ->
            while (true) {
                if (shouldCancel()) throw com.mrdineshpathro.fileforge.core.common.FfException.Cancelled()
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun sha256OfSigner(cert: java.security.cert.Certificate): String = sha256Hex(cert.encoded)
}
