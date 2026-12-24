package com.mrdineshpathro.fileforge.feature.search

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.mrdineshpathro.fileforge.core.common.DefaultDispatcher
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.database.SearchHistory
import com.mrdineshpathro.fileforge.core.database.SearchHistoryDao
import com.mrdineshpathro.fileforge.core.filesystem.FileSizeFormatter
import com.mrdineshpathro.fileforge.core.filesystem.FsEntry
import com.mrdineshpathro.fileforge.core.filesystem.StorageVolumes
import com.mrdineshpathro.fileforge.core.search.SearchEngine
import com.mrdineshpathro.fileforge.core.search.SearchFilters
import com.mrdineshpathro.fileforge.ui.components.EmptyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val filters: SearchFilters = SearchFilters(),
    val results: List<FsEntry> = emptyList(),
    val searching: Boolean = false,
    val scanned: Int = 0,
    val matched: Int = 0,
    val capped: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val storageVolumes: StorageVolumes,
    private val searchHistoryDao: SearchHistoryDao,
    @IoDispatcher private val io: CoroutineDispatcher
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<SearchHistory>>(emptyList())
    val history: StateFlow<List<SearchHistory>> = _history.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            searchHistoryDao.observeRecent(15).collect { list -> _history.value = list }
        }
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun toggleContentSearch() {
        _state.update {
            val current = it.filters.contentQuery
            it.copy(filters = it.filters.copy(contentQuery = if (current == null) it.query.ifBlank { "a" } else null))
        }
    }

    fun setExtension(ext: String) {
        _state.update { it.copy(filters = it.filters.copy(extension = ext)) }
    }

    fun setIncludeHidden(value: Boolean) {
        _state.update { it.copy(filters = it.filters.copy(includeHidden = value)) }
    }

    fun setRegex(value: Boolean) {
        _state.update { it.copy(filters = it.filters.copy(useRegex = value)) }
    }

    fun useHistory(query: String) {
        _state.update { it.copy(query = query) }
        search()
    }

    fun clearHistory() {
        viewModelScope.launch { searchHistoryDao.clear() }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isBlank() && _state.value.filters.contentQuery == null) return
        searchJob?.cancel()
        val filters = _state.value.filters.copy(query = query, contentQuery = _state.value.filters.contentQuery)
        _state.update {
            it.copy(
                filters = filters,
                results = emptyList(),
                searching = true,
                scanned = 0,
                matched = 0,
                capped = false,
                error = null
            )
        }
        searchJob = viewModelScope.launch {
            try {
                val roots = withContext(io) { storageVolumes.volumes().map { it.root } }
                val stats = withContext(io) {
                    SearchEngine.search(
                        roots = roots,
                        filters = filters,
                        shouldCancel = { false },
                        onResult = { entry ->
                            _state.update { s ->
                                if (s.results.size < SearchEngine.MAX_RESULTS) {
                                    s.copy(results = s.results + entry, matched = s.matched + 1)
                                } else {
                                    s.copy(capped = true)
                                }
                            }
                        }
                    )
                }
                _state.update {
                    it.copy(
                        searching = false,
                        scanned = stats.scanned,
                        matched = stats.matched,
                        capped = stats.matched >= SearchEngine.MAX_RESULTS
                    )
                }
                if (query.isNotBlank()) {
                    viewModelScope.launch { runCatching { searchHistoryDao.upsert(SearchHistory(query, System.currentTimeMillis())) } }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.update { it.copy(searching = false) }
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(searching = false, error = e.message ?: "Search failed") }
            }
        }
    }

    fun cancel() {
        searchJob?.cancel()
        searchJob = null
        _state.update { it.copy(searching = false) }
    }

    fun openResult(navController: NavController, entry: FsEntry) {
        if (entry.isDirectory) {
            navController.navigate(com.mrdineshpathro.fileforge.ui.navigation.Routes.explorerAt(entry.path, null))
        } else {
            navController.navigate(
                com.mrdineshpathro.fileforge.ui.navigation.Routes.explorerAt(
                    File(entry.path).parent ?: "/",
                    entry.name
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    navController: NavController,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val history by viewModel.history.collectAsState()

    LaunchedEffect(Unit) { /* history flows automatically */ }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search") },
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
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search files by name…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searching) {
                        IconButton(onClick = viewModel::cancel) {
                            Icon(Icons.Filled.Cancel, contentDescription = "Cancel search")
                        }
                    }
                },
                singleLine = true
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.filters.contentQuery != null,
                    onClick = viewModel::toggleContentSearch,
                    label = { Text("Contents") }
                )
                FilterChip(
                    selected = state.filters.useRegex,
                    onClick = { viewModel.setRegex(!state.filters.useRegex) },
                    label = { Text("Regex") }
                )
                FilterChip(
                    selected = state.filters.includeHidden,
                    onClick = { viewModel.setIncludeHidden(!state.filters.includeHidden) },
                    label = { Text("Hidden") }
                )
                androidx.compose.material3.TextButton(onClick = viewModel::search) {
                    Text("Search")
                }
            }

            if (state.searching) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                Text(
                    "Scanned ${state.scanned} · matched ${state.matched}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            when {
                state.results.isNotEmpty() || state.searching -> {
                    if (state.capped) {
                        Text(
                            "Showing first ${state.results.size} results — refine your query.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(state.results, key = { it.path }) { entry ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openResult(navController, entry) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${entry.path.substringBeforeLast('/')} · " +
                                            if (entry.isDirectory) "Folder"
                                            else FileSizeFormatter.format(entry.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                history.isNotEmpty() -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent searches", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Clear",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clickable { viewModel.clearHistory() }
                        )
                    }
                    LazyColumn {
                        items(history, key = { it.query }) { item ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.useHistory(item.query) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(item.query, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }

                else -> EmptyState(
                    icon = Icons.Filled.Search,
                    title = "Search your device",
                    subtitle = "Find files by name, extension or content — nothing leaves your phone.",
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
