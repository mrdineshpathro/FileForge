package com.mrdineshpathro.fileforge.feature.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

private const val GITHUB = "https://github.com/mrdineshpathro/FileForge"
private const val DEVELOPER = "https://github.com/mrdineshpathro"
private const val INSTAGRAM = "https://www.instagram.com/mr_dineshpatro"
private const val COFFEE = "https://buymeacoffee.com/mrdineshpathro"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
private const val ISSUES = "https://github.com/mrdineshpathro/FileForge/issues"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(navController: NavController) {
    val context = LocalContext.current
    val version = rememberVersionName(context)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About") },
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
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("FileForge", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Advanced File Manager · v$version",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "A fast, lightweight, privacy-focused file manager. " +
                            "No accounts, no ads, no tracking — fully offline for local file management.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Developer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Dinesh Pathro",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    LinkRow(Icons.Filled.Code, "GitHub · mrdineshpathro", DEVELOPER, context)
                    LinkRow(Icons.Filled.Favorite, "Instagram · mr_dineshpatro", INSTAGRAM, context)
                    LinkRow(Icons.Filled.Coffee, "Buy Me a Coffee", COFFEE, context)
                }
            }

            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Project", style = MaterialTheme.typography.titleMedium)
                    LinkRow(Icons.Filled.Info, "Source repository", GITHUB, context)
                    LinkRow(Icons.Filled.Security, "Privacy policy", "$GITHUB/blob/main/PRIVACY.md", context)
                    LinkRow(Icons.Filled.Description, "Changelog", "$GITHUB/blob/main/CHANGELOG.md", context)
                    LinkRow(Icons.Filled.Code, "Report an issue", ISSUES, context)
                    LinkRow(Icons.Filled.Info, "License · GPL-3.0", LICENSE_URL, context)
                }
            }

            TextButton(onClick = { showLicenses(context) }) {
                Text("Open-source licenses")
            }

            Text(
                "FileForge is free software licensed under the GNU General Public License v3.0. " +
                    "This build is distributed outside Google Play; installation and update " +
                    "verification details are documented in the repository.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun rememberVersionName(context: android.content.Context): String =
    androidx.compose.runtime.remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

@Composable
private fun LinkRow(icon: ImageVector, label: String, url: String, context: android.content.Context) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            Modifier
                .weight(1f)
                .clickable {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

private fun showLicenses(context: android.content.Context) {
    val text = """
        FileForge dependencies and licenses:

        • AndroidX (Apache License 2.0) — android.google.com/androidx
        • Jetpack Compose & Material 3 (Apache License 2.0)
        • Kotlin standard library (Apache License 2.0)
        • Dagger / Hilt (Apache License 2.0)
        • Room (Apache License 2.0)
        • DataStore (Apache License 2.0)
        • WorkManager (Apache License 2.0)
        • OkHttp (Apache License 2.0)
        • kotlinx.serialization (Apache License 2.0)
        • Coil (Apache License 2.0)
        • Material Icons (Apache License 2.0)

        FileForge itself: GNU GPL v3.0
    """.trimIndent()
    val builder = android.app.AlertDialog.Builder(context)
    builder.setTitle("Open-source licenses")
    builder.setMessage(text)
    builder.setPositiveButton("Close", null)
    builder.show()
}
