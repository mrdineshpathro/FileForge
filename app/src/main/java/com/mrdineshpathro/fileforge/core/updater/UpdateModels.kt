package com.mrdineshpathro.fileforge.core.updater

import kotlinx.serialization.Serializable

/**
 * Signed release manifest published as `update.json` on every GitHub release.
 * The signature (`update.json.sig`) is verified against the public key embedded
 * in the application before any content is trusted.
 */
@Serializable
data class UpdateManifest(
    val schemaVersion: Int = 1,
    val applicationId: String,
    val versionName: String,
    val versionCode: Long,
    val channel: String = "stable",
    val minimumSdk: Int = 26,
    val releaseDate: String = "",
    val releaseNotes: List<String> = emptyList(),
    val assets: List<UpdateAsset> = emptyList()
)

@Serializable
data class UpdateAsset(
    val name: String,
    val architecture: String = "universal",
    val downloadUrl: String,
    val sizeBytes: Long = 0,
    val sha256: String = ""
)

/** Raw GitHub Releases API structures (subset we consume). */
@Serializable
data class GitHubRelease(
    val tag_name: String = "",
    val name: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val published_at: String? = null,
    val body: String? = null,
    val assets: List<GitHubAsset> = emptyList()
)

@Serializable
data class GitHubAsset(
    val name: String = "",
    val size: Long = 0,
    val browser_download_url: String = "",
    val content_type: String? = null
)

sealed interface UpdateCheckOutcome {
    data class Available(
        val manifest: UpdateManifest,
        val apkAsset: UpdateAsset,
        val releaseTag: String,
        val releaseNotes: String?,
        val publishedAt: String?
    ) : UpdateCheckOutcome

    data class UpToDate(val checkedAt: Long) : UpdateCheckOutcome
    data class NotModified(val cachedAt: Long) : UpdateCheckOutcome
    data class Failed(val reason: Reason, val detail: String? = null) : UpdateCheckOutcome {
        enum class Reason {
            NO_NETWORK,
            RATE_LIMITED,
            NO_RELEASES,
            INVALID_METADATA,
            BAD_SIGNATURE,
            BAD_MANIFEST,
            SERVER_ERROR,
            RATE_LIMITED_RETRY
        }
    }
}

sealed interface DownloadOutcome {
    data class Progress(
        val bytes: Long,
        val total: Long,
        val speedPerSecond: Long
    ) : DownloadOutcome

    data class Completed(val path: String, val sha256: String, val sizeBytes: Long) : DownloadOutcome
    data class Failed(val message: String) : DownloadOutcome
}

sealed interface VerificationOutcome {
    data class Verified(val versionCode: Long, val versionName: String) : VerificationOutcome
    data class Rejected(val reason: String) : VerificationOutcome
}
