package com.mrdineshpathro.fileforge.feature.dashboard

import com.mrdineshpathro.fileforge.BuildConfig
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrdineshpathro.fileforge.core.filesystem.FileCategory
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.database.FavoritesDao
import com.mrdineshpathro.fileforge.core.database.RecentFile
import com.mrdineshpathro.fileforge.core.database.RecentFilesDao
import com.mrdineshpathro.fileforge.core.database.TrashDao
import com.mrdineshpathro.fileforge.core.filesystem.OpProgress
import com.mrdineshpathro.fileforge.core.filesystem.OperationRunner
import com.mrdineshpathro.fileforge.core.filesystem.ScanResult
import com.mrdineshpathro.fileforge.core.filesystem.StorageAnalyzer
import com.mrdineshpathro.fileforge.core.filesystem.StorageVolumes
import com.mrdineshpathro.fileforge.core.filesystem.VolumeInfo
import com.mrdineshpathro.fileforge.core.updater.UpdateCheckOutcome
import com.mrdineshpathro.fileforge.core.updater.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUiState(
    val volumes: List<VolumeInfo> = emptyList(),
    val scanning: Boolean = false,
    val scanProgress: String? = null,
    val scan: ScanResult? = null,
    val hasFileAccess: Boolean = true,
    val favoritesCount: Int = 0,
    val trashCount: Int = 0,
    val trashBytes: Long = 0,
    val interruptedOperations: Int = 0,
    val updateDialog: UpdateCheckOutcome.Available? = null,
    val lastCheckError: String? = null,
    val installedVersion: String = ""
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val storageVolumes: StorageVolumes,
    private val analyzer: StorageAnalyzer,
    private val operationRunner: OperationRunner,
    private val updateRepository: UpdateRepository,
    private val preferences: PreferencesRepository,
    private val favoritesDao: FavoritesDao,
    private val recentFilesDao: RecentFilesDao,
    private val trashDao: TrashDao,
    @IoDispatcher private val io: CoroutineDispatcher
) : ViewModel() {

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    val recents: StateFlow<List<RecentFile>> = recentFilesDao.observeRecent(15)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val opProgress: StateFlow<OpProgress?> = operationRunner.progress

    private var scanJob: kotlinx.coroutines.Job? = null
    private var updateChecked = false

    init {
        _state.value = _state.value.copy(installedVersion = updateRepository.installedVersionName())
        refreshVolumes()
        viewModelScope.launch {
            runCatching { operationRunner.recoverInterrupted() }.onSuccess { count ->
                if (count > 0) _state.value = _state.value.copy(interruptedOperations = count)
            }
        }
        viewModelScope.launch { favoritesDao.observeCount().collect { c -> _state.value = _state.value.copy(favoritesCount = c) } }
        viewModelScope.launch { trashDao.observeCount().collect { c -> _state.value = _state.value.copy(trashCount = c) } }
        viewModelScope.launch { trashDao.observeTotalSize().collect { s -> _state.value = _state.value.copy(trashBytes = s) } }
        viewModelScope.launch { updateRepository.checkState.collect { handleCheckState(it) } }
        viewModelScope.launch { triggerStartupCheckIfNeeded() }
        viewModelScope.launch { loadCachedScan() }
    }

    private fun refreshVolumes() {
        viewModelScope.launch {
            val volumes = storageVolumes.volumes()
            _state.value = _state.value.copy(
                volumes = volumes,
                hasFileAccess = if (BuildConfig.FLAVOR == "play") {
                    storageVolumes.hasMediaReadAccess()
                } else {
                    storageVolumes.hasAllFilesAccess()
                }
            )
        }
    }

    private suspend fun loadCachedScan() {
        val primary = storageVolumes.primary()
        val cached = analyzer.cachedSnapshot(primary.root.absolutePath)
        if (cached != null) {
            _state.value = _state.value.copy(scan = cached)
        }
    }

    private suspend fun triggerStartupCheckIfNeeded() {
        if (updateChecked) return
        updateChecked = true
        val prefs = preferences.prefs.value
        if (!prefs.updateAutoCheck) return
        if (prefs.updateRemindUntil > System.currentTimeMillis()) return
        // Non-blocking: performs its own network work on the IO dispatcher.
        updateRepository.check(manual = false)
    }

    private fun handleCheckState(check: com.mrdineshpathro.fileforge.core.updater.CheckUiState) {
        val outcome = check.outcome
        when {
            outcome is UpdateCheckOutcome.Available &&
                outcome.manifest.versionCode != preferences.prefs.value.updateSkipVersionCode -> {
                _state.value = _state.value.copy(updateDialog = outcome, lastCheckError = null)
            }
            outcome is UpdateCheckOutcome.Failed && check.lastCheckAt > 0 -> {
                _state.value = _state.value.copy(
                    lastCheckError = outcome.detail ?: outcome.reason.name.replace('_', ' ')
                )
            }
        }
    }

    fun refresh() {
        refreshVolumes()
        viewModelScope.launch { loadCachedScan() }
        scanStorage()
    }

    fun scanStorage() {
        if (scanJob?.isActive == true) return
        val primary = storageVolumes.primary()
        _state.value = _state.value.copy(scanning = true, scanProgress = null)
        scanJob = viewModelScope.launch {
            try {
                val showHidden = preferences.prefs.value.showHidden
                val result = analyzer.scan(
                    root = primary.root,
                    showHidden = showHidden,
                    shouldCancel = { false },
                    onProgress = { msg -> _state.value = _state.value.copy(scanProgress = msg) }
                )
                analyzer.cacheSnapshot(primary.root.absolutePath, primary.totalBytes, primary.usableBytes, result)
                preferences.setLastCategoryScan(System.currentTimeMillis())
                _state.value = _state.value.copy(scan = result, scanning = false, scanProgress = null)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.value = _state.value.copy(scanning = false, scanProgress = null)
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(scanning = false, scanProgress = e.message)
            }
        }
    }

    fun dismissUpdateDialog() {
        _state.value = _state.value.copy(updateDialog = null)
    }

    fun skipUpdate(versionCode: Long) {
        updateRepository.skipVersion(versionCode)
        dismissUpdateDialog()
    }

    fun remindTomorrow() {
        updateRepository.remindLater(24)
        dismissUpdateDialog()
    }

    fun clearInterruptedNotice() {
        _state.value = _state.value.copy(interruptedOperations = 0)
    }

    fun categoryBytes(category: FileCategory): Long =
        _state.value.scan?.bytesFor(category) ?: 0L

    fun categoryCount(category: FileCategory): Int =
        _state.value.scan?.countFor(category) ?: 0
}
