package com.mrdineshpathro.fileforge.core.updater

import com.mrdineshpathro.fileforge.core.common.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Talks to the public GitHub Releases API. No token is required (and none is
 * ever embedded); unauthenticated rate limits are surfaced to the caller.
 */
@Singleton
class GitHubUpdateClient @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val io: CoroutineDispatcher,
    @javax.inject.Named("githubApiBase") private val apiBaseUrl: String,
    @javax.inject.Named("githubRepo") private val repo: String
) {
    sealed interface ReleaseFetch {
        data class Found(val release: GitHubRelease, val etag: String?) : ReleaseFetch
        data object NotModified : ReleaseFetch
        data class RateLimited(val retryAtEpochSeconds: Long?, val message: String) : ReleaseFetch
        data class NotFound(val message: String) : ReleaseFetch
        data class ServerError(val code: Int) : ReleaseFetch
        data class NetworkError(val message: String) : ReleaseFetch
        data class InvalidBody(val message: String) : ReleaseFetch
    }

    suspend fun fetchLatestRelease(channel: String, etag: String?): ReleaseFetch = withContext(io) {
        val url = if (channel == "beta") {
            "$apiBaseUrl/repos/$repo/releases?per_page=20"
        } else {
            "$apiBaseUrl/repos/$repo/releases/latest"
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .apply { if (etag != null) header("If-None-Match", etag) }
            .get()
            .build()

        try {
            http.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
                .newCall(request).execute().use { response ->
                    when {
                        response.code == 304 -> ReleaseFetch.NotModified
                        response.code == 200 -> {
                            val body = response.body?.string() ?: return@use ReleaseFetch.InvalidBody("Empty body")
                            val responseEtag = response.header("ETag")
                            try {
                                val release = if (channel == "beta") {
                                    json.decodeFromString<List<GitHubRelease>>(body)
                                        .firstOrNull { !it.draft && it.prerelease }
                                        ?: return@use ReleaseFetch.NotFound("No beta releases published")
                                } else {
                                    json.decodeFromString<GitHubRelease>(body)
                                }
                                if (release.draft) {
                                    ReleaseFetch.NotFound("Release is a draft")
                                } else {
                                    ReleaseFetch.Found(release, responseEtag)
                                }
                            } catch (e: Exception) {
                                ReleaseFetch.InvalidBody("Could not parse release metadata: ${e.message}")
                            }
                        }
                        response.code == 403 || response.code == 429 -> {
                            val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
                            val remaining = response.header("X-RateLimit-Remaining")
                            ReleaseFetch.RateLimited(
                                retryAtEpochSeconds = reset,
                                message = if (remaining == "0") "GitHub API rate limit reached" else "GitHub denied the request"
                            )
                        }
                        response.code == 404 -> ReleaseFetch.NotFound("Repository has no published releases")
                        else -> ReleaseFetch.ServerError(response.code)
                    }
                }
        } catch (e: IOException) {
            ReleaseFetch.NetworkError(e.message ?: "Network error")
        }
    }

    suspend fun downloadBytes(url: String): ByteArray? = withContext(io) {
        if (!isTrustedDownloadUrl(url)) return@withContext null
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.bytes()
            }
        } catch (e: IOException) {
            null
        }
    }

    companion object {
        const val API_BASE = "https://api.github.com"
        const val REPO = "mrdineshpathro/FileForge"
        const val USER_AGENT = "FileForge-Updater/1.0.0"

        private val allowedHosts = setOf(
            "api.github.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )

        /** Only well-known GitHub hosts are accepted as download sources. */
        fun isTrustedDownloadUrl(url: String): Boolean {
            if (!url.startsWith("https://")) return false
            return try {
                val host = java.net.URI(url).host?.lowercase() ?: return false
                host in allowedHosts
            } catch (e: Exception) {
                false
            }
        }
    }
}
