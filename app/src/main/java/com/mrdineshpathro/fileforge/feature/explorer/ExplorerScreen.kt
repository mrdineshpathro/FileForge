package com.mrdineshpathro.fileforge.feature.explorer

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.RadioButton
import com.mrdineshpathro.fileforge.core.filesystem.BatchRenamer
import com.mrdineshpathro.fileforge.core.filesystem.RenameSpec
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mrdineshpathro.fileforge.core.filesystem.SortConfig
import com.mrdineshpathro.fileforge.core.common.SortKey
import com.mrdineshpathro.fileforge.core.filesystem.FileSizeFormatter
import com.mrdineshpathro.fileforge.core.filesystem.FsEntry
import com.mrdineshpathro.fileforge.core.filesystem.MimeTypes
import com.mrdineshpathro.fileforge.ui.components.ConfirmDialog
import com.mrdineshpathro.fileforge.ui.components.EmptyState
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen(
    initialPath: String?,
    selectName: String?,
    navController: NavController,
    viewModel: ExplorerViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menuEntry by remember { mutableStateOf<FsEntry?>(null) }

    androidx.activity.compose.BackHandler(enabled = state.history.isNotEmpty()) {
        viewModel.goBack()
    }

    LaunchedEffect(Unit) {
        if (!initialPath.isNullOrBlank() && state.currentPath != initialPath) {
            viewModel.navigate(initialPath, pushHistory = false)
        }
    }

    LaunchedEffect(selectName) {
        if (selectName != null) {
            // Wait for entries to load, then preselect the requested file.
            viewModel.state.collect { s ->
                val match = s.entries.firstOrNull { it.name == selectName && !it.isDirectory }
                if (match != null && match.path !in s.selection) viewModel.toggleSelect(match)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ExplorerEvent.ShowMessage -> snackbar.showSnackbar(event.text)
                is ExplorerEvent.SelectionCleared -> Unit
                is ExplorerEvent.OpenViewer ->
                    navController.navigate(com.mrdineshpathro.fileforge.ui.navigation.Routes.viewerAt(event.path))
                is ExplorerEvent.OpenFile -> openFileWithExternalApp(context, event.path) {
                    scope.launch { snackbar.showSnackbar("No app can open this file type") }
                }
                is ExplorerEvent.ShareFiles -> shareFiles(context, event.paths)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
            if (state.selectionMode) {
                SelectionTopBar(
                    count = state.selection.size,
                    onCancel = { viewModel.clearSelection() },
                    onSelectAll = { viewModel.selectAll() },
                    onInvert = { viewModel.invertSelection() },
                    onShare = { viewModel.shareSelected() },
                    onCopy = { viewModel.beginClipboard(ClipboardMode.COPY) },
                    onCut = { viewModel.beginClipboard(ClipboardMode.CUT) },
                    onRename = { viewModel.requestBatchRename(selectedEntries(state)) },
                    onDelete = { viewModel.requestDelete(selectedEntries(state)) }
                )
            } else {
                ExplorerTopBar(
                    title = File(state.currentPath).name.ifBlank { "/" },
                    canBack = state.history.isNotEmpty(),
                    canForward = state.forward.isNotEmpty(),
                    onBack = { if (!viewModel.goBack()) navController.navigateUp() },
                    onForward = viewModel::goForward,
                    onUp = viewModel::goUp,
                    onRefresh = viewModel::refresh,
                    onSort = viewModel::showSort,
                    onNewFolder = viewModel::showNewFolder,
                    onNewFile = viewModel::showNewFile,
                    onToggleHidden = viewModel::toggleShowHidden,
                    showHidden = state.showHidden,
                    onNewTab = viewModel::addTab
                )
            }
            if (state.tabs.size > 1 && !state.selectionMode) {
                TabStrip(
                    tabs = state.tabs,
                    active = state.activeTab,
                    onSelect = viewModel::switchTab,
                    onClose = viewModel::closeTab,
                    onAdd = viewModel::addTab
                )
            }
            }
        },
        bottomBar = {
            when {
                state.destPickMode && state.clipboard != null -> {
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (state.clipboard == ClipboardMode.CUT) Icons.Filled.ContentCut
                                else Icons.Filled.CopyAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${state.clipboardCount} item${if (state.clipboardCount == 1) "" else "s"} · ${state.currentPath.substringAfterLast('/')}",
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = viewModel::cancelClipboard) { Text("Cancel") }
                            Button(onClick = viewModel::paste) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste")
                            }
                        }
                    }
                }
                state.opProgress != null -> {
                    val progress = state.opProgress!!
                    Card(
                        Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${if (progress.type == "MOVE") "Moving" else "Copying"} " +
                                        "${progress.processedFiles}/${progress.totalFiles}",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    FileSizeFormatter.formatSpeed(progress.bytesPerSecond),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = viewModel::cancelOperation) { Text("Cancel") }
                            }
                            LinearProgressIndicator(
                                progress = {
                                    if (progress.totalBytes > 0) {
                                        progress.processedBytes.toFloat() / progress.totalBytes
                                    } else 0f
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                buildString {
                                    append(FileSizeFormatter.format(progress.processedBytes))
                                    append(" / ")
                                    append(FileSizeFormatter.format(progress.totalBytes))
                                    progress.remainingMillis?.let {
                                        append(" · ")
                                        append(FileSizeFormatter.formatDuration(it))
                                        append(" left")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            progress.currentName?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Breadcrumbs
            Breadcrumbs(
                crumbs = viewModel.breadcrumbs(),
                onNavigate = viewModel::openBreadcrumb
            )

            when {
                state.loading && state.entries.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }

                state.error != null -> EmptyState(
                    icon = Icons.Filled.FolderOpen,
                    title = "Cannot open this folder",
                    subtitle = state.error ?: "",
                    modifier = Modifier.fillMaxSize()
                )

                state.entries.isEmpty() -> EmptyState(
                    icon = Icons.Filled.Folder,
                    title = "This folder is empty",
                    subtitle = if (state.showHidden) "No files here." else "No files here (hidden files are hidden).",
                    modifier = Modifier.fillMaxSize()
                )

                state.viewMode == com.mrdineshpathro.fileforge.core.common.ViewMode.GRID -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(state.gridCellSize().dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.entries, key = { it.path }) { entry ->
                        FileGridItem(
                            entry = entry,
                            selected = entry.path in state.selection,
                            onClick = {
                                if (state.selectionMode) viewModel.toggleSelect(entry)
                                else viewModel.open(entry)
                            },
                            onLongClick = { viewModel.toggleSelect(entry) },
                            onMenu = { menuEntry = entry }
                        )
                    }
                }

                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(state.entries, key = { it.path }) { entry ->
                        FileListItem(
                            entry = entry,
                            selected = entry.path in state.selection,
                            selectionMode = state.selectionMode,
                            folderSizeLoading = state.folderSizeLoading == entry.path,
                            onClick = {
                                if (state.selectionMode) viewModel.toggleSelect(entry)
                                else viewModel.open(entry)
                            },
                            onLongClick = { viewModel.toggleSelect(entry) },
                            onMenu = { menuEntry = entry }
                        )
                    }
                }
            }
        }
    }

    // Per-item overflow menu
    menuEntry?.let { entry ->
        ItemMenu(
            entry = entry,
            onDismiss = { menuEntry = null },
            onProperties = { viewModel.showProperties(entry); menuEntry = null },
            onRename = { viewModel.requestRename(entry); menuEntry = null },
            onDelete = { viewModel.requestDelete(listOf(entry)); menuEntry = null },
            onShare = {
                menuEntry = null
                shareFiles(context, listOf(entry.path))
            },
            onFavorite = { viewModel.toggleFavorite(entry); menuEntry = null },
            onCopyPath = {
                menuEntry = null
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("path", entry.path))
                scope.launch { snackbar.showSnackbar("Path copied") }
            }
        )
    }

    // Dialogs
    when (val dialog = state.dialog) {
        is ExplorerDialog.TextInput -> TextInputDialog(
            dialog = dialog,
            onDismiss = viewModel::dismissDialog,
            onSubmit = viewModel::submitTextInput
        )

        is ExplorerDialog.NewFolder -> TextInputDialog(
            dialog = ExplorerDialog.TextInput("New folder", "", false) { name ->
                if (name.isNotBlank()) viewModel.createFolder(name)
            },
            onDismiss = viewModel::dismissDialog,
            onSubmit = { name ->
                viewModel.dismissDialog()
                if (name.isNotBlank()) viewModel.createFolder(name)
            }
        )

        is ExplorerDialog.NewFile -> TextInputDialog(
            dialog = ExplorerDialog.TextInput("New file", "", false) { name ->
                if (name.isNotBlank()) viewModel.createFile(name)
            },
            onDismiss = viewModel::dismissDialog,
            onSubmit = { name ->
                viewModel.dismissDialog()
                if (name.isNotBlank()) viewModel.createFile(name)
            }
        )

        is ExplorerDialog.DeleteConfirm -> ConfirmDialog(
            title = if (dialog.entries.size == 1) "Move to recycle bin?" else "Move ${dialog.entries.size} items to recycle bin?",
            message = if (dialog.entries.size == 1) {
                "\"${dialog.entries.first().name}\" can be restored from the recycle bin later."
            } else {
                "These items can be restored from the recycle bin later."
            },
            confirmText = "Move to bin",
            destructive = true,
            onConfirm = { viewModel.confirmDelete(dialog.entries) },
            onDismiss = viewModel::dismissDialog
        )

        is ExplorerDialog.BatchRename -> BatchRenameDialog(
            entries = dialog.entries,
            onDismiss = viewModel::dismissDialog,
            onApply = { spec -> viewModel.applyBatchRename(dialog.entries, spec) }
        )

        is ExplorerDialog.Sort -> SortDialog(
            current = state.sort,
            onSelect = viewModel::setSort,
            onDismiss = viewModel::dismissDialog
        )

        is ExplorerDialog.Properties -> PropertiesDialog(
            entry = dialog.entry,
            onCopyPath = {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("path", dialog.entry.path))
                scope.launch { snackbar.showSnackbar("Path copied") }
            },
            onDismiss = viewModel::dismissDialog
        )

        is ExplorerDialog.Conflict -> ConflictDialog(
            request = dialog.request,
            onAnswer = viewModel::answerConflict,
            onDismiss = { viewModel.answerConflict(com.mrdineshpathro.fileforge.core.filesystem.ConflictDecision.CANCEL, false) }
        )

        null -> Unit
    }
}

