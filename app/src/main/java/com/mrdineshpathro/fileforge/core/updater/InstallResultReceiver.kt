package com.mrdineshpathro.fileforge.core.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

/**
 * Receives PackageInstaller session status for self-updates (GitHub build).
 * Registered only in the `github` flavor manifest.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android asks the user to confirm; launch the confirmation intent.
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                UpdateNotifications.notifyInstallResult(
                    context,
                    success = true,
                    message = "Restart FileForge to finish setting up the update."
                )
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                UpdateNotifications.notifyInstallResult(
                    context,
                    success = false,
                    message = "Installation was cancelled."
                )
            }
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?: "System reported an installation error."
                UpdateNotifications.notifyInstallResult(
                    context,
                    success = false,
                    message = message.take(200)
                )
            }
        }
    }
}
