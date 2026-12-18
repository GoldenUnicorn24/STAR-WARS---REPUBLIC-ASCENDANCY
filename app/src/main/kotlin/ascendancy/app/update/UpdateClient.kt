package ascendancy.app.update

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

sealed interface ReleaseFetchResult {
    data class Found(val release: ReleaseInfo) : ReleaseFetchResult
    data object NoReleasePublished : ReleaseFetchResult
    data class Failure(val message: String, val offline: Boolean) : ReleaseFetchResult
}

interface UpdateTransport {
    suspend fun fetchLatestRelease(owner: String, repo: String, userAgent: String): ReleaseFetchResult
    suspend fun fetchText(url: String, userAgent: String): String?
    suspend fun downloadFile(
        url: String,
        targetFile: File,
        userAgent: String,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    )
}

/**
 * Lightweight, zero-token HTTP client for public GitHub Releases.
 */
class HttpUpdateTransport : UpdateTransport {
    override suspend fun fetchLatestRelease(owner: String, repo: String, userAgent: String): ReleaseFetchResult {
        val endpoint = "https://api.github.com/repos/$owner/$repo/releases/latest"
        return try {
            val conn = openConnection(endpoint, userAgent).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            try {
                when (val code = conn.responseCode) {
                    200 -> {
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val parsed = GitHubReleaseParser.parseLatestRelease(body)
                        if (parsed != null) ReleaseFetchResult.Found(parsed)
                        else ReleaseFetchResult.NoReleasePublished
                    }
                    404 -> ReleaseFetchResult.NoReleasePublished
                    403, 429 -> ReleaseFetchResult.Failure("GitHub-Anfragelimit erreicht. Bitte später erneut prüfen.", offline = false)
                    else -> ReleaseFetchResult.Failure("Update-Server antwortete mit Status $code.", offline = false)
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: UnknownHostException) {
            ReleaseFetchResult.Failure("Keine Internetverbindung. Das Spiel bleibt vollständig offline spielbar.", offline = true)
        } catch (_: SocketTimeoutException) {
            ReleaseFetchResult.Failure("Zeitüberschreitung bei der Update-Prüfung. Bitte später erneut versuchen.", offline = true)
        } catch (_: IOException) {
            ReleaseFetchResult.Failure("Keine Verbindung zu GitHub Releases möglich. Offline-Betrieb aktiv.", offline = true)
        }
    }

    override suspend fun fetchText(url: String, userAgent: String): String? {
        require(url.startsWith("https://")) { "Nur HTTPS-Quellen sind zulässig." }
        val conn = openConnection(url, userAgent)
        return try {
            if (conn.responseCode == 200) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun downloadFile(
        url: String,
        targetFile: File,
        userAgent: String,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ) {
        require(url.startsWith("https://")) { "Nur HTTPS-Downloads sind zulässig." }
        val conn = openConnection(url, userAgent, readTimeoutMs = 30_000)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("Download fehlgeschlagen (HTTP $code).")
            }
            val total = conn.contentLengthLong
            var downloaded = 0L
            targetFile.parentFile?.mkdirs()
            conn.inputStream.use { input ->
                targetFile.outputStream().use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(url: String, userAgent: String, readTimeoutMs: Int = 12_000): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        conn.requestMethod = "GET"
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 8_000
        conn.readTimeout = readTimeoutMs
        conn.setRequestProperty("User-Agent", userAgent)
        return conn
    }
}
