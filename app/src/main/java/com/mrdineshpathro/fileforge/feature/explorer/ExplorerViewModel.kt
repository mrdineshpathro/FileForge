package com.mrdineshpathro.fileforge.feature.explorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrdineshpathro.fileforge.core.common.ConflictPolicy
import com.mrdineshpathro.fileforge.core.common.FfException
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.common.Names
import com.mrdineshpathro.fileforge.core.filesystem.BatchRenamer
import com.mrdineshpathro.fileforge.core.filesystem.RenameSpec
import com.mrdineshpathro.fileforge.core.filesystem.SortConfig
import com.mrdineshpathro.fileforge.core.common.toUserMessage
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.database.FavoriteFile
import com.mrdineshpathro.fileforge.core.database.FavoritesDao
import com.mrdineshpathro.fileforge.core.database.RecentFile
import com.mrdineshpathro.fileforge.core.database.RecentFilesDao
import com.mrdineshpathro.fileforge.core.filesystem.ConflictRequest
import com.mrdineshpathro.fileforge.core.filesystem.FsEntry
import com.mrdineshpathro.fileforge.core.filesystem.FileScanner
import com.mrdineshpathro.fileforge.core.filesystem.FileTree
import com.mrdineshpathro.fileforge.core.filesystem.OpProgress
import com.mrdineshpathro.fileforge.core.filesystem.OperationRunner
import com.mrdineshpathro.fileforge.core.filesystem.StorageVolumes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class ClipboardMode { COPY, CUT }

sealed interface ExplorerEvent {
    data class ShowMessage(val text: String) : ExplorerEvent
    data class OpenFile(val path: String) : ExplorerEvent
    data class OpenViewer(val path: String) : ExplorerEvent
    data class ShareFiles(val paths: List<String>) : ExplorerEvent
    data object SelectionCleared : ExplorerEvent
}

sealed interface ExplorerDialog {
    data object NewFolder : ExplorerDialog
    data object NewFile : ExplorerDialog
    data class DeleteConfirm(val entries: List<FsEntry>) : ExplorerDialog
    data class BatchRename(val entries: List<FsEntry>) : ExplorerDialog
    data class Properties(val entry: FsEntry) : ExplorerDialog
    data object Sort : ExplorerDialog
    data class Conflict(val request: ConflictRequest) : ExplorerDialog
    data class TextInput(
        val title: String,
        val initialValue: String,
        val isEdit: Boolean,
        val onSubmit: (String) -> Unit
    ) : ExplorerDialog
}

data class TabSnapshot(
    val path: String = "",
    val history: List<String> = emptyList(),
    val forward: List<String> = emptyList()
)

data class ExplorerUiState(
    val tabs: List<TabSnapshot> = listOf(TabSnapshot()),
    val activeTab: Int = 0,
    val currentPath: String = "", 
    val entries: List<FsEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val selection: Set<String> = emptySet(),
    val selectionMode: Boolean = false,
    val sort: SortConfig = SortConfig(),
    val showHidden: Boolean = false,
    val viewMode: com.mrdineshpathro.fileforge.core.common.ViewMode =
        com.mrdineshpathro.fileforge.core.common.ViewMode.LIST,
    val thumbSize: com.mrdineshpathro.fileforge.core.common.ThumbSize =
        com.mrdineshpathro.fileforge.core.common.ThumbSize.MEDIUM,
    val history: List<String> = emptyList(),
    val forward: List<String> = emptyList(),
    val clipboard: ClipboardMode? = null,
    val clipboardCount: Int = 0,
    val destPickMode: Boolean = false,
    val dialog: ExplorerDialog? = null,
    val opProgress: OpProgress? = null,
    val folderSizeLoading: String? = null
) {
    /** Copies the active tab's navigation state into the tab list. */
    fun withSnapshot(): ExplorerUiState = copy(
        tabs = tabs.mapIndexed { i, tab ->
            if (i == activeTab) TabSnapshot(currentPath, history, forward) else tab
        }
    )
}

