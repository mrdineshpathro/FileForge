package com.mrdineshpathro.fileforge.core.updater

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import com.mrdineshpathro.fileforge.core.common.toUserMessage
import com.mrdineshpathro.fileforge.core.datastore.PreferencesRepository
import com.mrdineshpathro.fileforge.core.database.DownloadState
import com.mrdineshpathro.fileforge.core.database.FileOperation
import com.mrdineshpathro.fileforge.core.database.UpdateDao
import com.mrdineshpathro.fileforge.core.database.UpdateHistory
import com.mrdineshpathro.fileforge.core.filesystem.Hashing
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

enum class CheckPhase { IDLE, CHECKING, AVAILABLE, UP_TO_DATE, FAILED }

data class CheckUiState(
    val phase: CheckPhase = CheckPhase.IDLE,
    val outcome: UpdateCheckOutcome? = null,
    val lastCheckAt: Long = 0
)

sealed interface DownloadUiState {
    data class Running(val bytes: Long, val total: Long, val speedPerSecond: Long) : DownloadUiState
    data class Verifying(val bytes: Long) : DownloadUiState
    data class Ready(val path: String, val versionName: String, val versionCode: Long) : DownloadUiState
    data class Failed(val message: String) : DownloadUiState
}

sealed interface UpdateEvent {
    data class Message(val text: String) : UpdateEvent
    data object RequestInstallPermission : UpdateEvent
    data class InstallFailed(val text: String) : UpdateEvent
    data object InstallStarted : UpdateEvent
}

/**
 * Orchestrates: metadata fetch → signature verification → version comparison →
 * download → checksum/signature/package verification → system install prompt.
 */
