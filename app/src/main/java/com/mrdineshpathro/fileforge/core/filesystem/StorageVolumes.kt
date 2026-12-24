package com.mrdineshpathro.fileforge.core.filesystem

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class VolumeInfo(
    val id: String,
    val name: String,
    val root: File,
    val isPrimary: Boolean,
    val isRemovable: Boolean
) {
    val totalBytes: Long get() = runCatching { StatFs(root.absolutePath).totalBytes }.getOrDefault(0L)
    val usableBytes: Long get() = runCatching { StatFs(root.absolutePath).availableBytes }.getOrDefault(0L)
}

/**
 * Enumerates mounted storage volumes (internal, SD card, USB OTG) using the
 * public StorageManager API with a conservative fallback for API 26-29.
 */
@Singleton
class StorageVolumes @Inject constructor(
    @ApplicationContext private val context: Context
) {

    @Suppress("DEPRECATION")
    fun volumes(): List<VolumeInfo> {
        val result = ArrayList<VolumeInfo>()
        val manager = context.getSystemService(StorageManager::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && manager != null) {
            for (volume in manager.storageVolumes) {
                val dir = volumeDirectory(volume) ?: continue
                result += VolumeInfo(
                    id = volume.uuid ?: dir.absolutePath,
                    name = volumeName(volume, dir),
                    root = dir,
                    isPrimary = volume.isPrimary,
                    isRemovable = volume.isRemovable
                )
            }
        }

        if (result.isEmpty()) {
            // API 26-29 fallback: primary external storage plus /storage/* volumes.
            val primary = Environment.getExternalStorageDirectory()
            result += VolumeInfo(
                id = "primary",
                name = "Internal storage",
                root = primary,
                isPrimary = true,
                isRemovable = false
            )
            val storageRoot = File("/storage")
            val known = result.map { it.root.absolutePath }.toMutableSet()
            storageRoot.listFiles()?.forEach { candidate ->
                if (candidate.name == "emulated" || candidate.name == "self") return@forEach
                if (candidate.absolutePath in known) return@forEach
                if (!candidate.isDirectory || !candidate.canRead()) return@forEach
                result += VolumeInfo(
                    id = candidate.name,
                    name = if (candidate.name.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}"))) {
                        "SD card ${candidate.name}"
                    } else {
                        "USB storage"
                    },
                    root = candidate,
                    isPrimary = false,
                    isRemovable = true
                )
            }
        }
        return result
    }

    fun primary(): VolumeInfo = volumes().firstOrNull { it.isPrimary }
        ?: VolumeInfo(
            id = "primary",
            name = "Internal storage",
            root = Environment.getExternalStorageDirectory(),
            isPrimary = true,
            isRemovable = false
        )

    /** Finds the volume that contains [path]. */
    fun volumeFor(path: String): VolumeInfo {
        val normalized = path.trimEnd('/')
        return volumes()
            .filter { normalized == it.root.absolutePath || normalized.startsWith(it.root.absolutePath + "/") }
            .maxByOrNull { it.root.absolutePath.length }
            ?: primary()
    }

    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** Play flavor: granular media-read permission state (runtime granted). */
    fun hasMediaReadAccess(): Boolean {
        val perms = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO",
                "android.permission.READ_MEDIA_AUDIO"
            )
        } else {
            @Suppress("DEPRECATION")
            arrayOf("android.permission.READ_EXTERNAL_STORAGE")
        }
        return perms.all {
            context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    @Suppress("DEPRECATION")
    private fun volumeDirectory(volume: StorageVolume): File? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volume.directory
        } else {
            null
        }
    }.getOrNull()

    private fun volumeName(volume: StorageVolume, dir: File): String {
        val label = volume.toString().substringAfter("StorageVolume:", "").trim()
        return when {
            volume.isPrimary -> "Internal storage"
            label.isNotEmpty() && !label.startsWith("[") -> label
            dir.name.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) -> "SD card ${dir.name}"
            else -> "USB storage ${dir.name}"
        }
    }
}
