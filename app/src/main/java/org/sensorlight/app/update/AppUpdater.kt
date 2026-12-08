package org.sensorlight.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import org.sensorlight.app.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class ReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String?,
    val apkSizeBytes: Long
)

class AppUpdater(context: Context) {

    companion object {
        fun cleanupUpdatesDir(context: Context) {
            val updatesDir = File(context.applicationContext.filesDir, "updates")
            if (updatesDir.exists()) {
                updatesDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkLatestRelease(
        onResult: (Result<ReleaseInfo>) -> Unit
    ) {
        executor.execute {
            val result = runCatching {
                val repo = BuildConfig.GITHUB_REPOSITORY
                require(repo.isNotBlank() && !repo.startsWith("OWNER/")) {
                    "GitHub repository not configured in build."
                }
                val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
                val conn = openConnection(apiUrl, accept = "application/vnd.github+json")
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val tag = VersionComparator.normalize(json.optString("tag_name", ""))
                    val notes = json.optString("body", "").trim()
                    val assets = json.optJSONArray("assets")
                    var apkUrl: String? = null
                    var apkSize = 0L
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "")
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }
                    }
                    ReleaseInfo(
                        versionName = tag,
                        releaseNotes = notes,
                        apkUrl = apkUrl?.takeIf { it.isNotBlank() },
                        apkSizeBytes = apkSize
                    )
                } finally {
                    conn.disconnect()
                }
            }
            mainHandler.post { onResult(result) }
        }
    }

    fun downloadApk(
        apkUrl: String,
        expectedSize: Long,
        onProgress: (Int) -> Unit,
        onComplete: (Result<File>) -> Unit
    ) {
        executor.execute {
            val result = runCatching {
                val updatesDir = File(appContext.filesDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { it.delete() }
                val targetFile = File(updatesDir, "SensorLight-update.apk")

                val conn = openConnection(apkUrl, accept = "application/octet-stream")
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("HTTP $code")
                    }
                    val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSize
                    var downloaded = 0L
                    var lastPercent = -1

                    conn.inputStream.use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    if (pct != lastPercent) {
                                        lastPercent = pct
                                        mainHandler.post { onProgress(pct) }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    targetFile
                } finally {
                    conn.disconnect()
                }
            }
            mainHandler.post { onComplete(result) }
        }
    }

    fun canInstallPackages(): Boolean =
        appContext.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    private fun openConnection(startUrl: String, accept: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "SensorLight/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }
}
