package com.truecoloros.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads the latest release from the project's public GitHub releases API.
 *
 * No account or token is used, so GitHub's unauthenticated rate limit applies (60 requests per
 * hour per IP). The app only checks once a day from a background job and on manual requests, which
 * stays far below that.
 */
object UpdateChecker {
    const val REPO = "thedeadunknown/TrueColorOS"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val USER_AGENT = "TrueColorOS-Updater"

    private val VERSION_CODE_PATTERN =
        Regex("""versionCode\s*[:=]?\s*(\d+)""", RegexOption.IGNORE_CASE)

    /** Sections of the release body that are not changelog text. */
    private val NOTES_STOP_HEADING =
        Regex("""^#{2,6}\s*(install|requirements|sha-?256|disclaimer)\b""", RegexOption.IGNORE_CASE)

    /**
     * Returns the latest release, or `null` when the project has no releases yet. Network and
     * GitHub errors come back as a failed result so callers can distinguish "up to date" from
     * "could not check".
     */
    suspend fun fetchLatest(): Result<UpdateRelease?> = withContext(Dispatchers.IO) {
        runCatching { fetchBlocking() }
    }

    private fun fetchBlocking(): UpdateRelease? {
        val connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            when (val code = connection.responseCode) {
                200 -> Unit
                404 -> return null
                else -> {
                    val detail = connection.errorStream
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?.takeIf { it.isNotBlank() }
                    throw IOException(
                        "GitHub returned HTTP $code" +
                            (detail?.let { ": ${it.take(160)}" } ?: ""),
                    )
                }
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return parseRelease(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRelease(body: String): UpdateRelease {
        val json = JSONObject(body)
        val tag = json.optString("tag_name").trim()
        val title = json.optString("name").trim().ifEmpty { tag }
        val notes = json.optString("body")
        val versionName = normalizeVersionName(tag).ifEmpty { normalizeVersionName(title) }
        val assets = json.optJSONArray("assets")
            ?: throw IOException("The latest release has no assets.")

        val apkAssets = buildList {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                if (asset.optString("state", "uploaded") != "uploaded") continue
                add(asset)
            }
        }
        val asset = apkAssets.firstOrNull {
            it.optString("name").equals("TrueColorOS.apk", ignoreCase = true)
        } ?: apkAssets.maxByOrNull { it.optLong("size") }
            ?: throw IOException("The latest release has no APK.")

        val downloadUrl = asset.optString("browser_download_url").trim()
        if (downloadUrl.isEmpty()) throw IOException("The latest APK has no download URL.")

        return UpdateRelease(
            versionName = versionName.ifEmpty { "new" },
            versionCode = parseVersionCode(notes) ?: parseVersionCode(title) ?: 0,
            title = title,
            notes = changelogOf(notes),
            apkUrl = downloadUrl,
            apkSize = asset.optLong("size"),
            htmlUrl = json.optString("html_url"),
        )
    }

    /**
     * Release bodies also carry install steps, hashes and the disclaimer; the dialog only wants
     * the changelog above those sections. Hidden HTML comments (the versionCode marker) are
     * dropped as well.
     */
    private fun changelogOf(body: String): String {
        val visible = body.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")
        val lines = visible.lines()
        val stop = lines.indexOfFirst { line ->
            NOTES_STOP_HEADING.containsMatchIn(line.trim()) || line.trim().startsWith("<details")
        }
        val head = if (stop > 0) lines.take(stop) else lines
        val trimmedHead = head.joinToString("\n").trim().trim('-', '*', ' ', '\n')
        return if (trimmedHead.isBlank()) visible.trim() else trimmedHead
    }

    /** True when the published release is newer than the installed build. */
    fun isNewer(release: UpdateRelease, localVersionName: String, localVersionCode: Int): Boolean {
        if (release.versionCode > 0 && localVersionCode > 0) {
            if (release.versionCode != localVersionCode) {
                return release.versionCode > localVersionCode
            }
            // Same build number but a different name still means an update was published.
            return compareVersions(release.versionName, localVersionName) > 0
        }
        return compareVersions(release.versionName, localVersionName) > 0
    }

    private fun normalizeVersionName(value: String): String =
        value.trim().removePrefix("v").removePrefix("V").trim()

    private fun parseVersionCode(text: String): Int? =
        VERSION_CODE_PATTERN.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

    /** Compares dotted version names such as 1.2.0 and 1.3, ignoring any pre-release suffix. */
    fun compareVersions(left: String, right: String): Int {
        fun parts(value: String): List<Int> =
            normalizeVersionName(value)
                .substringBefore('-')
                .substringBefore('+')
                .split('.')
                .map { segment -> segment.filter(Char::isDigit).toIntOrNull() ?: 0 }

        val leftParts = parts(left)
        val rightParts = parts(right)
        for (index in 0 until maxOf(leftParts.size, rightParts.size)) {
            val a = leftParts.getOrElse(index) { 0 }
            val b = rightParts.getOrElse(index) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }
}
