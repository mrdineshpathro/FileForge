package com.mrdineshpathro.fileforge.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.mrdineshpathro.fileforge.core.common.AccentColor
import com.mrdineshpathro.fileforge.core.common.ConflictPolicy
import com.mrdineshpathro.fileforge.core.common.SortKey
import com.mrdineshpathro.fileforge.core.common.ThemeMode
import com.mrdineshpathro.fileforge.core.common.ThumbSize
import com.mrdineshpathro.fileforge.core.common.ViewMode
import com.mrdineshpathro.fileforge.core.datastore.AppPrefs
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.ui.components.SectionHeader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val preferences: PreferencesRepository,
    private val updateScheduler: com.mrdineshpathro.fileforge.core.updater.UpdateScheduler,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : ViewModel() {

    val prefs = preferences.prefs

    fun set(block: suspend PreferencesRepository.() -> Unit) {
        viewModelScope.launch { preferences.block() }
    }

    fun setAutoCheck(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUpdateAutoCheck(enabled)
            if (enabled) {
                updateScheduler.schedule(context, preferences.prefs.value.updateIntervalHours)
            } else {
                updateScheduler.cancel(context)
            }
        }
    }

    fun setInterval(hours: Int) {
        viewModelScope.launch {
            preferences.setIntervalHours(hours)
            if (preferences.prefs.value.updateAutoCheck) {
                updateScheduler.schedule(context, hours)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.prefs.collectAsState()
    val p = prefs

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
        ) {
            SectionHeader("General")
            SwitchRow("Show hidden files", p.showHidden) {
                viewModel.set { setShowHidden(it) }
            }
            SwitchRow("Confirm before deleting", p.confirmDelete) {
                viewModel.set { setConfirmDelete(it) }
            }
            OptionsRow("Default view") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ViewMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = p.defaultView == mode,
                            onClick = { viewModel.set { setDefaultView(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(ViewMode.entries.size, i)
                        ) { Text(mode.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                    }
                }
            }
            OptionsRow("Default sort") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SortKey.entries.forEachIndexed { i, key ->
                        SegmentedButton(
                            selected = p.defaultSort == key,
                            onClick = { viewModel.set { setDefaultSort(key) } },
                            shape = SegmentedButtonDefaults.itemShape(SortKey.entries.size, i)
                        ) { Text(key.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Appearance")
            OptionsRow("Theme") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = p.themeMode == mode,
                            onClick = { viewModel.set { setThemeMode(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(ThemeMode.entries.size, i)
                        ) { Text(themeLabel(mode)) }
                    }
                }
            }
            OptionsRow("Accent colour") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccentColor.entries.forEach { accent ->
                        Box(
                            Modifier
                                .size(36.dp)
                                .background(accentColor(accent), CircleShape)
                                .clickable { viewModel.set { setAccent(accent) } },
                            contentAlignment = Alignment.Center
                        ) {
                            if (p.accentColor == accent) {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .background(Color.White, CircleShape)
                                )
                            }
                        }
                    }
                }
            }
            OptionsRow("Grid thumbnail size") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThumbSize.entries.forEachIndexed { i, size ->
                        SegmentedButton(
                            selected = p.gridThumbSize == size,
                            onClick = { viewModel.set { setThumbSize(size) } },
                            shape = SegmentedButtonDefaults.itemShape(ThumbSize.entries.size, i)
                        ) { Text(size.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                    }
                }
            }
            SwitchRow("Animations", p.animations) { viewModel.set { setAnimations(it) } }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("File operations")
            OptionsRow("Conflict policy") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ConflictPolicy.entries.forEachIndexed { i, policy ->
                        SegmentedButton(
                            selected = p.conflictPolicy == policy,
                            onClick = { viewModel.set { setConflictPolicy(policy) } },
                            shape = SegmentedButtonDefaults.itemShape(ConflictPolicy.entries.size, i)
                        ) { Text(policyLabel(policy)) }
                    }
                }
            }
            OptionsRow("Recycle bin retention") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(7, 15, 30, 60, -1).forEachIndexed { i, days ->
                        SegmentedButton(
                            selected = p.trashRetentionDays == days,
                            onClick = { viewModel.set { setTrashRetentionDays(days) } },
                            shape = SegmentedButtonDefaults.itemShape(5, i)
                        ) { Text(if (days == -1) "Never" else "$days d") }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Privacy & security")
            SwitchRow("Screenshot protection (secure windows)", p.screenshotProtection) {
                viewModel.set { setScreenshotProtection(it) }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("Software update")
            SwitchRow("Check for updates automatically", p.updateAutoCheck) {
                viewModel.setAutoCheck(it)
            }
            SwitchRow("Download over Wi-Fi only", p.updateWifiOnly) { viewModel.set { setWifiOnly(it) } }
            SwitchRow("Notify when updates are available", p.updateNotify) { viewModel.set { setNotify(it) } }
            OptionsRow("Check interval") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(6, 12, 24, 168).forEachIndexed { i, hours ->
                        SegmentedButton(
                            selected = p.updateIntervalHours == hours,
                            onClick = { viewModel.setInterval(hours) },
                            shape = SegmentedButtonDefaults.itemShape(4, i)
                        ) { Text(if (hours == 168) "Weekly" else "$hours h") }
                    }
                }
            }
            OptionsRow("Release channel") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    com.mrdineshpathro.fileforge.core.common.UpdateChannel.entries.forEachIndexed { i, ch ->
                        SegmentedButton(
                            selected = p.updateChannel == ch,
                            onClick = { viewModel.set { setChannel(ch) } },
                            shape = SegmentedButtonDefaults.itemShape(2, i)
                        ) { Text(ch.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { navController.navigate(com.mrdineshpathro.fileforge.ui.navigation.Routes.UPDATE) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Open software update screen", Modifier.weight(1f))
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionHeader("About")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { navController.navigate(com.mrdineshpathro.fileforge.ui.navigation.Routes.ABOUT) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("About FileForge", Modifier.weight(1f))
            }

            Spacer(Modifier.size(24.dp))
        }
    }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
    ThemeMode.AMOLED -> "AMOLED"
    ThemeMode.DYNAMIC -> "Dynamic"
}

private fun policyLabel(policy: ConflictPolicy): String = when (policy) {
    ConflictPolicy.ASK -> "Ask"
    ConflictPolicy.REPLACE -> "Replace"
    ConflictPolicy.SKIP -> "Skip"
    ConflictPolicy.KEEP_BOTH -> "Both"
}

private fun accentColor(accent: AccentColor): Color = when (accent) {
    AccentColor.GREEN -> Color(0xFF00E5A0)
    AccentColor.BLUE -> Color(0xFF00B4FF)
    AccentColor.PURPLE -> Color(0xFFB47CFF)
    AccentColor.ORANGE -> Color(0xFFFFB020)
    AccentColor.TEAL -> Color(0xFF26A69A)
    AccentColor.RED -> Color(0xFFFF5252)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun OptionsRow(label: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.size(8.dp))
        content()
        Spacer(Modifier.size(8.dp))
    }
}
