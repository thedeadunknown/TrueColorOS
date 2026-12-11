package com.truecoloros.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Downloads a published APK and hands it to the system package installer. */
object UpdateInstaller {

    sealed interface InstallResult {
        data object Started : InstallResult
        data object NeedsPermission : InstallResult
        data class Failed(val reason: String) : InstallResult
    }

    /**
     * Streams the release APK into the app cache. [onProgress] receives 0..1, or `null` when the
     * server does not report a content length.
     */
    suspend fun download(
        context: Context,
        release: UpdateRelease,
        onProgress: (Float?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        directory.listFiles()?.forEach { old -> old.delete() }

        val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(directory, "TrueColorOS-$safeVersion.apk")
        val partial = File(directory, "${target.name}.part")
        var connection: HttpURLConnection? = null

        try {
            connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "TrueColorOS-Updater")
                setRequestProperty("Accept", "application/octet-stream")
            }

            val response = connection.responseCode
            if (response !in 200..299) {
                throw IOException("Download failed (HTTP $response).")
            }
            val total = connection.contentLengthLong

            connection.inputStream.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var received = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        received += read
                        if (total > 0) {
                            val percent = ((received * 100) / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(received.toFloat() / total)
                            }
                        } else {
                            onProgress(null)
                        }
                    }
                    output.flush()
                }
            }

            if (total > 0 && partial.length() != total) {
                throw IOException("Download incomplete (${partial.length()} of $total bytes).")
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }

            val archive = context.packageManager.getPackageArchiveInfo(target.absolutePath, 0)
            if (archive == null || archive.packageName != context.packageName) {
                target.delete()
                throw IOException("The downloaded file is not a valid TrueColorOS update.")
            }

            onProgress(1f)
            target
        } finally {
            connection?.disconnect()
            if (partial.exists()) partial.delete()
        }
    }

    fun install(context: Context, apk: File): InstallResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(settings) }
                .fold(
                    onSuccess = { InstallResult.NeedsPermission },
                    onFailure = {
                        InstallResult.Failed("Could not open the install permission screen.")
                    },
                )
        }

        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        }.getOrElse {
            return InstallResult.Failed("Could not prepare the update file: ${it.message}")
        }

        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { context.startActivity(view) }
            .fold(
                onSuccess = { InstallResult.Started },
                onFailure = { InstallResult.Failed("Could not open the installer: ${it.message}") },
            )
    }
}