@Singleton
class UpdateRepository @Inject constructor(
    private val client: GitHubUpdateClient,
    private val verifier: UpdateVerifier,
    private val apkVerifier: ApkVerifier,
    private val installer: UpdateInstaller,
    private val prefs: PreferencesRepository,
    private val updateDao: UpdateDao,
    private val http: OkHttpClient,
    private val json: Json,
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher
) {

    private val scope = CoroutineScope(SupervisorJob() + io)

    private val _checkState = MutableStateFlow(CheckUiState())
    val checkState: StateFlow<CheckUiState> = _checkState.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadUiState?>(null)
    val downloadState: StateFlow<DownloadUiState?> = _downloadState.asStateFlow()

    private val _events = MutableSharedFlow<UpdateEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UpdateEvent> = _events.asSharedFlow()

    private var downloadJob: Job? = null

    val canInstallUpdates: Boolean get() = installer.canInstall()

    fun installedVersionCode(): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    } catch (e: Exception) {
        0L
    }

    fun installedVersionName(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (e: Exception) {
        "unknown"
    }

    /**
     * Runs a check. [manual] bypasses interval/throttle rules.
     * Failures never report "up to date" — they surface as [UpdateCheckOutcome.Failed].
     */
    suspend fun check(manual: Boolean): UpdateCheckOutcome = withContext(io) {
        val current = prefs.prefs.value
        val now = System.currentTimeMillis()

        if (!manual) {
            if (!current.updateAutoCheck) return@withContext UpdateCheckOutcome.UpToDate(now)
            if (current.updateRemindUntil > now) return@withContext UpdateCheckOutcome.UpToDate(now)
            val intervalMs = current.updateIntervalHours * 3_600_000L
            if (current.updateLastCheckAt > 0 && now - current.updateLastCheckAt < intervalMs) {
                return@withContext UpdateCheckOutcome.NotModified(current.updateLastCheckAt)
            }
        }

        _checkState.value = CheckUiState(CheckPhase.CHECKING)
        val outcome = performCheck(current.updateChannel.name, current.updateEtag, manual)
        recordCheck(outcome)
        _checkState.value = when (outcome) {
            is UpdateCheckOutcome.Available -> CheckUiState(CheckPhase.AVAILABLE, outcome, System.currentTimeMillis())
            is UpdateCheckOutcome.UpToDate -> CheckUiState(CheckPhase.UP_TO_DATE, outcome, System.currentTimeMillis())
            is UpdateCheckOutcome.NotModified -> CheckUiState(CheckPhase.UP_TO_DATE, outcome, System.currentTimeMillis())
            is UpdateCheckOutcome.Failed -> CheckUiState(CheckPhase.FAILED, outcome, System.currentTimeMillis())
        }
        outcome
    }

    private suspend fun performCheck(
        channel: String,
        etag: String?,
        manual: Boolean
    ): UpdateCheckOutcome {
        var fetch = client.fetchLatestRelease(channel, etag)
        if (fetch is GitHubUpdateClient.ReleaseFetch.NotModified && etag != null) {
            // Cached response without usable content: refetch once without the ETag.
            fetch = client.fetchLatestRelease(channel, null)
        }

        val release = when (fetch) {
            is GitHubUpdateClient.ReleaseFetch.Found -> fetch.release
            GitHubUpdateClient.ReleaseFetch.NotModified -> {
                val cached = cachedManifest()
                return if (cached != null && cached.versionCode > installedVersionCode()) {
                    UpdateCheckOutcome.NotModified(prefs.prefs.value.updateCachedAt)
                } else {
                    UpdateCheckOutcome.UpToDate(System.currentTimeMillis())
                }
            }
            is GitHubUpdateClient.ReleaseFetch.RateLimited -> {
                val retry = fetch.retryAtEpochSeconds?.let { it * 1000 - System.currentTimeMillis() }
                return UpdateCheckOutcome.Failed(
                    UpdateCheckOutcome.Failed.Reason.RATE_LIMITED,
                    fetch.message + (retry?.let { " — retry in ${it / 60000} min" } ?: "")
                )
            }
            is GitHubUpdateClient.ReleaseFetch.NotFound ->
                return UpdateCheckOutcome.Failed(UpdateCheckOutcome.Failed.Reason.NO_RELEASES, fetch.message)
            is GitHubUpdateClient.ReleaseFetch.ServerError ->
                return UpdateCheckOutcome.Failed(UpdateCheckOutcome.Failed.Reason.SERVER_ERROR, "HTTP ${fetch.code}")
            is GitHubUpdateClient.ReleaseFetch.NetworkError ->
                return UpdateCheckOutcome.Failed(UpdateCheckOutcome.Failed.Reason.NO_NETWORK, fetch.message)
            is GitHubUpdateClient.ReleaseFetch.InvalidBody ->
                return UpdateCheckOutcome.Failed(UpdateCheckOutcome.Failed.Reason.INVALID_METADATA, fetch.message)
        }

        // 1. Locate and verify the signed update manifest for this release.
        val manifestAsset = release.assets.firstOrNull { it.name == UPDATE_MANIFEST_NAME }
            ?: return UpdateCheckOutcome.Failed(
                UpdateCheckOutcome.Failed.Reason.INVALID_METADATA,
                "Release ${release.tag_name} has no $UPDATE_MANIFEST_NAME"
            )
        val signatureAsset = release.assets.firstOrNull { it.name == UPDATE_SIGNATURE_NAME }
            ?: return UpdateCheckOutcome.Failed(
                UpdateCheckOutcome.Failed.Reason.BAD_SIGNATURE,
                "Release ${release.tag_name} has no $UPDATE_SIGNATURE_NAME"
            )

        val manifestBytes = client.downloadBytes(manifestAsset.browser_download_url)
            ?: return UpdateCheckOutcome.Failed(UpdateCheckOutcome.Failed.Reason.NO_NETWORK, "Could not download update metadata")
        val signatureBytes = client.downloadBytes(signatureAsset.browser_download_url)
            ?: return UpdateCheckOutcome.Failed(UpdateCheckOutcome.Failed.Reason.BAD_SIGNATURE, "Could not download update signature")

        if (!signatureVerifies(manifestBytes, signatureBytes)) {
            return UpdateCheckOutcome.Failed(
                UpdateCheckOutcome.Failed.Reason.BAD_SIGNATURE,
                "Update manifest signature is invalid"
            )
        }

        val manifest = verifier.parseAndValidate(
            manifestBytes,
            expectedApplicationId = context.packageName,
            expectedMinimumSdk = android.os.Build.VERSION.SDK_INT
        ) ?: return UpdateCheckOutcome.Failed(
            UpdateCheckOutcome.Failed.Reason.BAD_MANIFEST,
            "Update manifest failed validation"
        )

        // Persist verified metadata for offline display / ETag caching.
        prefs.setCachedManifest(json.encodeToString(UpdateManifest.serializer(), manifest), System.currentTimeMillis())
        if (fetch is GitHubUpdateClient.ReleaseFetch.Found && fetch.etag != null) {
            prefs.setEtag(fetch.etag)
        }
        prefs.setLastCheck(System.currentTimeMillis())

        val installed = installedVersionCode()
        return when {
            manifest.versionCode <= installed ->
                UpdateCheckOutcome.UpToDate(System.currentTimeMillis())
            manifest.versionCode == prefs.prefs.value.updateSkipVersionCode && !manual ->
                UpdateCheckOutcome.UpToDate(System.currentTimeMillis())
            else -> {
                val apk = manifest.assets.firstOrNull {
                    it.name.endsWith(".apk") && (it.architecture == "universal" || it.name.contains("universal"))
                } ?: manifest.assets.firstOrNull { it.name.endsWith(".apk") }
                    ?: return UpdateCheckOutcome.Failed(
                        UpdateCheckOutcome.Failed.Reason.INVALID_METADATA,
                        "Release has no APK asset"
                    )
                UpdateCheckOutcome.Available(
                    manifest = manifest,
                    apkAsset = apk,
                    releaseTag = release.tag_name,
                    releaseNotes = release.body,
                    publishedAt = release.published_at
                )
            }
        }
    }

    private fun signatureVerifies(payload: ByteArray, signatureBytes: ByteArray): Boolean {
        if (verifier.verifyManifest(payload, signatureBytes)) return true
        // Accept base64-encoded detached signatures as well.
        val decoded = runCatching {
            java.util.Base64.getDecoder().decode(signatureBytes.decodeToString().trim())
        }.getOrNull() ?: return false
        return verifier.verifyManifest(payload, decoded)
    }

    private suspend fun cachedManifest(): UpdateManifest? {
        val raw = prefs.prefs.value.updateCachedManifestJson ?: return null
        return runCatching {
            json.decodeFromString(UpdateManifest.serializer(), raw)
        }.getOrNull()
    }

    private suspend fun recordCheck(outcome: UpdateCheckOutcome) {
        val manifest = (outcome as? UpdateCheckOutcome.Available)?.manifest
        val (result, detail) = when (outcome) {
            is UpdateCheckOutcome.Available -> UpdateHistory.RESULT_AVAILABLE to outcome.manifest.versionName
            is UpdateCheckOutcome.UpToDate -> UpdateHistory.RESULT_UP_TO_DATE to null
            is UpdateCheckOutcome.NotModified -> UpdateHistory.RESULT_UP_TO_DATE to "cached"
            is UpdateCheckOutcome.Failed -> UpdateHistory.RESULT_ERROR to (outcome.detail ?: outcome.reason.name)
        }
        runCatching {
            updateDao.insert(
                UpdateHistory(
                    versionName = manifest?.versionName ?: installedVersionName(),
                    versionCode = manifest?.versionCode ?: installedVersionCode(),
                    checkedAt = System.currentTimeMillis(),
                    result = result,
                    detail = detail
                )
            )
        }
    }

    // ------------------------------------------------------------------ download

    fun startDownload(asset: UpdateAsset, versionName: String, versionCode: Long) {
        if (downloadJob?.isActive == true) return
        if (!GitHubUpdateClient.isTrustedDownloadUrl(asset.downloadUrl)) {
            _downloadState.value = DownloadUiState.Failed("Refusing untrusted download URL")
            return
        }
        downloadJob = scope.launch {
            performDownload(asset, versionName, versionCode)
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = null
        scope.launch { runCatching { updateDao.clearDownloadState() } }
    }

    private suspend fun performDownload(asset: UpdateAsset, versionName: String, versionCode: Long) {
        withContext(io) {
            val dir = File(context.getExternalFilesDir("updates") ?: File(context.filesDir, "updates"))
            dir.mkdirs()
            val target = File(dir, asset.name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            val resumeFrom = if (target.exists()) target.length() else 0L
            val expectedTotal = asset.sizeBytes.takeIf { it > 0 }

            if (expectedTotal != null && resumeFrom == expectedTotal) {
                // Already fully downloaded: go straight to verification.
                _downloadState.value = DownloadUiState.Verifying(resumeFrom)
                finishDownload(target, asset, versionName, versionCode)
                return@withContext
            }

            val request = Request.Builder()
                .url(asset.downloadUrl)
                .header("User-Agent", GitHubUpdateClient.USER_AGENT)
                .apply { if (resumeFrom > 0) header("Range", "bytes=$resumeFrom-") }
                .get()
                .build()

            val digest = MessageDigest.getInstance("SHA-256")
            // If resuming we cannot cheaply re-hash the prefix: restart hashing by
            // re-reading the existing prefix first (keeps checksum verification exact).
            if (resumeFrom > 0 && target.exists()) {
                target.inputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        digest.update(buf, 0, r)
                    }
                }
            }

            try {
                http.newBuilder().readTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build()
                    .newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            val msg = when (response.code) {
                                403, 429 -> "Download rate-limited by the server"
                                404 -> "Update file not found on the server"
                                else -> "Download failed (HTTP ${response.code})"
                            }
                            _downloadState.value = DownloadUiState.Failed(msg)
                            persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, resumeFrom)
                            return@withContext
                        }
                        val body = response.body ?: run {
                            _downloadState.value = DownloadUiState.Failed("Empty response")
                            return@withContext
                        }
                        val append = response.code == 206 && resumeFrom > 0
                        if (!append && target.exists()) target.delete()
                        val total = body.contentLength().takeIf { it > 0 }?.let { it + if (append) resumeFrom else 0 }
                            ?: expectedTotal ?: -1L

                        var written = if (append) resumeFrom else 0L
                        val started = System.currentTimeMillis()
                        var lastEmit = 0L
                        FileOutputStream(target, append).use { output ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buf)
                                    if (read < 0) break
                                    output.write(buf, 0, read)
                                    digest.update(buf, 0, read)
                                    written += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmit > 200) {
                                        lastEmit = now
                                        val elapsed = (now - started).coerceAtLeast(1)
                                        val speed = (written - resumeFrom) * 1000 / elapsed
                                        _downloadState.value = DownloadUiState.Running(written, total, speed)
                                        persistDownloadState(target, asset, versionCode, DownloadState.STATUS_DOWNLOADING, written)
                                    }
                                }
                                output.flush()
                            }
                        }

                        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                        if (expectedTotal != null && written != expectedTotal) {
                            runCatching { target.delete() }
                            _downloadState.value = DownloadUiState.Failed("Size mismatch (expected $expectedTotal, got $written)")
                            persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, written)
                            return@withContext
                        }
                        if (asset.sha256.isNotBlank() && !actualSha.equals(asset.sha256, ignoreCase = true)) {
                            runCatching { target.delete() }
                            _downloadState.value = DownloadUiState.Failed("Checksum verification failed — download discarded")
                            persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, written)
                            return@withContext
                        }
                    }
            } catch (e: kotlinx.coroutines.CancellationException) {
                persistDownloadState(target, asset, versionCode, DownloadState.STATUS_PAUSED, target.length())
                throw e
            } catch (e: IOException) {
                _downloadState.value = DownloadUiState.Failed("Network error: ${e.message}")
                persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, target.length())
                return@withContext
            }

            _downloadState.value = DownloadUiState.Verifying(writtenOr(target))
            finishDownload(target, asset, versionName, versionCode)
        }
    }

    private fun writtenOr(target: File): Long = target.length()

    private suspend fun finishDownload(target: File, asset: UpdateAsset, versionName: String, versionCode: Long) {
        if (!target.exists()) {
            _downloadState.value = DownloadUiState.Failed("Downloaded file is missing")
            return
        }
        // Independent size check against the manifest asset.
        if (asset.sizeBytes > 0 && target.length() != asset.sizeBytes) {
            runCatching { target.delete() }
            _downloadState.value = DownloadUiState.Failed("File size does not match release metadata")
            persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, 0)
            return
        }
        // Independent SHA-256 check (defense in depth; also done while streaming).
        if (asset.sha256.isNotBlank()) {
            val actual = Hashing.sha256(target)
            if (!actual.equals(asset.sha256, ignoreCase = true)) {
                runCatching { target.delete() }
                _downloadState.value = DownloadUiState.Failed("Checksum verification failed — file deleted")
                persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, 0)
                return
            }
        }
        // Package-level verification: name, version, signing certificate, min SDK.
        when (val outcome = apkVerifier.verify(target, versionCode, context.packageName)) {
            is VerificationOutcome.Rejected -> {
                runCatching { target.delete() }
                _downloadState.value = DownloadUiState.Failed("APK rejected: ${outcome.reason}")
                persistDownloadState(target, asset, versionCode, DownloadState.STATUS_FAILED, 0)
            }
            is VerificationOutcome.Verified -> {
                persistDownloadState(target, asset, versionCode, DownloadState.STATUS_VERIFIED, target.length())
                _downloadState.value = DownloadUiState.Ready(target.absolutePath, versionName, versionCode)
            }
        }
    }

    private suspend fun persistDownloadState(
        target: File,
        asset: UpdateAsset,
        versionCode: Long,
        status: String,
        bytes: Long
    ) {
        runCatching {
            updateDao.upsertDownloadState(
                DownloadState(
                    versionName = asset.name,
                    versionCode = versionCode,
                    url = asset.downloadUrl,
                    filePath = target.absolutePath,
                    totalBytes = asset.sizeBytes,
                    downloadedBytes = bytes,
                    sha256Expected = asset.sha256,
                    status = status,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    // ------------------------------------------------------------------ install

    /** Launches the system install UI for a verified download. */
    fun requestInstall(path: String): Boolean {
        val file = File(path)
        if (!file.exists()) {
            _events.tryEmit(UpdateEvent.Message("Downloaded file no longer exists"))
            return false
        }
        if (!installer.canInstall()) {
            _events.tryEmit(UpdateEvent.Message("This build receives updates through Google Play"))
            return false
        }
        if (!installer.hasInstallPermission()) {
            _events.tryEmit(UpdateEvent.RequestInstallPermission)
            return false
        }
        val result = installer.install(file)
        return if (result.isSuccess) {
            _events.tryEmit(UpdateEvent.InstallStarted)
            true
        } else {
            _events.tryEmit(UpdateEvent.InstallFailed(result.exceptionOrNull()?.message ?: "Install failed"))
            false
        }
    }

    fun openInstallPermissionSettings() {
        runCatching { context.startActivity(InstallIntents.unknownSourcesSettings(context).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun clearSkipVersion() {
        scope.launch { prefs.setSkipVersion(0) }
    }

    fun skipVersion(versionCode: Long) {
        scope.launch { prefs.setSkipVersion(versionCode) }
    }

    fun remindLater(hours: Int = 24) {
        scope.launch { prefs.setRemindUntil(System.currentTimeMillis() + hours * 3_600_000L) }
    }

    fun discardDownload() {
        cancelDownload()
        scope.launch { runCatching { updateDao.clearDownloadState() } }
        _downloadState.value = null
    }

    companion object {
        const val UPDATE_MANIFEST_NAME = "update.json"
        const val UPDATE_SIGNATURE_NAME = "update.json.sig"
        const val APK_ASSET_NAME = "FileForge.apk"
    }
}