private fun ExplorerUiState.gridCellSize(): Int = when (thumbSize) {
    com.mrdineshpathro.fileforge.core.common.ThumbSize.SMALL -> 92
    com.mrdineshpathro.fileforge.core.common.ThumbSize.MEDIUM -> 116
    com.mrdineshpathro.fileforge.core.common.ThumbSize.LARGE -> 148
}

private fun selectedEntries(state: ExplorerUiState): List<FsEntry> =
    state.entries.filter { it.path in state.selection }

// --------------------------------------------------------------------- top bars

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerTopBar(
    title: String,
    canBack: Boolean,
    canForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onSort: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onToggleHidden: () -> Unit,
    showHidden: Boolean,
    onNewTab: () -> Unit
) {
    TopAppBar(
        title = {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            IconButton(onClick = onBack, enabled = canBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            IconButton(onClick = onUp) {
                Icon(Icons.Filled.FolderOpen, contentDescription = "Up")
            }
            IconButton(onClick = onForward, enabled = canForward) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Forward")
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
            }
            IconButton(onClick = onSort) {
                Icon(Icons.Filled.Sort, contentDescription = "Sort")
            }
            var menu by remember { mutableStateOf(false) }
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "More")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("New tab") }, onClick = { menu = false; onNewTab() })
                DropdownMenuItem(text = { Text("New folder") }, onClick = { menu = false; onNewFolder() })
                DropdownMenuItem(text = { Text("New file") }, onClick = { menu = false; onNewFile() })
                DropdownMenuItem(
                    text = { Text(if (showHidden) "Hide hidden files" else "Show hidden files") },
                    onClick = { menu = false; onToggleHidden() }
                )
            }
        }
    )
}