@HiltViewModel
class ExplorerViewModel @Inject constructor(
    private val operationRunner: OperationRunner,
    private val storageVolumes: StorageVolumes,
    private val preferences: PreferencesRepository,
    private val favoritesDao: FavoritesDao,
    private val recentFilesDao: RecentFilesDao,
    @IoDispatcher private val io: CoroutineDispatcher
) : ViewModel() {

    private val _state = MutableStateFlow(ExplorerUiState())
    val state: StateFlow<ExplorerUiState> = _state.asStateFlow()

    private val _events = Channel<ExplorerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var listJob: Job? = null

    init {
        viewModelScope.launch {
            operationRunner.progress.collect { p -> _state.update { it.copy(opProgress = p) } }
        }
        viewModelScope.launch {
            operationRunner.conflict.collect { c ->
                if (c != null) _state.update { it.copy(dialog = ExplorerDialog.Conflict(c)) }
            }
        }
        viewModelScope.launch {
            preferences.prefs.collect { prefs ->
                val rootPath = if (prefs.startupFolder.isNotBlank() && File(prefs.startupFolder).isDirectory) {
                    prefs.startupFolder
                } else {
                    storageVolumes.primary().root.absolutePath
                }
                val target = _state.value.currentPath.ifBlank {
                    if (_state.value.history.isEmpty()) rootPath else null
                }
                _state.update { s ->
                    s.copy(
                        sort = SortConfig(prefs.defaultSort, prefs.sortDescending, prefs.foldersFirst),
                        showHidden = prefs.showHidden,
                        viewMode = prefs.defaultView,
                        thumbSize = prefs.gridThumbSize
                    )
                }
                val current = _state.value
                if (target != null && target != current.currentPath) {
                    navigate(target, pushHistory = false)
                } else if (current.entries.isEmpty() && current.currentPath.isNotBlank()) {
                    loadEntries()
                }
            }
        }
    }

    // ------------------------------------------------------------- navigation

    fun navigate(path: String, pushHistory: Boolean = true) {
        val dir = File(path)
        if (!dir.exists()) {
            _state.update { it.copy(error = "Path no longer exists: $path") }
            return
        }
        _state.update { current ->
            val history = if (pushHistory && current.currentPath.isNotBlank()) {
                current.history + current.currentPath
            } else {
                current.history
            }
            current.copy(
                currentPath = path,
                history = history,
                forward = if (pushHistory) emptyList() else current.forward,
                selection = emptySet(),
                selectionMode = false,
                destPickMode = current.destPickMode,
                error = null
            ).withSnapshot()
        }
        loadEntries()
    }

    fun goBack(): Boolean {
        val s = _state.value
        if (s.history.isEmpty()) return false
        val previous = s.history.last()
        _state.update {
            it.copy(
                currentPath = previous,
                history = it.history.dropLast(1),
                forward = it.forward + it.currentPath,
                selection = emptySet(),
                selectionMode = false
            ).withSnapshot()
        }
        loadEntries()
        return true
    }

    fun goForward() {
        val s = _state.value
        if (s.forward.isEmpty()) return
        val next = s.forward.last()
        _state.update {
            it.copy(
                currentPath = next,
                history = it.history + it.currentPath,
                forward = it.forward.dropLast(1),
                selection = emptySet(),
                selectionMode = false
            ).withSnapshot()
        }
        loadEntries()
    }

    fun goUp() {
        val parent = File(_state.value.currentPath).parent ?: return
        if (parent == _state.value.currentPath) return
        navigate(parent)
    }

    // ------------------------------------------------------------------- tabs

    fun addTab() {
        _state.update { s ->
            val snapped = s.withSnapshot()
            val tabs = snapped.tabs + TabSnapshot(path = snapped.currentPath)
            snapped.copy(
                tabs = tabs,
                activeTab = tabs.lastIndex,
                selection = emptySet(),
                selectionMode = false,
                error = null
            )
        }
        loadEntries()
    }

    fun switchTab(index: Int) {
        _state.update { s ->
            if (index == s.activeTab || index !in s.tabs.indices) return@update s
            val tab = s.tabs[index]
            s.withSnapshot().copy(
                activeTab = index,
                currentPath = tab.path,
                history = tab.history,
                forward = tab.forward,
                selection = emptySet(),
                selectionMode = false,
                error = null
            )
        }
        loadEntries()
    }

    fun closeTab(index: Int) {
        _state.update { s ->
            if (s.tabs.size <= 1 || index !in s.tabs.indices) return@update s
            val snapped = s.withSnapshot()
            val remaining = snapped.tabs.filterIndexed { i, _ -> i != index }
            val newActive = when {
                index < snapped.activeTab -> snapped.activeTab - 1
                index > snapped.activeTab -> snapped.activeTab
                else -> minOf(snapped.activeTab, remaining.lastIndex)
            }
            val tab = remaining[newActive]
            snapped.copy(
                tabs = remaining,
                activeTab = newActive,
                currentPath = tab.path,
                history = tab.history,
                forward = tab.forward,
                selection = emptySet(),
                selectionMode = false,
                error = null
            )
        }
        loadEntries()
    }

    fun breadcrumbs(): List<Pair<String, String>> {
        val path = _state.value.currentPath
        if (path.isBlank()) return emptyList()
        val parts = path.trim('/').split('/').filter { it.isNotBlank() }
        var acc = ""
        return parts.mapIndexed { index, part ->
            acc += "/$part"
            (if (index == 0 && path.startsWith("/")) "/$part" else part) to acc
        }
    }

    private fun loadEntries() {
        val path = _state.value.currentPath
        if (path.isBlank()) return
        listJob?.cancel()
        listJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val entries = kotlinx.coroutines.withContext(io) {
                    FileScanner.list(
                        dir = File(path),
                        showHidden = _state.value.showHidden,
                        sort = _state.value.sort
                    )
                }
                _state.update { it.copy(entries = entries, loading = false) }
            } catch (e: FfException.Cancelled) {
                _state.update { it.copy(loading = false) }
            } catch (e: FfException.PermissionDenied) {
                _state.update { it.copy(loading = false, error = "Permission denied for this folder") }
            } catch (e: FfException.NotFound) {
                _state.update { it.copy(loading = false, error = "Folder not found") }
            } catch (e: Throwable) {
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun refresh() = loadEntries()

    // -------------------------------------------------------------- selection

    fun toggleSelect(entry: FsEntry) {
        _state.update { s ->
            val sel = s.selection.toMutableSet()
            if (!sel.add(entry.path)) sel.remove(entry.path)
            s.copy(
                selection = sel,
                selectionMode = sel.isNotEmpty() || s.selectionMode
            )
        }
    }

    fun selectAll() {
        _state.update { s ->
            s.copy(
                selection = s.entries.map { it.path }.toSet(),
                selectionMode = true
            )
        }
    }

    fun invertSelection() {
        _state.update { s ->
            val all = s.entries.map { it.path }.toSet()
            s.copy(selection = all - s.selection, selectionMode = (all - s.selection).isNotEmpty())
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selection = emptySet(), selectionMode = false, destPickMode = false, clipboard = null) }
        viewModelScope.launch { _events.send(ExplorerEvent.SelectionCleared) }
    }

    private fun selectedEntries(): List<FsEntry> {
        val sel = _state.value.selection
        return _state.value.entries.filter { it.path in sel }
    }

    // ----------------------------------------------------------------- opening

    fun open(entry: FsEntry) {
        if (entry.isDirectory) {
            navigate(entry.path)
            return
        }
        viewModelScope.launch {
            recentFilesDao.upsert(
                RecentFile(
                    path = entry.path,
                    name = entry.name,
                    isDirectory = false,
                    sizeBytes = entry.sizeBytes,
                    extension = entry.extension,
                    accessedAt = System.currentTimeMillis()
                )
            )
            val kind = com.mrdineshpathro.fileforge.core.filesystem.ViewerKinds.of(entry.name)
            if (kind != null) {
                _events.send(ExplorerEvent.OpenViewer(entry.path))
            } else {
                _events.send(ExplorerEvent.OpenFile(entry.path))
            }
        }
    }

    fun openBreadcrumb(path: String) = navigate(path)

    // --------------------------------------------------------------- file ops

    fun showNewFolder() = updateDialog(ExplorerDialog.NewFolder)
    fun showNewFile() = updateDialog(ExplorerDialog.NewFile)
    fun showSort() = updateDialog(ExplorerDialog.Sort)
    fun showProperties(entry: FsEntry) {
        updateDialog(ExplorerDialog.Properties(entry))
        if (entry.isDirectory) {
            viewModelScope.launch {
                _state.update { it.copy(folderSizeLoading = entry.path) }
                val size = try {
                    kotlinx.coroutines.withContext(io) { FileScanner.sizeOf(File(entry.path)) }
                } catch (e: Throwable) {
                    -1L
                }
                _state.update { it.copy(folderSizeLoading = null) }
                // Size is shown in the dialog via recomposition of this entry's state.
                _pendingFolderSize = size
                _state.update { it.copy(dialog = ExplorerDialog.Properties(entry.copy(sizeBytes = size.coerceAtLeast(0)))) }
            }
        }
    }

    private var _pendingFolderSize: Long = 0

    fun dismissDialog() {
        _state.update { it.copy(dialog = null) }
    }

    fun submitTextInput(value: String) {
        val dialog = _state.value.dialog as? ExplorerDialog.TextInput ?: return
        _state.update { it.copy(dialog = null) }
        dialog.onSubmit(value)
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            try {
                operationRunner.createFolder(File(_state.value.currentPath), name)
                _events.send(ExplorerEvent.ShowMessage("Folder created"))
                loadEntries()
            } catch (e: Throwable) {
                _events.send(ExplorerEvent.ShowMessage(e.toUserMessage()))
            }
        }
    }

    fun createFile(name: String) {
        viewModelScope.launch {
            try {
                operationRunner.createFile(File(_state.value.currentPath), name)
                _events.send(ExplorerEvent.ShowMessage("File created"))
                loadEntries()
            } catch (e: Throwable) {
                _events.send(ExplorerEvent.ShowMessage(e.toUserMessage()))
            }
        }
    }

    fun rename(entry: FsEntry, newName: String) {
        viewModelScope.launch {
            try {
                operationRunner.rename(File(entry.path), newName)
                _events.send(ExplorerEvent.ShowMessage("Renamed"))
                loadEntries()
            } catch (e: Throwable) {
                _events.send(ExplorerEvent.ShowMessage(e.toUserMessage()))
            }
        }
    }

    fun requestRename(entry: FsEntry) {
        updateDialog(
            ExplorerDialog.TextInput(
                title = "Rename",
                initialValue = entry.name,
                isEdit = true,
                onSubmit = { name -> if (name.isNotBlank() && name != entry.name) rename(entry, name) }
            )
        )
    }

    fun requestBatchRename(entries: List<FsEntry>) {
        if (entries.isEmpty()) return
        updateDialog(ExplorerDialog.BatchRename(entries))
    }

    fun applyBatchRename(entries: List<FsEntry>, spec: RenameSpec) {
        viewModelScope.launch {
            try {
                val originals = entries.map { it.name }
                val planned = BatchRenamer.plan(originals, spec)
                val errors = BatchRenamer.validate(originals, planned)
                if (errors.isNotEmpty()) {
                    _events.send(ExplorerEvent.ShowMessage(errors.first()))
                    return@launch
                }
                val dirNames = File(_state.value.currentPath).listFiles()
                    ?.map { it.name }?.toSet() ?: emptySet()
                val ownNames = originals.toSet()
                val clash = planned.firstOrNull { it in dirNames && it !in ownNames }
                if (clash != null) {
                    _events.send(ExplorerEvent.ShowMessage("A file named \"$clash\" already exists"))
                    return@launch
                }
                var ok = 0
                var failed = 0
                for ((entry, newName) in entries.zip(planned)) {
                    if (entry.name == newName) continue
                    try {
                        operationRunner.rename(File(entry.path), newName)
                        ok++
                    } catch (t: Throwable) {
                        failed++
                    }
                }
                dismissDialog()
                clearSelection()
                loadEntries()
                val message = buildString {
                    append("Renamed $ok item(s)")
                    if (failed > 0) append(" ($failed failed)")
                }
                _events.send(ExplorerEvent.ShowMessage(message))
            } catch (t: Throwable) {
                _events.send(ExplorerEvent.ShowMessage(t.toUserMessage()))
            }
        }
    }

    fun requestDelete(entries: List<FsEntry>) {
        updateDialog(ExplorerDialog.DeleteConfirm(entries))
    }

    fun confirmDelete(entries: List<FsEntry>) {
        dismissDialog()
        viewModelScope.launch {
            try {
                val outcome = operationRunner.deleteToTrash(entries.map { File(it.path) })
                val message = buildString {
                    append("Moved ${outcome.processed} to recycle bin")
                    if (outcome.failed > 0) append(" · ${outcome.failed} failed")
                }
                _events.send(ExplorerEvent.ShowMessage(message))
                _state.update { it.copy(selection = emptySet(), selectionMode = false) }
                loadEntries()
            } catch (e: Throwable) {
                _events.send(ExplorerEvent.ShowMessage(e.toUserMessage()))
                loadEntries()
            }
        }
    }

    fun startCopy() {
        _state.update { it.copy(clipboard = ClipboardMode.COPY, clipboardCount = it.selection.size, destPickMode = true) }
        _events.trySend(ExplorerEvent.ShowMessage("Select a destination folder, then tap Paste"))
    }

    fun startCut() {
        _state.update { it.copy(clipboard = ClipboardMode.CUT, clipboardCount = it.selection.size, destPickMode = true) }
        _events.trySend(ExplorerEvent.ShowMessage("Select a destination folder, then tap Paste"))
    }

    // Clipboard entries are captured at copy/cut time so selection can change.
    private var clipboardPaths: List<String> = emptyList()

    fun beginClipboard(mode: ClipboardMode) {
        clipboardPaths = selectedEntries().map { it.path }
        if (clipboardPaths.isEmpty()) return
        when (mode) {
            ClipboardMode.COPY -> startCopy()
            ClipboardMode.CUT -> startCut()
        }
    }

    fun cancelClipboard() {
        clipboardPaths = emptyList()
        _state.update { it.copy(clipboard = null, destPickMode = false, clipboardCount = 0) }
    }

    fun paste() {
        val mode = _state.value.clipboard ?: return
        val dest = File(_state.value.currentPath)
        val sources = clipboardPaths.map { File(it) }.filter { it.exists() }
        if (sources.isEmpty()) {
            cancelClipboard()
            _events.trySend(ExplorerEvent.ShowMessage("Nothing to paste"))
            return
        }
        val policy = preferences.prefs.value.conflictPolicy
        opJob = viewModelScope.launch {
            try {
                val outcome = when (mode) {
                    ClipboardMode.COPY -> operationRunner.copy(sources, dest)
                    ClipboardMode.CUT -> operationRunner.move(sources, dest)
                }
                clipboardPaths = emptyList()
                _state.update { it.copy(clipboard = null, destPickMode = false, clipboardCount = 0, selection = emptySet(), selectionMode = false) }
                val msg = when {
                    outcome.cancelled -> "Operation cancelled"
                    outcome.failed > 0 -> "Finished with ${outcome.failed} error(s)"
                    else -> if (mode == ClipboardMode.COPY) "Copied ${outcome.processed}" else "Moved ${outcome.processed}"
                }
                _events.send(ExplorerEvent.ShowMessage(msg))
                loadEntries()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _events.send(ExplorerEvent.ShowMessage(e.toUserMessage()))
                loadEntries()
            }
        }
    }

    fun answerConflict(decision: com.mrdineshpathro.fileforge.core.filesystem.ConflictDecision, applyToAll: Boolean) {
        _state.update { it.copy(dialog = null) }
        operationRunner.resolveConflict(decision, applyToAll)
    }

    fun shareSelected() {
        val paths = selectedEntries().map { it.path }
        if (paths.isEmpty()) return
        viewModelScope.launch { _events.send(ExplorerEvent.ShareFiles(paths)) }
    }

    fun copyPath() {
        val path = _state.value.dialog.let {
            (it as? ExplorerDialog.Properties)?.entry?.path ?: _state.value.currentPath
        }
        viewModelScope.launch { _events.send(ExplorerEvent.ShowMessage(path)) }
    }

    fun toggleFavorite(entry: FsEntry) {
        viewModelScope.launch {
            val existing = favoritesDao.get(entry.path)
            if (existing != null) {
                favoritesDao.remove(entry.path)
                _events.send(ExplorerEvent.ShowMessage("Removed from favorites"))
            } else {
                favoritesDao.upsert(
                    FavoriteFile(
                        path = entry.path,
                        name = entry.name,
                        isDirectory = entry.isDirectory,
                        addedAt = System.currentTimeMillis()
                    )
                )
                _events.send(ExplorerEvent.ShowMessage("Added to favorites"))
            }
        }
    }

    fun setSort(sort: SortConfig) {
        viewModelScope.launch { preferences.setDefaultSort(sort.key); preferences.setSortDescending(sort.descending); preferences.setFoldersFirst(sort.foldersFirst) }
        _state.update { it.copy(sort = sort, dialog = null) }
        loadEntries()
    }

    fun toggleShowHidden() {
        val newValue = !_state.value.showHidden
        _state.update { it.copy(showHidden = newValue) }
        viewModelScope.launch { preferences.setShowHidden(newValue) }
        loadEntries()
    }

    fun cancelOperation() {
        opJob?.cancel()
    }

    private var opJob: Job? = null

    fun openWithSystem(entry: FsEntry) {
        viewModelScope.launch { _events.send(ExplorerEvent.OpenFile(entry.path)) }
    }

    private fun updateDialog(dialog: ExplorerDialog) {
        _state.update { it.copy(dialog = dialog) }
    }

    val favorites: kotlinx.coroutines.flow.Flow<List<FavoriteFile>> = favoritesDao.observeAll()

    fun deleteForeverFromTrashNotUsedHere() = Unit
}
