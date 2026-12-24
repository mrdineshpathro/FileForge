package com.mrdineshpathro.fileforge.feature.dashboard

import com.mrdineshpathro.fileforge.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mrdineshpathro.fileforge.core.filesystem.FileCategory
import com.mrdineshpathro.fileforge.core.filesystem.FileSizeFormatter
import com.mrdineshpathro.fileforge.core.filesystem.VolumeInfo
import com.mrdineshpathro.fileforge.ui.components.EmptyState
import com.mrdineshpathro.fileforge.ui.components.SectionHeader
import com.mrdineshpathro.fileforge.ui.navigation.Routes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    navController: NavController,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val recents by viewModel.recents.collectAsState()
    val opProgress by viewModel.opProgress.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("FileForge", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Advanced File Manager",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = { navController.navigate(Routes.SETTINGS) }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (state.interruptedOperations > 0) {
                item {
                    InterruptedNotice(
                        count = state.interruptedOperations,
                        onDismiss = viewModel::clearInterruptedNotice
                    )
                }
            }

            if (!state.hasFileAccess) {
                item {
                    PermissionBanner(
                        isPlay = BuildConfig.FLAVOR == "play",
                        onPermissionResult = { viewModel.refresh() }
                    )
                }
            }

            // ---- Storage overview
            item { SectionHeader("Storage") }
            items(state.volumes) { volume ->
                VolumeCard(
                    volume = volume,
                    scanning = state.scanning,
                    scanProgress = state.scanProgress
                )
            }

            if (state.scanning) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }
            }

            // ---- Categories
            val categories = listOf(
                Triple(FileCategory.IMAGE, Icons.Filled.Image, "Images"),
                Triple(FileCategory.VIDEO, Icons.Filled.Movie, "Videos"),
                Triple(FileCategory.AUDIO, Icons.Filled.AudioFile, "Audio"),
                Triple(FileCategory.DOCUMENT, Icons.Filled.Description, "Documents"),
                Triple(FileCategory.APK, Icons.Filled.Android, "APK files"),
                Triple(FileCategory.ARCHIVE, Icons.Filled.Archive, "Archives")
            )
            item { SectionHeader("Quick access") }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    categories.chunked(2).forEach { row ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { (category, icon, label) ->
                                CategoryCard(
                                    label = label,
                                    icon = icon,
                                    count = viewModel.categoryCount(category),
                                    bytes = viewModel.categoryBytes(category),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    // Downloads + large files (computed from the same scan)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CategoryCard(
                            label = "Downloads",
                            icon = Icons.Filled.Download,
                            count = state.scan?.downloadsCount ?: 0,
                            bytes = state.scan?.downloadsBytes ?: 0L,
                            modifier = Modifier.weight(1f)
                        )
                        val largeBytes = state.scan?.largeFiles?.sumOf { it.bytes } ?: 0L
                        CategoryCard(
                            label = "Large files",
                            icon = Icons.Filled.Storage,
                            count = state.scan?.largeFiles?.size ?: 0,
                            bytes = largeBytes,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // ---- Tools
            item { SectionHeader("Tools") }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    ToolRow(
                        icon = Icons.Filled.Search,
                        title = "Search files",
                        subtitle = "By name, type, size, date or content",
                        onClick = { navController.navigate(Routes.SEARCH) }
                    )
                    ToolRow(
                        icon = Icons.Filled.Delete,
                        title = "Recycle bin",
                        subtitle = buildString {
                            append("${state.trashCount} item")
                            if (state.trashCount != 1) append("s")
                            if (state.trashCount > 0) append(" · ${FileSizeFormatter.format(state.trashBytes)}")
                        },
                        onClick = { navController.navigate(Routes.TRASH) }
                    )
                    ToolRow(
                        icon = Icons.Filled.Favorite,
                        title = "Favorites",
                        subtitle = "${state.favoritesCount} saved",
                        onClick = { navController.navigate(Routes.FAVORITES) }
                    )
                    ToolRow(
                        icon = Icons.Filled.SystemUpdate,
                        title = "Software updates",
                        subtitle = if (state.lastCheckError != null) {
                            "Last check failed — tap to retry"
                        } else {
                            "Check for new FileForge releases"
                        },
                        badge = state.updateDialog != null,
                        onClick = { navController.navigate(Routes.UPDATE) }
                    )
                    ToolRow(
                        icon = Icons.Filled.Info,
                        title = "About",
                        subtitle = "Developer, license and links",
                        onClick = { navController.navigate(Routes.ABOUT) }
                    )
                }
            }

            // ---- Recent activity
            item { SectionHeader("Recent activity") }
            if (recents.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Filled.FolderOpen,
                        title = "No recent files yet",
                        subtitle = "Files you open with FileForge will appear here.",
                        modifier = Modifier.height(200.dp)
                    )
                }
            } else {
                items(recents, key = { it.path }) { recent ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                navController.navigate(Routes.explorerAt(recent.path, selectName = null))
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (recent.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                recent.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${FileSizeFormatter.format(recent.sizeBytes)} · ${FileSizeFormatter.formatRelative(recent.accessedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
            item {
                Text(
                    "Files: ${state.scan?.totalFiles ?: 0} · " +
                        (state.scan?.let { FileSizeFormatter.format(it.totalBytes) } ?: "—") +
                        " scanned locally",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    // Operation progress (runs while explorer is elsewhere)
    opProgress?.let { progress ->
        // Lightweight inline indicator at the bottom of the dashboard content is
        // handled by the explorer; here we only surface completion-free state.
    }

    // ---- Update available dialog (section 20.3)
    state.updateDialog?.let { available ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            icon = {
                Icon(
                    Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Update available") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "FileForge ${available.manifest.versionName} is ready to install.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        "Installed ${state.installedVersion} · New ${available.manifest.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        available.manifest.releaseNotes.take(4).joinToString(" • ").ifBlank {
                            "See release notes on GitHub"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.dismissUpdateDialog()
                    navController.navigate(Routes.UPDATE)
                }) { Text("Update now") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.remindTomorrow() }) { Text("Tomorrow") }
                    TextButton(onClick = { viewModel.skipUpdate(available.manifest.versionCode) }) {
                        Text("Skip")
                    }
                }
            }
        )
    }
}

@Composable
private fun VolumeCard(volume: VolumeInfo, scanning: Boolean, scanProgress: String?) {
    val total = volume.totalBytes
    val usable = volume.usableBytes
    val used = (total - usable).coerceAtLeast(0)
    val fraction = if (total > 0) used.toFloat() / total else 0f

    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.size(64.dp),
                    strokeWidth = 6.dp,
                    trackColor = MaterialTheme.colorScheme.outline,
                    color = if (fraction > 0.9f) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
                Text(
                    "${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(volume.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${FileSizeFormatter.format(used)} used of ${FileSizeFormatter.format(total)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    if (volume.isRemovable) "Removable · ${volume.root.absolutePath}"
                    else "Internal storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (scanning) {
                    Text(
                        scanProgress ?: "Scanning storage…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    label: String,
    icon: ImageVector,
    count: Int,
    bytes: Long,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(92.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (count > 0) "$count · ${FileSizeFormatter.format(bytes)}" else "Empty",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badge) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }

        }
    }
}

@Composable
private fun PermissionBanner(isPlay: Boolean, onPermissionResult: () -> Unit) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isPlay) "Media access not granted" else "All files access not granted",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                if (isPlay) {
                    "Allow FileForge to read your photos, videos and music so the " +
                        "explorer, search and viewers can show them."
                } else {
                    "FileForge cannot browse or manage your storage without this permission. " +
                        "Grant it in Android settings to enable the file explorer. " +
                        "Other features keep working."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (isPlay) {
                val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
                ) { onPermissionResult() }
                OutlinedButton(onClick = {
                    val sdk = android.os.Build.VERSION.SDK_INT
                    val perms = if (sdk >= 33) {
                        arrayOf(
                            "android.permission.READ_MEDIA_IMAGES",
                            "android.permission.READ_MEDIA_VIDEO",
                            "android.permission.READ_MEDIA_AUDIO"
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        arrayOf("android.permission.READ_EXTERNAL_STORAGE")
                    }
                    launcher.launch(perms)
                }) {
                    Text("Allow")
                }
            } else {
                val context = androidx.compose.ui.platform.LocalContext.current
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(
                            com.mrdineshpathro.fileforge.core.updater.InstallIntents
                                .allFilesAccessSettings(context)
                        )
                    }
                }) {
                    Text("Open settings")
                }
            }
        }
    }
}

@Composable
private fun InterruptedNotice(count: Int, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Operation interrupted") },
        text = {
            Text(
                "A file operation was still marked as running when FileForge started " +
                    "($count affected). Any partially copied file was removed — the originals " +
                    "were never modified. Re-run the operation if needed."
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}
