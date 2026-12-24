@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.mrdineshpathro.fileforge.feature.viewer

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.mrdineshpathro.fileforge.core.filesystem.ViewerKind
import com.mrdineshpathro.fileforge.core.filesystem.ViewerKinds
import com.mrdineshpathro.fileforge.ui.components.CenteredLoading
import com.mrdineshpathro.fileforge.ui.components.ConfirmDialog
import com.mrdineshpathro.fileforge.ui.components.EmptyState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// --------------------------------------------------------------- dispatcher

@Composable
fun ViewerScreen(path: String, navController: NavController) {
    val kind = remember(path) { ViewerKinds.of(path) }
    val back: () -> Unit = { navController.navigateUp() }
    when (kind) {
        ViewerKind.IMAGE -> ImageViewer(path, back)
        ViewerKind.TEXT -> TextEditor(path, back)
        ViewerKind.MEDIA -> MediaViewer(path, back)
        ViewerKind.PDF -> PdfViewer(path, back)
        null -> LaunchedEffect(path) { navController.navigateUp() }
    }
}

// ------------------------------------------------------------- image viewer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageViewer(path: String, onBack: () -> Unit) {
    val file = remember(path) { File(path) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val transformState = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        if (scale <= 1.01f) {
            offset = androidx.compose.ui.geometry.Offset.Zero
        } else {
            offset += pan
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(file.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF101214))
                .pointerInput(path) {
                    detectTapGestures(onDoubleTap = {
                        scale = if (scale > 1.2f) 1f else 2.5f
                        if (scale == 1f) offset = androidx.compose.ui.geometry.Offset.Zero
                    })
                }
        ) {
            AsyncImage(
                model = file,
                contentDescription = file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(transformState)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
    }
}

// -------------------------------------------------------------- text editor

private const val EDIT_LIMIT_BYTES = 5_000_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextEditor(path: String, onBack: () -> Unit) {
    val file = remember(path) { File(path) }
    var content by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var dirty by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun leave() {
        if (dirty) confirmLeave = true else onBack()
    }
    BackHandler(enabled = content != null && !confirmLeave) { leave() }

    LaunchedEffect(path) {
        content = null
        loadError = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) error("File not found")
                if (file.length() > EDIT_LIMIT_BYTES) error("File is too large to edit (5 MB limit)")
                val bytes = file.readBytes()
                if (bytes.copyOfRange(0, minOf(bytes.size, 8000)).contains(0.toByte())) {
                    error("This looks like a binary file")
                }
                String(bytes, Charsets.UTF_8)
            }
        }
        result.fold(
            onSuccess = { text ->
                content = text
                dirty = false
            },
            onFailure = { loadError = it.message ?: "Could not open file" }
        )
    }

    val transformation = remember(path) { SyntaxHighlight.transformation(file.name) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(file.name, maxLines = 1)
                },
                navigationIcon = {
                    IconButton(onClick = { leave() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Text(
                        if (dirty) "Unsaved" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        enabled = content != null && loadError == null && dirty,
                        onClick = {
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    runCatching {
                                        if (!file.canWrite()) error("File is read-only")
                                        file.writeText(content ?: "")
                                    }
                                }
                                saved.fold(
                                    onSuccess = { dirty = false },
                                    onFailure = { snackbar.showSnackbar(it.message ?: "Save failed") }
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save")
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                content == null && loadError == null -> CenteredLoading()
                loadError != null -> EmptyState(
                    icon = Icons.Filled.Info,
                    title = "Cannot edit this file",
                    subtitle = loadError ?: ""
                )
                else -> androidx.compose.foundation.text.BasicTextField(
                    value = content ?: "",
                    onValueChange = {
                        content = it
                        dirty = true
                    },
                    visualTransformation = transformation,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
            }
        }
    }

    if (confirmLeave) {
        ConfirmDialog(
            title = "Discard changes?",
            message = "Your edits to ${file.name} have not been saved.",
            confirmText = "Discard",
            destructive = true,
            onConfirm = {
                confirmLeave = false
                onBack()
            },
            onDismiss = { confirmLeave = false }
        )
    }
}

// -------------------------------------------------------------- media player

private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "flv", "ts")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaViewer(path: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val file = remember(path) { File(path) }
    val isVideo = remember(path) { file.extension.lowercase() in VIDEO_EXTS }

    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    var position by remember(player) { mutableStateOf(0L) }
    var duration by remember(player) { mutableStateOf(0L) }
    LaunchedEffect(player) {
        while (true) {
            playing = player.isPlaying
            position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            kotlinx.coroutines.delay(500)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(file.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            if (isVideo) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        }
                    },
                    update = { it.player = player },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color(0xFF161B22)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            file.name,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                        Icon(
                            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play"
                        )
                    }
                    Text(formatTime(position), style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = position.toFloat().coerceAtMost(duration.toFloat().coerceAtLeast(1f)),
                        onValueChange = { player.seekTo(it.toLong()) },
                        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                        modifier = Modifier.weight(1f)
                    )
                    Text(formatTime(duration), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

// ---------------------------------------------------------------- pdf viewer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfViewer(path: String, onBack: () -> Unit) {
    val file = remember(path) { File(path) }
    var pageCount by remember { mutableStateOf(0) }
    var currentPage by remember { mutableStateOf(0) }
    var openError by remember { mutableStateOf<String?>(null) }

    val renderer = remember(path) {
        runCatching {
            val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(fd).also { pageCount = it.pageCount }
        }.onFailure {
            openError = it.message ?: "Could not open PDF"
        }.getOrNull()
    }
    DisposableEffect(renderer) {
        onDispose { renderer?.close() }
    }

    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(currentPage, renderer) {
        pageBitmap = null
        val r = renderer ?: return@LaunchedEffect
        pageBitmap = withContext(Dispatchers.IO) {
            runCatching {
                r.openPage(currentPage).use { page ->
                    val bmp = Bitmap.createBitmap(
                        page.width.coerceAtLeast(1),
                        page.height.coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(AndroidColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (pageCount > 0) "${file.name} · ${currentPage + 1}/$pageCount"
                        else file.name,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF303236)),
            contentAlignment = Alignment.Center
        ) {
            when {
                openError != null -> EmptyState(
                    icon = Icons.Filled.Info,
                    title = "Cannot open PDF",
                    subtitle = openError ?: ""
                )
                pageCount == 0 -> CenteredLoading()
                pageBitmap == null -> CenteredLoading()
                else -> Image(
                    bitmap = pageBitmap!!.asImageBitmap(),
                    contentDescription = "Page ${currentPage + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .pointerInput(pageCount) {
                            detectTapGestures(onTap = { offset ->
                                currentPage = if (offset.x > size.width * 0.66f) {
                                    (currentPage + 1).coerceAtMost(pageCount - 1)
                                } else if (offset.x < size.width * 0.33f) {
                                    (currentPage - 1).coerceAtLeast(0)
                                } else {
                                    currentPage
                                }
                            })
                        }
                )
            }
            if (pageCount > 1 && openError == null) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = currentPage > 0,
                        onClick = { currentPage-- }
                    ) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
                    LinearProgressIndicator(
                        progress = { (currentPage + 1f) / pageCount },
                        modifier = Modifier.width(140.dp)
                    )
                    IconButton(
                        enabled = currentPage < pageCount - 1,
                        onClick = { currentPage++ }
                    ) { Text("›", style = MaterialTheme.typography.headlineSmall) }
                }
            }
        }
    }
}
