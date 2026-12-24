package com.mrdineshpathro.fileforge.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Flavor-provided installation entry point.
 *  - `github` build: hands the verified APK to Android's PackageInstaller.
 *  - `play` build: self-update is intentionally unavailable; Google Play
 *    delivers updates (see UPDATING.md).
 */
interface UpdateInstaller {
    /** True when this distribution can install updates itself. */
    fun canInstall(): Boolean

    /** Starts the system installation flow for a verified APK. */
    fun install(apkFile: File): Result<Unit>

    /** True when the user has granted "install unknown apps" for this source. */
    fun hasInstallPermission(): Boolean

    /** Opens the per-app "install unknown apps" settings screen (user gesture required). */
    fun requestInstallPermission()
}

/** Shared helpers for both flavors. */
object InstallIntents {
    fun unknownSourcesSettings(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            @Suppress("DEPRECATION")
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }

    fun allFilesAccessSettings(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            @Suppress("DEPRECATION")
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        }
}

@Singleton
class PlayUpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) : UpdateInstaller {
    override fun canInstall(): Boolean = false
    override fun install(apkFile: File): Result<Unit> =
        Result.failure(UnsupportedOperationException("Play builds receive updates through Google Play"))
    override fun hasInstallPermission(): Boolean = true
    override fun requestInstallPermission() = Unit
}
