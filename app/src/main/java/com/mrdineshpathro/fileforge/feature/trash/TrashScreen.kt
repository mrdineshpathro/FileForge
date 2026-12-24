package com.mrdineshpathro.fileforge.feature.trash

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.mrdineshpathro.fileforge.core.common.ConflictPolicy
import com.mrdineshpathro.fileforge.core.common.toUserMessage
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.database.TrashDao
import com.mrdineshpathro.fileforge.core.database.TrashItem
import com.mrdineshpathro.fileforge.core.common.Names
import com.mrdineshpathro.fileforge.core.filesystem.FileSizeFormatter
import com.mrdineshpathro.fileforge.core.filesystem.OperationRunner
import com.mrdineshpathro.fileforge.core.filesystem.TrashManager
import com.mrdineshpathro.fileforge.ui.components.ConfirmDialog
import com.mrdineshpathro.fileforge.ui.components.EmptyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class TrashUiState(
    val message: String? = null,
    val restoreTarget: TrashItem? = null,
    val confirmDelete: TrashItem? = null,
    val confirmEmpty: Boolean = false
)

@HiltViewModel
class TrashViewModel @Inject constructor(
    private val trashDao: TrashDao,
    private val trashManager: TrashManager,
    private val operationRunner: OperationRunner,
    private val preferences: PreferencesRepository
) : ViewModel() {

    val items = trashDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<TrashItem>())
    val totalSize = trashDao.observeTotalSize()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val _state = MutableStateFlow(TrashUiState())
    val state: StateFlow<TrashUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val retention = preferences.prefs.value.trashRetentionDays
            runCatching { trashManager.purgeExpired(retention) }
        }
    }

    fun requestRestore(item: TrashItem) = _state.update { it.copy(restoreTarget = item) }

    fun requestDelete(item: TrashItem) = _state.update { it.copy(confirmDelete = item) }

    fun requestEmpty() = _state.update { it.copy(confirmEmpty = true) }

    fun dismiss() = _state.update { it.copy(restoreTarget = null, confirmDelete = null, confirmEmpty = false) }

    fun restore(item: TrashItem, destinationOverride: String?) {
        dismiss()
        viewModelScope.launch {
            try {
                val original = File(item.originalPath)
                val target = destinationOverride?.let { File(it.trimEnd('/'), item.originalName) } ?: original
                if (target.exists()) {
                    // Resolve conflict by keeping both.
                    val unique = Names.uniqueName(item.originalName) { File(target.parent, it).exists() }
                    operationRunner.restore(item, File(target.parentFile, unique))
                    _state.update { it.copy(message = "Restored as $unique") }
                } else {
                    operationRunner.restore(item, target)
                    _state.update { it.copy(message = "Restored to ${target.parent}") }
                }
            } catch (e: Throwable) {
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun deleteForever(item: TrashItem) {
        dismiss()
        viewModelScope.launch {
            try {
                trashManager.deleteForever(item)
                _state.update { it.copy(message = "Deleted permanently") }
            } catch (e: Throwable) {
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun emptyAll() {
        dismiss()
        viewModelScope.launch {
            try {
                val n = trashManager.emptyAll()
                _state.update { it.copy(message = "Recycle bin emptied ($n items)") }
            } catch (e: Throwable) {
                _state.update { it.copy(message = e.toUserMessage()) }
            }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun retentionDays(): Int = preferences.prefs.value.trashRetentionDays
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    navController: NavController,
    viewModel: TrashViewModel = hiltViewModel()
) {
    val items by viewModel.items.collectAsState()
    val totalSize by viewModel.totalSize.collectAsState()
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recycle bin") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(onClick = viewModel::requestEmpty) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = "Empty recycle bin")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            Text(
                "${items.size} item${if (items.size == 1) "" else "s"} · " +
                    FileSizeFormatter.format(totalSize) +
                    " · kept ${viewModel.retentionDays()} days",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (items.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Delete,
                    title = "Recycle bin is empty",
                    subtitle = "Deleted files land here first and can be restored until retention expires.",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(items, key = { it.trashPath }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.originalName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val daysLeft = run {
                                    val retentionMs = viewModel.retentionDays() * 86_400_000L
                                    val left = (item.deletedAt + retentionMs - System.currentTimeMillis()) / 86_400_000L
                                    if (left > 0) "$left d left" else "expiring soon"
                                }
                                Text(
                                    "${FileSizeFormatter.format(item.sizeBytes)} · " +
                                        "deleted ${FileSizeFormatter.formatRelative(item.deletedAt)} · $daysLeft",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.originalPath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { viewModel.requestRestore(item) }) {
                                Icon(
                                    Icons.Filled.Restore,
                                    contentDescription = "Restore ${item.originalName}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { viewModel.requestDelete(item) }) {
                                Icon(
                                    Icons.Filled.DeleteForever,
                                    contentDescription = "Delete ${item.originalName} forever",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Restore dialog with editable destination
    state.restoreTarget?.let { item ->
        var dest by remember { mutableStateOf(item.originalPath.substringBeforeLast('/')) }
        AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text("Restore ${item.originalName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Destination folder:", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = dest,
                        onValueChange = { dest = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "If the original location is occupied, the file is restored with a unique name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.restore(item, dest) }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismiss) { Text("Cancel") }
            }
        )
    }

    state.confirmDelete?.let { item ->
        ConfirmDialog(
            title = "Delete permanently?",
            message = "\"${item.originalName}\" will be removed forever. This cannot be undone.",
            confirmText = "Delete forever",
            destructive = true,
            onConfirm = { viewModel.deleteForever(item) },
            onDismiss = viewModel::dismiss
        )
    }

    if (state.confirmEmpty) {
        ConfirmDialog(
            title = "Empty recycle bin?",
            message = "All ${items.size} items will be permanently deleted.",
            confirmText = "Empty bin",
            destructive = true,
            onConfirm = viewModel::emptyAll,
            onDismiss = viewModel::dismiss
        )
    }

    state.message?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::clearMessage,
            title = { Text("Recycle bin") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = viewModel::clearMessage) { Text("OK") } }
        )
    }
}
