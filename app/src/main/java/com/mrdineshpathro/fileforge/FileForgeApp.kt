package com.mrdineshpathro.fileforge

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.content.getSystemService
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.updater.UpdateNotifications
import com.mrdineshpathro.fileforge.core.updater.UpdateScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class FileForgeApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var preferences: PreferencesRepository

    @Inject
    lateinit var updateScheduler: UpdateScheduler

    @Inject
    lateinit var appScope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        appScope.launch {
            val prefs = preferences.prefs.first()
            if (prefs.updateAutoCheck) {
                updateScheduler.schedule(this@FileForgeApp, prefs.updateIntervalHours)
            } else {
                updateScheduler.cancel(this@FileForgeApp)
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService<NotificationManager>() ?: return
            manager.createNotificationChannel(
                NotificationChannel(
                    UpdateNotifications.CHANNEL_ID,
                    getString(R.string.channel_updates_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = getString(R.string.channel_updates_desc)
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    UpdateNotifications.OPERATIONS_CHANNEL_ID,
                    getString(R.string.channel_operations_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.channel_operations_desc)
                }
            )
        }
    }
}
