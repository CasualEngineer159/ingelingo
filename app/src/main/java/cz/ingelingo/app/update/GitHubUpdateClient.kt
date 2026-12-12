package cz.ingelingo.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fetches release metadata and downloads signed APKs from GitHub Releases. */
class GitHubUpdateClient(
    private val latestReleaseUrl: String =
        "https://api.github.com/repos/CasualEngineer159/ingelingo/releases/latest"
) {

    /**
     * Fetches the latest published GitHub release containing an `.apk` asset,
     * or returns null if no release or APK asset exists yet.
     */
    suspend fun fetchLatestRelease(): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val connection = (URL(latestReleaseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext null
            }
            if (code !in 200..299) {
                throw IOException("GitHub API vrátilo HTTP $code")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseReleaseJson(body)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Downloads an APK from [url] into [destination], following HTTP redirects and reporting progress in [0f, 1f].
     */
    suspend fun downloadApk(
        url: String,
        destination: File,
        onProgress: (Float?) -> Unit
    ): File = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val tempFile = File(destination.parentFile, "${destination.name}.tmp")
        if (tempFile.exists()) {
            tempFile.delete()
        }

        val connection = openWithRedirects(url)
        try {
            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

            connection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            onProgress(progress)
                        } else {
                            onProgress(null)
                        }
                    }
                    output.flush()
                }
            }

            if (destination.exists() && !destination.delete()) {
                throw IOException("Nepodařilo se přepsat předchozí instalační soubor")
            }
            if (!tempFile.renameTo(destination)) {
                throw IOException("Nepodařilo se uložit stažené APK")
            }
            destination
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun openWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            currentCoroutineContext().ensureActive()
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = connection.responseCode
            if (code in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Neplatné přesměrování při stahování APK")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else if (code in 200..299) {
                return connection
            } else {
                connection.disconnect()
                throw IOException("Stahování APK selhalo (HTTP $code)")
            }
        }
        throw IOException("Příliš mnoho přesměrování při stahování APK")
    }

    internal fun parseReleaseJson(jsonText: String): AppReleaseInfo? {
        val json = JSONObject(jsonText)
        val tagName = json.optString("tag_name").trim()
        if (tagName.isEmpty()) return null

        val assets = json.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        var apkSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                apkSize = asset.optLong("size", 0L)
                break
            }
        }
        val resolvedUrl = apkUrl ?: return null
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val releaseNotes = json.optString("body").trim()

        return AppReleaseInfo(
            versionName = versionName,
            tagName = tagName,
            releaseNotes = releaseNotes,
            apkDownloadUrl = resolvedUrl,
            apkSizeBytes = apkSize
        )
    }

    private companion object {
        const val USER_AGENT = "IngeLingo-Android"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 10_000
        const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308
        )
    }
}
