package com.mrdineshpathro.fileforge.feature.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.common.UpdateChannel
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.filesystem.FileSizeFormatter
import com.mrdineshpathro.fileforge.core.updater.CheckPhase
import com.mrdineshpathro.fileforge.core.updater.DownloadUiState
import com.mrdineshpathro.fileforge.core.updater.UpdateCheckOutcome
import com.mrdineshpathro.fileforge.core.updater.UpdateEvent
import com.mrdineshpathro.fileforge.core.updater.UpdateRepository
import com.mrdineshpathro.fileforge.core.updater.UpdateScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val preferences: PreferencesRepository,
    private val scheduler: UpdateScheduler,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    @IoDispatcher private val io: CoroutineDispatcher
) : ViewModel() {

    val checkState = repository.checkState
    val downloadState = repository.downloadState
    val events = repository.events
    val prefs = preferences.prefs

    fun check() {
        viewModelScope.launch { repository.check(manual = true) }
    }

    fun download() {
        val outcome = checkState.value.outcome as? UpdateCheckOutcome.Available ?: return
        repository.startDownload(outcome.apkAsset, outcome.manifest.versionName, outcome.manifest.versionCode)
    }

    fun cancelDownload() = repository.cancelDownload()

    fun install() {
        val ready = downloadState.value as? DownloadUiState.Ready ?: return
        repository.requestInstall(ready.path)
    }

    fun requestInstallPermission() = repository.openInstallPermissionSettings()

    fun skipVersion() {
        val outcome = checkState.value.outcome as? UpdateCheckOutcome.Available ?: return
        repository.skipVersion(outcome.manifest.versionCode)
    }

    fun remindLater() = repository.remindLater(24)

    fun discardDownload() = repository.discardDownload()

    fun setAutoCheck(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUpdateAutoCheck(enabled)
            if (enabled) scheduler.schedule(context, preferences.prefs.value.updateIntervalHours)
            else scheduler.cancel(context)
        }
    }

    fun setInterval(hours: Int) {
        viewModelScope.launch {
            preferences.setIntervalHours(hours)
            if (preferences.prefs.value.updateAutoCheck) scheduler.schedule(context, hours)
        }
    }

    fun setAutoDownload(enabled: Boolean) = viewModelScope.launch { preferences.setAutoDownload(enabled) }
    fun setWifiOnly(enabled: Boolean) = viewModelScope.launch { preferences.setWifiOnly(enabled) }
    fun setNotify(enabled: Boolean) = viewModelScope.launch { preferences.setNotify(enabled) }
    fun setChannel(channel: UpdateChannel) = viewModelScope.launch { preferences.setChannel(channel) }

    fun currentVersion(): String = repository.installedVersionName()
    fun canInstall(): Boolean = repository.canInstallUpdates
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    navController: NavController,
    viewModel: UpdateViewModel = hiltViewModel()
) {
    val check by viewModel.checkState.collectAsState()
    val download by viewModel.downloadState.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        if (check.phase == CheckPhase.IDLE) viewModel.check()
        viewModel.events.collect { event ->
            when (event) {
                is UpdateEvent.RequestInstallPermission -> viewModel.requestInstallPermission()
                is UpdateEvent.Message -> Unit // surfaced through state below
                else -> Unit
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Software update") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Status card
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Update status", style = MaterialTheme.typography.titleMedium)
                    }
                    Text("Installed version: ${viewModel.currentVersion()}", style = MaterialTheme.typography.bodyMedium)
                    when (val outcome = check.outcome) {
                        is UpdateCheckOutcome.Available -> {
                            Text(
                                "Latest version: ${outcome.manifest.versionName} (available)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Released: ${outcome.manifest.releaseDate.ifBlank { outcome.publishedAt ?: "unknown" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is UpdateCheckOutcome.UpToDate -> Text(
                            "You are up to date.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        is UpdateCheckOutcome.NotModified -> Text(
                            "Using cached result from ${FileSizeFormatter.formatDate(check.lastCheckAt)}.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        is UpdateCheckOutcome.Failed -> Text(
                            "Update check failed: ${outcome.detail ?: outcome.reason.name}. " +
                                "FileForge keeps working — no update status is assumed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        null -> if (check.phase == CheckPhase.CHECKING) {
                            Text("Checking for updates…", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text("Not checked yet.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (check.lastCheckAt > 0) {
                        Text(
                            "Last check: ${FileSizeFormatter.formatDate(check.lastCheckAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = viewModel::check, enabled = check.phase != CheckPhase.CHECKING) {
                            Text(if (check.phase == CheckPhase.CHECKING) "Checking…" else "Check for updates")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/mrdineshpathro/FileForge/releases")
                                )
                                runCatching { context.startActivity(intent) }
                            }
                        ) { Text("Releases page") }
                    }
                }
            }

            // Download card
            when (val d = download) {
                is DownloadUiState.Running -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Downloading update…", style = MaterialTheme.typography.titleSmall)
                        LinearProgressIndicator(
                            progress = {
                                if (d.total > 0) d.bytes.toFloat() / d.total else 0f
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "${FileSizeFormatter.format(d.bytes)} / " +
                                (if (d.total > 0) FileSizeFormatter.format(d.total) else "?") +
                                " · ${FileSizeFormatter.formatSpeed(d.speedPerSecond)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = viewModel::cancelDownload) { Text("Cancel") }
                        }
                    }
                }
                is DownloadUiState.Verifying -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Verifying download (size, SHA-256, signature)…", style = MaterialTheme.typography.titleSmall)
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
                is DownloadUiState.Ready -> Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Verified: FileForge ${d.versionName} ready to install",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Android will show its normal installation confirmation.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::install) { Text("Install now") }
                            TextButton(onClick = viewModel::discardDownload) { Text("Discard") }
                        }
                    }
                }
                is DownloadUiState.Failed -> Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Download failed: ${d.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::download) { Text("Retry") }
                            TextButton(onClick = viewModel::discardDownload) { Text("Dismiss") }
                        }
                    }
                }
                null -> {
                    val available = check.outcome as? UpdateCheckOutcome.Available
                    if (available != null && viewModel.canInstall()) {
                        Button(onClick = viewModel::download) {
                            Text("Download ${available.manifest.versionName}")
                        }
                    }
                    if (available != null && !viewModel.canInstall()) {
                        Text(
                            "This Play build receives updates through Google Play.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Release notes
            val available = check.outcome as? UpdateCheckOutcome.Available
            if (available != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("What's new", style = MaterialTheme.typography.titleSmall)
                        val notes = available.manifest.releaseNotes
                        if (notes.isEmpty()) {
                            Text(
                                available.releaseNotes?.take(1200) ?: "See the GitHub release page for notes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            notes.forEach { note ->
                                Text("• $note", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = viewModel::skipVersion) { Text("Skip this version") }
                            TextButton(onClick = viewModel::remindLater) { Text("Remind tomorrow") }
                        }
                    }
                }
            }

            // Settings (section 20.7)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Update settings", style = MaterialTheme.typography.titleSmall)
                    SettingSwitch("Check automatically", prefs.updateAutoCheck, viewModel::setAutoCheck)
                    SettingSwitch("Download automatically", prefs.updateAutoDownload, viewModel::setAutoDownload)
                    SettingSwitch("Wi-Fi only downloads", prefs.updateWifiOnly, viewModel::setWifiOnly)
                    SettingSwitch("Notify when available", prefs.updateNotify, viewModel::setNotify)

                    Text(
                        "Check interval",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf(6, 12, 24, 168).forEachIndexed { i, hours ->
                            SegmentedButton(
                                selected = prefs.updateIntervalHours == hours,
                                onClick = { viewModel.setInterval(hours) },
                                shape = SegmentedButtonDefaults.itemShape(4, i)
                            ) { Text(if (hours == 168) "Weekly" else "$hours h") }
                        }
                    }

                    Text(
                        "Release channel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        UpdateChannel.entries.forEachIndexed { i, channel ->
                            SegmentedButton(
                                selected = prefs.updateChannel == channel,
                                onClick = { viewModel.setChannel(channel) },
                                shape = SegmentedButtonDefaults.itemShape(UpdateChannel.entries.size, i)
                            ) { Text(channel.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                        }
                    }
                    Text(
                        "Beta channel includes pre-release versions and may be less stable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            Text(
                "Checks contact only api.github.com for public release metadata. " +
                    "No credentials are embedded in the APK. Every downloaded update is verified " +
                    "(manifest signature, SHA-256, package name, version code, signing certificate) " +
                    "before Android's install prompt appears.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(0.dp))
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
