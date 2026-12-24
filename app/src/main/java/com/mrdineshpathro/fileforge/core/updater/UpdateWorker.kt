package com.mrdineshpathro.fileforge.core.updater

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class UpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: UpdateRepository,
    private val preferences: PreferencesRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = preferences.prefs.first()
        if (!prefs.updateAutoCheck) return Result.success()

        return when (val outcome = repository.check(manual = false)) {
            is UpdateCheckOutcome.Available -> {
                if (prefs.updateNotify) {
                    UpdateNotifications.notifyUpdateAvailable(
                        applicationContext,
                        currentVersion = repository.installedVersionName(),
                        newVersion = outcome.manifest.versionName
                    )
                }
                if (prefs.updateAutoDownload && downloadAllowed(prefs)) {
                    repository.startDownload(
                        outcome.apkAsset,
                        outcome.manifest.versionName,
                        outcome.manifest.versionCode
                    )
                }
                Result.success()
            }
            is UpdateCheckOutcome.UpToDate, is UpdateCheckOutcome.NotModified -> Result.success()
            is UpdateCheckOutcome.Failed -> when (outcome.reason) {
                UpdateCheckOutcome.Failed.Reason.NO_NETWORK ->
                    if (runAttemptCount < 3) Result.retry() else Result.success()
                UpdateCheckOutcome.Failed.Reason.RATE_LIMITED,
                UpdateCheckOutcome.Failed.Reason.RATE_LIMITED_RETRY ->
                    Result.retry()
                else -> Result.success() // Never claim "up to date"; state is recorded as ERROR.
            }
        }
    }

    private fun downloadAllowed(prefs: com.mrdineshpathro.fileforge.core.datastore.AppPrefs): Boolean {
        if (!prefs.updateWifiOnly) return true
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
    }
}
