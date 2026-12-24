package com.mrdineshpathro.fileforge.updater

import com.mrdineshpathro.fileforge.core.updater.GitHubUpdateClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GitHubUpdateClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: GitHubUpdateClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = GitHubUpdateClient(
            http = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true },
            io = Dispatchers.IO,
            apiBaseUrl = server.url("/").toString().trimEnd('/'),
            repo = "mrdineshpathro/FileForge"
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun stubLatest(vararg headers: Pair<String, String>, code: Int = 200, body: String) {
        val response = MockResponse().setResponseCode(code).setBody(body)
        headers.forEach { (k, v) -> response.setHeader(k, v) }
        server.enqueue(response)
    }

    @Test
    fun parsesLatestRelease(): Unit = runBlocking {
        stubLatest(
            body = """
                {
                  "tag_name": "v1.1.0",
                  "name": "1.1.0",
                  "draft": false,
                  "prerelease": false,
                  "published_at": "2026-01-01T00:00:00Z",
                  "body": "Notes",
                  "assets": [
                    {"name": "FileForge.apk", "size": 100, "browser_download_url": "https://github.com/x/y/releases/download/v1.1.0/FileForge.apk"}
                  ]
                }
            """.trimIndent()
        )
        val result = client.fetchLatestRelease("stable", etag = null)
        assertTrue(result is GitHubUpdateClient.ReleaseFetch.Found)
        result as GitHubUpdateClient.ReleaseFetch.Found
        assertEquals("v1.1.0", result.release.tag_name)
        assertEquals(1, result.release.assets.size)
        val url = server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)!!.requestUrl
        assertTrue(url!!.encodedPath.endsWith("/releases/latest"))
    }

    @Test
    fun notFoundMeansNoReleases(): Unit = runBlocking {
        stubLatest(code = 404, body = "{\"message\":\"Not Found\"}")
        val result = client.fetchLatestRelease("stable", etag = null)
        assertTrue(result is GitHubUpdateClient.ReleaseFetch.NotFound)
    }

    @Test
    fun rateLimitIsSurfaced(): Unit = runBlocking {
        stubLatest(
            "X-RateLimit-Remaining" to "0",
            "X-RateLimit-Reset" to "1893456000",
            code = 403,
            body = "{\"message\":\"API rate limit exceeded\"}"
        )
        val result = client.fetchLatestRelease("stable", etag = null)
        assertTrue(result is GitHubUpdateClient.ReleaseFetch.RateLimited)
        assertEquals(1893456000L, (result as GitHubUpdateClient.ReleaseFetch.RateLimited).retryAtEpochSeconds)
    }

    @Test
    fun serverErrorIsSurfaced(): Unit = runBlocking {
        stubLatest(code = 500, body = "oops")
        val result = client.fetchLatestRelease("stable", etag = null)
        assertTrue(result is GitHubUpdateClient.ReleaseFetch.ServerError)
        assertEquals(500, (result as GitHubUpdateClient.ReleaseFetch.ServerError).code)
    }

    @Test
    fun etagSendsIfNoneMatch(): Unit = runBlocking {
        stubLatest("ETag" to "\"abc\"", body = "{}")
        client.fetchLatestRelease("stable", etag = "\"abc\"")
        val request = server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)!!
        assertEquals("\"abc\"", request.getHeader("If-None-Match"))
        assertTrue(request.getHeader("User-Agent")!!.startsWith("FileForge"))
    }

    @Test
    fun betaChannelUsesListEndpoint(): Unit = runBlocking {
        stubLatest(body = "[]")
        client.fetchLatestRelease("beta", etag = null)
        val url = server.takeRequest(10, java.util.concurrent.TimeUnit.SECONDS)!!.requestUrl
        assertTrue(url!!.encodedPath.endsWith("/releases"))
    }

    @Test
    fun trustedUrlAcceptsGitHubHosts() {
        assertTrue(GitHubUpdateClient.isTrustedDownloadUrl("https://github.com/a/b/releases/download/x/FileForge.apk"))
        assertTrue(GitHubUpdateClient.isTrustedDownloadUrl("https://objects.githubusercontent.com/foo"))
        assertTrue(GitHubUpdateClient.isTrustedDownloadUrl("https://release-assets.githubusercontent.com/foo"))
    }

    @Test
    fun untrustedUrlsAreRejected() {
        assertFalse(GitHubUpdateClient.isTrustedDownloadUrl("http://github.com/x.apk"))
        assertFalse(GitHubUpdateClient.isTrustedDownloadUrl("https://evil.com/FileForge.apk"))
        assertFalse(GitHubUpdateClient.isTrustedDownloadUrl("https://github.com.evil.com/FileForge.apk"))
        assertFalse(GitHubUpdateClient.isTrustedDownloadUrl("file:///etc/passwd"))
        assertFalse(GitHubUpdateClient.isTrustedDownloadUrl("not a url"))
    }
}
