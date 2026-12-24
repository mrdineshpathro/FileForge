package com.mrdineshpathro.fileforge.core.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Independent APK verification performed before installation:
 * package name, version code, signing certificate (compared against the
 * currently installed FileForge certificate — the trust anchor) and Android
 * version compatibility. Any mismatch rejects the file.
 */
@Singleton
class ApkVerifier @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun verify(apkFile: File, expectedVersionCode: Long, expectedPackageName: String): VerificationOutcome {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return VerificationOutcome.Rejected("Downloaded file is missing or empty")
        }
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive: PackageInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return VerificationOutcome.Rejected("Android could not parse this APK")

        if (archive.packageName != expectedPackageName) {
            return VerificationOutcome.Rejected("Package name mismatch (${archive.packageName})")
        }

        val archiveVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        if (archiveVersion != expectedVersionCode) {
            return VerificationOutcome.Rejected("Version code mismatch (expected $expectedVersionCode, got $archiveVersion)")
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return VerificationOutcome.Rejected("Android version not supported")
        }
        val minSdk = archive.applicationInfo?.minSdkVersion ?: 0
        if (minSdk > Build.VERSION.SDK_INT) {
            return VerificationOutcome.Rejected("APK requires a newer Android version")
        }

        val archiveCert = firstSignerDigest(archive)
            ?: return VerificationOutcome.Rejected("APK has no signing certificate")
        val installedCert = installedSignerDigest()
            ?: return VerificationOutcome.Rejected("Could not read the installed application certificate")
        if (!archiveCert.equals(installedCert, ignoreCase = true)) {
            return VerificationOutcome.Rejected("APK signing certificate does not match the installed application")
        }

        val versionName = archive.versionName ?: ""
        return VerificationOutcome.Verified(versionCode = archiveVersion, versionName = versionName)
    }

    private fun installedSignerDigest(): String? {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return null
        return firstSignerDigest(info)
    }

    @Suppress("DEPRECATION")
    private fun firstSignerDigest(info: PackageInfo): String? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        val signature = signatures?.firstOrNull() ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
        return digest.joinToString("") { "%02X".format(it) }
    }
}
