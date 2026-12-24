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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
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
import com.mrdineshpathro.fileforge.core.common.DefaultDispatcher
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.database.SearchHistory
import com.mrdineshpathro.fileforge.core.database.SavedSearch
import com.mrdineshpathro.fileforge.core.database.SavedSearchesDao
import com.mrdineshpathro.fileforge.core.database.SearchHistoryDao
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.filesystem.FileCategory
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
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
    val error: String? = null,
    val saved: List<SavedSearch> = emptyList(),
    val filtersExpanded: Boolean = false,
    val excludedDirs: List<String> = emptyList()
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val storageVolumes: StorageVolumes,
    private val searchHistoryDao: SearchHistoryDao,
    private val savedSearchesDao: SavedSearchesDao,
    private val preferences: PreferencesRepository,
    @IoDispatcher private val io: CoroutineDispatcher
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<SearchHistory>>(emptyList())
    val history: StateFlow<List<SearchHistory>> = _history.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            searchHistoryDao.observeRecent(15).collect { list -> _history.value = list }
        }
        viewModelScope.launch {
            savedSearchesDao.observeAll().collect { list -> _state.update { it.copy(saved = list) } }
        }
        viewModelScope.launch {
            preferences.prefs.collect { prefs ->
                _state.update { it.copy(excludedDirs = prefs.excludedDirs) }
            }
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

    fun toggleFilters() {
        _state.update { it.copy(filtersExpanded = !it.filtersExpanded) }
    }

    fun setCategory(category: FileCategory?) {
        _state.update { it.copy(filters = it.filters.copy(category = category)) }
    }

    fun setSizeRange(min: Long?, max: Long?) {
        _state.update { it.copy(filters = it.filters.copy(minBytes = min, maxBytes = max)) }
    }

    fun setModifiedAfter(value: Long?) {
        _state.update { it.copy(filters = it.filters.copy(modifiedAfter = value)) }
    }

    fun saveCurrentSearch(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val query = _state.value.query
        val filters = _state.value.filters
        viewModelScope.launch {
            runCatching {
                savedSearchesDao.insert(
                    SavedSearch(
                        name = trimmed,
                        query = query,
                        filtersJson = json.encodeToString(filters),
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun applySaved(item: SavedSearch) {
        runCatching { json.decodeFromString<SearchFilters>(item.filtersJson) }.onSuccess { filters ->
            _state.update {
                it.copy(query = item.query, filters = filters.copy(query = item.query), results = emptyList())
            }
            search()
        }.onFailure {
            _state.update { s -> s.copy(error = "Saved search could not be loaded") }
        }
    }

    fun deleteSaved(id: Long) {
        viewModelScope.launch { runCatching { savedSearchesDao.delete(id) } }
    }

    fun addExcludedDir(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = preferences.prefs.value.excludedDirs
            if (trimmed !in current) preferences.setExcludedDirs(current + trimmed)
        }
    }

    fun removeExcludedDir(path: String) {
        viewModelScope.launch {
            preferences.setExcludedDirs(preferences.prefs.value.excludedDirs - path)
        }
    }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isBlank() && _state.value.filters.contentQuery == null) return
        searchJob?.cancel()
        val filters = _state.value.filters.copy(
            query = query,
            contentQuery = _state.value.filters.contentQuery,
            excludedDirs = preferences.prefs.value.excludedDirs
        )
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
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    var newExcluded by remember { mutableStateOf("") }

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

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.filtersExpanded,
                    onClick = viewModel::toggleFilters,
                    label = { Text("Filters") }
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    enabled = state.query.isNotBlank(),
                    onClick = {
                        saveName = state.query
                        showSaveDialog = true
                    }
                ) { Text("Save search") }
            }

            if (state.filtersExpanded) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.filters.category == null,
                            onClick = { viewModel.setCategory(null) },
                            label = { Text("All types") }
                        )
                        FileCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = state.filters.category == cat,
                                onClick = {
                                    viewModel.setCategory(if (state.filters.category == cat) null else cat)
                                },
                                label = { Text(cat.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var sizeMenu by remember { mutableStateOf(false) }
                        val sizeActive = state.filters.minBytes != null || state.filters.maxBytes != null
                        Box {
                            FilterChip(
                                selected = sizeActive,
                                onClick = { sizeMenu = true },
                                label = { Text(sizeLabel(state.filters.minBytes, state.filters.maxBytes)) }
                            )
                            DropdownMenu(expanded = sizeMenu, onDismissRequest = { sizeMenu = false }) {
                                DropdownMenuItem(text = { Text("Any size") }, onClick = {
                                    viewModel.setSizeRange(null, null); sizeMenu = false
                                })
                                DropdownMenuItem(text = { Text("Under 1 MB") }, onClick = {
                                    viewModel.setSizeRange(null, 1_048_575L); sizeMenu = false
                                })
                                DropdownMenuItem(text = { Text("1 – 10 MB") }, onClick = {
                                    viewModel.setSizeRange(1_048_576L, 10_485_760L); sizeMenu = false
                                })
                                DropdownMenuItem(text = { Text("10 – 100 MB") }, onClick = {
                                    viewModel.setSizeRange(10_485_761L, 104_857_600L); sizeMenu = false
                                })
                                DropdownMenuItem(text = { Text("Over 100 MB") }, onClick = {
                                    viewModel.setSizeRange(104_857_601L, null); sizeMenu = false
                                })
                            }
                        }
                        var dateMenu by remember { mutableStateOf(false) }
                        Box {
                            FilterChip(
                                selected = state.filters.modifiedAfter != null,
                                onClick = { dateMenu = true },
                                label = { Text(dateLabel(state.filters.modifiedAfter)) }
                            )
                            DropdownMenu(expanded = dateMenu, onDismissRequest = { dateMenu = false }) {
                                DropdownMenuItem(text = { Text("Any time") }, onClick = {
                                    viewModel.setModifiedAfter(null); dateMenu = false
                                })
                                DropdownMenuItem(text = { Text("Today") }, onClick = {
                                    viewModel.setModifiedAfter(startOfToday()); dateMenu = false
                                })
                                DropdownMenuItem(text = { Text("Last 7 days") }, onClick = {
                                    viewModel.setModifiedAfter(System.currentTimeMillis() - 7L * 86_400_000); dateMenu = false
                                })
                                DropdownMenuItem(text = { Text("Last 30 days") }, onClick = {
                                    viewModel.setModifiedAfter(System.currentTimeMillis() - 30L * 86_400_000); dateMenu = false
                                })
                                DropdownMenuItem(text = { Text("Last year") }, onClick = {
                                    viewModel.setModifiedAfter(System.currentTimeMillis() - 365L * 86_400_000); dateMenu = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = state.filters.extension,
                        onValueChange = viewModel::setExtension,
                        singleLine = true,
                        label = { Text("Extension contains") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Excluded folders", style = MaterialTheme.typography.labelMedium)
                    if (state.excludedDirs.isEmpty()) {
                        Text(
                            "No folders excluded from search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.excludedDirs.forEach { dir ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                dir,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.removeExcludedDir(dir) }) { Text("Remove") }
                        }
                    }
                    // excluded dirs come from prefs; reflect them in the panel
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newExcluded,
                            onValueChange = { newExcluded = it },
                            singleLine = true,
                            label = { Text("Folder path to exclude") },
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            enabled = newExcluded.isNotBlank(),
                            onClick = {
                                viewModel.addExcludedDir(newExcluded)
                                newExcluded = ""
                            }
                        ) { Text("Add") }
                    }
                }
            }

            if (state.saved.isNotEmpty() && state.results.isEmpty() && !state.searching) {
                Text(
                    "Saved searches",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                state.saved.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.applySaved(item) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                item.query.ifBlank { "filters only" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = { viewModel.deleteSaved(item.id) }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Delete saved search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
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

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save search") },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    singleLine = true,
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = saveName.isNotBlank(),
                    onClick = {
                        viewModel.saveCurrentSearch(saveName)
                        showSaveDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun sizeLabel(min: Long?, max: Long?): String = when {
    min == null && max == null -> "Any size"
    min == null && max == 1_048_575L -> "Under 1 MB"
    min == 1_048_576L && max == 10_485_760L -> "1 – 10 MB"
    min == 10_485_761L && max == 104_857_600L -> "10 – 100 MB"
    min == 104_857_601L && max == null -> "Over 100 MB"
    else -> "Custom size"
}

private fun dateLabel(after: Long?): String {
    if (after == null) return "Any time"
    val now = System.currentTimeMillis()
    val day = 86_400_000L
    return when {
        after <= startOfToday() && after > startOfToday() - day -> "Today"
        after > now - 7L * day -> "Last 7 days"
        after > now - 30L * day -> "Last 30 days"
        after > now - 365L * day -> "Last year"
        else -> "Custom date"
    }
}

private fun startOfToday(): Long {
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
    cal.set(java.util.Calendar.MINUTE, 0)
    cal.set(java.util.Calendar.SECOND, 0)
    cal.set(java.util.Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}