@Composable
private fun TabStrip(
    tabs: List<TabSnapshot>,
    active: Int,
    onSelect: (Int) -> Unit,
    onClose: (Int) -> Unit,
    onAdd: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == active
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onSelect(index) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            File(tab.path).name.ifBlank { "/" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    IconButton(onClick = { onClose(index) }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close tab",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = "New tab")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    TopAppBar(
        title = { Text("$count selected") },
        navigationIcon = {
            IconButton(onClick = onCancel) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel selection")
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Filled.SelectAll, contentDescription = "Select all")
            }
            IconButton(onClick = onInvert) {
                Icon(Icons.Filled.Refresh, contentDescription = "Invert selection")
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "Share")
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.CopyAll, contentDescription = "Copy")
            }
            IconButton(onClick = onCut) {
                Icon(Icons.Filled.ContentCut, contentDescription = "Cut")
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.Edit, contentDescription = "Rename")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete")
            }
        }
    )
}

// --------------------------------------------------------------------- items

private fun iconFor(entry: FsEntry): ImageVector = when {
    entry.isDirectory -> Icons.Filled.Folder
    else -> when (com.mrdineshpathro.fileforge.core.filesystem.MimeTypes.categoryOf(entry.name, false)) {
        com.mrdineshpathro.fileforge.core.filesystem.FileCategory.IMAGE -> Icons.Filled.Image
        com.mrdineshpathro.fileforge.core.filesystem.FileCategory.VIDEO -> Icons.Filled.Movie
        com.mrdineshpathro.fileforge.core.filesystem.FileCategory.AUDIO -> Icons.Filled.AudioFile
        com.mrdineshpathro.fileforge.core.filesystem.FileCategory.APK -> Icons.Filled.Android
        com.mrdineshpathro.fileforge.core.filesystem.FileCategory.ARCHIVE -> Icons.Filled.Archive
        com.mrdineshpathro.fileforge.core.filesystem.FileCategory.DOCUMENT -> Icons.Filled.Description
        else -> Icons.Filled.Description
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListItem(
    entry: FsEntry,
    selected: Boolean,
    selectionMode: Boolean,
    folderSizeLoading: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            iconFor(entry),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (entry.isDirectory) {
                    if (folderSizeLoading) "Calculating size…" else "Folder"
                } else {
                    "${FileSizeFormatter.format(entry.sizeBytes)} · ${FileSizeFormatter.formatRelative(entry.lastModified)}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.SelectAll,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onMenu) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "Options for ${entry.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridItem(
    entry: FsEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit
) {
    Card(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    iconFor(entry),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onMenu, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Options",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (entry.isDirectory) "Folder" else FileSizeFormatter.format(entry.sizeBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

// ------------------------------------------------------------------- dialogs

@Composable
private fun BatchRenameDialog(
    entries: List<FsEntry>,
    onDismiss: () -> Unit,
    onApply: (RenameSpec) -> Unit
) {
    var mode by remember { mutableStateOf(RenameSpec.Mode.PREFIX) }
    var text by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var startNumber by remember { mutableStateOf("1") }
    var padWidth by remember { mutableStateOf("2") }

    val spec = RenameSpec(
        mode = mode,
        text = text,
        replacement = replacement,
        useRegex = useRegex,
        startNumber = startNumber.toIntOrNull()?.coerceIn(0, 999999) ?: 1,
        padWidth = padWidth.toIntOrNull()?.coerceIn(1, 10) ?: 2
    )
    val originals = entries.map { it.name }
    val planResult = remember(spec, entries) { runCatching { BatchRenamer.plan(originals, spec) } }
    val plan = planResult.getOrNull()
    val errors = when {
        plan == null -> listOf(planResult.exceptionOrNull()?.message ?: "Invalid pattern")
        else -> BatchRenamer.validate(originals, plan)
    }
    val blocked = (mode == RenameSpec.Mode.REPLACE && text.isBlank()) || errors.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename ${entries.size} item(s)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RenameSpec.Mode.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = mode == m, onClick = { mode = m })
                        Text(
                            when (m) {
                                RenameSpec.Mode.PREFIX -> "Add prefix"
                                RenameSpec.Mode.SUFFIX -> "Add suffix"
                                RenameSpec.Mode.REPLACE -> "Find and replace"
                                RenameSpec.Mode.NUMBER -> "Numbering"
                            },
                            Modifier.weight(1f)
                        )
                    }
                }
                when (mode) {
                    RenameSpec.Mode.PREFIX -> OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Prefix") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RenameSpec.Mode.SUFFIX -> OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Suffix") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    RenameSpec.Mode.REPLACE -> {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("Find") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = replacement,
                            onValueChange = { replacement = it },
                            label = { Text("Replace with") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = useRegex, onCheckedChange = { useRegex = it })
                            Text("Regular expression")
                        }
                    }
                    RenameSpec.Mode.NUMBER -> {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("Separator") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = startNumber,
                                onValueChange = { startNumber = it },
                                label = { Text("Start") },
                                singleLine = true,
                                modifier = Modifier.width(90.dp)
                            )
                            OutlinedTextField(
                                value = padWidth,
                                onValueChange = { padWidth = it },
                                label = { Text("Digits") },
                                singleLine = true,
                                modifier = Modifier.width(90.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Preview", style = MaterialTheme.typography.labelMedium)
                if (plan != null) {
                    entries.zip(plan).take(8).forEach { (old, new) ->
                        Text(
                            "$old  →  $new",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                    }
                    if (entries.size > 8) {
                        Text(
                            "…and ${entries.size - 8} more",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                errors.take(3).forEach { msg ->
                    Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !blocked, onClick = { onApply(spec) }) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TextInputDialog(
    dialog: ExplorerDialog.TextInput,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var value by remember { mutableStateOf(TextFieldValue(dialog.initialValue)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialog.title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("Name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(value.text) }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SortDialog(
    current: SortConfig,
    onSelect: (SortConfig) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sort by") },
        text = {
            Column {
                SortKey.entries.forEach { key ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (current.key == key) {
                                Checkbox(checked = true, onCheckedChange = { onSelect(current.copy(key = key)) })
                            }
                        }
                        Text(
                            key.name.lowercase().replaceFirstChar { it.uppercase() },
                            Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = current.descending, onCheckedChange = { onSelect(current.copy(descending = it)) })
                    Text("Descending")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = current.foldersFirst, onCheckedChange = { onSelect(current.copy(foldersFirst = it)) })
                    Text("Folders first")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun PropertiesDialog(
    entry: FsEntry,
    onCopyPath: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PropertyRow("Type", if (entry.isDirectory) "Folder" else MimeTypes.mimeFor(entry))
                PropertyRow("Size", if (entry.isDirectory) "—" else FileSizeFormatter.format(entry.sizeBytes))
                PropertyRow("Modified", FileSizeFormatter.formatDate(entry.lastModified))
                PropertyRow("Path", entry.path)
                PropertyRow("Read", if (entry.canRead) "Yes" else "No")
                PropertyRow("Write", if (entry.canWrite) "Yes" else "No")
                if (entry.extension.isNotBlank()) {
                    PropertyRow("Extension", entry.extension.uppercase())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCopyPath) { Text("Copy path") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ConflictDialog(
    request: com.mrdineshpathro.fileforge.core.filesystem.ConflictRequest,
    onAnswer: (com.mrdineshpathro.fileforge.core.filesystem.ConflictDecision, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var applyToAll by remember { mutableStateOf(false) }
    val destName = File(request.destPath).name
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File already exists") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("\"$destName\" already exists in the destination.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = applyToAll, onCheckedChange = { applyToAll = it })
                    Text("Apply to all conflicts", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onAnswer(com.mrdineshpathro.fileforge.core.filesystem.ConflictDecision.REPLACE, applyToAll) }) {
                    Text("Replace")
                }
                TextButton(onClick = { onAnswer(com.mrdineshpathro.fileforge.core.filesystem.ConflictDecision.KEEP_BOTH, applyToAll) }) {
                    Text("Keep both")
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onAnswer(com.mrdineshpathro.fileforge.core.filesystem.ConflictDecision.SKIP, applyToAll) }) {
                    Text("Skip")
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun ItemMenu(
    entry: FsEntry,
    onDismiss: () -> Unit,
    onProperties: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onCopyPath: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                DropdownMenuItem(text = { Text("Properties") }, onClick = onProperties)
                DropdownMenuItem(text = { Text("Rename") }, onClick = onRename)
                DropdownMenuItem(text = { Text("Share") }, onClick = onShare)
                DropdownMenuItem(text = { Text("Add to favorites") }, onClick = onFavorite)
                DropdownMenuItem(text = { Text("Copy path") }, onClick = onCopyPath)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    onClick = onDelete
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

// -------------------------------------------------------------- breadcrumbs

@Composable
private fun Breadcrumbs(crumbs: List<Pair<String, String>>, onNavigate: (String) -> Unit) {
    if (crumbs.isEmpty()) return
    val scrollState = androidx.compose.foundation.rememberScrollState()
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        crumbs.forEachIndexed { index, (label, path) ->
            TextButton(onClick = { onNavigate(path) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (index == crumbs.lastIndex) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (index != crumbs.lastIndex) {
                Text("/", color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

// ------------------------------------------------------------------ helpers

private fun openFileWithExternalApp(context: android.content.Context, path: String, onFailed: () -> Unit) {
    val file = File(path)
    if (!file.exists()) {
        onFailed()
        return
    }
    val uri = try {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (e: Exception) {
        onFailed()
        return
    }
    val mime = MimeTypes.mimeFor(
        FsEntry(file.name, path, false, file.length(), 0, false, true, true)
    ).let { if (it == "application/octet-stream") "*/*" else it }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (e: ActivityNotFoundException) {
        onFailed()
    }
}

private fun shareFiles(context: android.content.Context, paths: List<String>) {
    val uris = ArrayList<android.net.Uri>()
    for (path in paths) {
        try {
            uris += FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
        } catch (e: Exception) {
            continue
        }
    }
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, uris.first())
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share files")) }
}
