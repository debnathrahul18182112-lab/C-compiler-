package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
internal data class RemoteUpdateConfigDto(
    val latestVersionCode: Int? = null,
    val latestVersion: String? = null,
    val latestVersionName: String? = null,
    val downloadUrl: String? = null,
    val apkUrl: String? = null,
    val releasePageUrl: String? = null,
    val releaseNotes: String? = null
)

@JsonClass(generateAdapter = true)
internal data class GitHubReleaseAssetDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null
)

@JsonClass(generateAdapter = true)
internal data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    @Json(name = "body") val body: String? = null,
    @Json(name = "assets") val assets: List<GitHubReleaseAssetDto>? = null
)

data class AppUpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val apkUrl: String,
    val releasePageUrl: String,
    val releaseNotes: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

/**
 * Lightweight remote update checker reading `remote.json` (and legacy `remote-config.json`)
 * from GitHub, with automatic fallback to the GitHub Releases Latest API.
 * Compares `latestVersionCode` against `BuildConfig.VERSION_CODE` and returns
 * the direct `.apk` GitHub Releases download link for seamless in-place updates.
 */
class AppUpdateChecker(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    suspend fun checkForUpdate(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var lastError = "Could not reach update server."
        var sawValidUpToDate = false

        // 1. Check remote.json / remote-config.json on GitHub raw
        for (url in REMOTE_CONFIG_URLS) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "Update check returned HTTP ${response.code}"
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        lastError = "Empty update configuration."
                        return@use
                    }
                    when (val eval = parseAndEvaluate(body, currentVersionCode)) {
                        is UpdateCheckResult.UpdateAvailable -> return@withContext eval
                        UpdateCheckResult.UpToDate -> {
                            sawValidUpToDate = true
                        }
                        is UpdateCheckResult.Failed -> lastError = eval.message
                    }
                }
                if (sawValidUpToDate) break
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network error while checking updates."
            }
        }

        // 2. Fallback / secondary verification via GitHub Releases Latest API
        try {
            val apiRequest = Request.Builder()
                .url(GITHUB_RELEASES_LATEST_API)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "C-Studio-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(apiRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val apiEval = parseGitHubReleaseApi(body, currentVersionCode, currentVersionName)
                        if (apiEval is UpdateCheckResult.UpdateAvailable) {
                            return@withContext apiEval
                        } else if (apiEval is UpdateCheckResult.UpToDate) {
                            return@withContext UpdateCheckResult.UpToDate
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (!sawValidUpToDate) {
                lastError = e.localizedMessage ?: lastError
            }
        }

        if (sawValidUpToDate) {
            UpdateCheckResult.UpToDate
        } else {
            UpdateCheckResult.Failed(lastError)
        }
    }

    companion object {
        const val GITHUB_OWNER = "debnathrahul18182112-lab"
        const val GITHUB_REPO = "C-compiler-"
        private const val ALLOWED_DOWNLOAD_PREFIX = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/"
        private const val FALLBACK_RELEASE_PAGE = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

        const val GITHUB_RELEASES_LATEST_API =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

        val REMOTE_CONFIG_URLS = listOf(
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/remote.json",
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/master/remote.json",
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/remote-config.json",
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/master/remote-config.json"
        )

        private val moshi: Moshi = Moshi.Builder().build()
        private val configAdapter = moshi.adapter(RemoteUpdateConfigDto::class.java)
        private val releaseAdapter = moshi.adapter(GitHubReleaseDto::class.java)
        private val versionCodeInNotesRegex = Regex("""versionCode\s*[:=]?\s*(\d+)""", RegexOption.IGNORE_CASE)

        fun parseAndEvaluate(
            rawJson: String,
            currentVersionCode: Int
        ): UpdateCheckResult {
            return try {
                val dto = configAdapter.fromJson(rawJson)
                    ?: return UpdateCheckResult.Failed("Empty update metadata.")
                val latestCode = dto.latestVersionCode ?: -1
                val latestName = (dto.latestVersion ?: dto.latestVersionName)?.trim().orEmpty()
                val rawApkUrl = (dto.downloadUrl ?: dto.apkUrl)?.trim().orEmpty()
                val rawReleasePage = dto.releasePageUrl?.trim().orEmpty().ifBlank { FALLBACK_RELEASE_PAGE }
                val notes = dto.releaseNotes?.trim().orEmpty()

                if (latestCode <= 0 || latestName.isBlank()) {
                    return UpdateCheckResult.Failed("Invalid update metadata.")
                }

                if (latestCode <= currentVersionCode) {
                    return UpdateCheckResult.UpToDate
                }

                val cleanVer = latestName.removePrefix("v").removePrefix("V").removePrefix("-")
                val defaultDirectApk =
                    "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest/download/C-Studio-v$cleanVer.apk"
                val chosenUrl = rawApkUrl.ifBlank { defaultDirectApk }
                if (!chosenUrl.startsWith(ALLOWED_DOWNLOAD_PREFIX)) {
                    return UpdateCheckResult.Failed("Untrusted download URL in update configuration.")
                }

                val safeReleasePage = if (rawReleasePage.startsWith(ALLOWED_DOWNLOAD_PREFIX)) {
                    rawReleasePage
                } else {
                    FALLBACK_RELEASE_PAGE
                }

                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        latestVersionCode = latestCode,
                        latestVersionName = cleanVer,
                        apkUrl = chosenUrl,
                        releasePageUrl = safeReleasePage,
                        releaseNotes = notes
                    )
                )
            } catch (e: Exception) {
                UpdateCheckResult.Failed("Could not parse update info: ${e.localizedMessage ?: "malformed JSON"}")
            }
        }

        fun parseGitHubReleaseApi(
            rawJson: String,
            currentVersionCode: Int,
            currentVersionName: String
        ): UpdateCheckResult {
            return try {
                val dto = releaseAdapter.fromJson(rawJson)
                    ?: return UpdateCheckResult.Failed("Empty GitHub release response.")
                val tagName = dto.tagName?.trim().orEmpty()
                val latestVer = tagName.removePrefix("v").removePrefix("V").removePrefix("-")
                if (latestVer.isBlank()) {
                    return UpdateCheckResult.Failed("GitHub release tag is missing.")
                }

                val bodyNotes = dto.body?.trim().orEmpty()
                val htmlUrl = dto.htmlUrl?.trim().orEmpty().ifBlank { FALLBACK_RELEASE_PAGE }

                val codeFromNotes = versionCodeInNotesRegex.find(bodyNotes)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val isNewerByCode = codeFromNotes != null && codeFromNotes > currentVersionCode
                val isNewerBySemver = compareSemVer(latestVer, currentVersionName) > 0

                if (!isNewerByCode && !isNewerBySemver) {
                    return UpdateCheckResult.UpToDate
                }

                val apkUrl = dto.assets.orEmpty()
                    .firstOrNull { asset ->
                        val name = asset.name.orEmpty()
                        val url = asset.browserDownloadUrl.orEmpty()
                        name.endsWith(".apk", ignoreCase = true) && url.startsWith(ALLOWED_DOWNLOAD_PREFIX)
                    }
                    ?.browserDownloadUrl
                    .orEmpty()

                val resolvedDownloadUrl = apkUrl.ifBlank {
                    if (htmlUrl.startsWith(ALLOWED_DOWNLOAD_PREFIX)) htmlUrl else FALLBACK_RELEASE_PAGE
                }
                val safeReleasePage = if (htmlUrl.startsWith(ALLOWED_DOWNLOAD_PREFIX)) {
                    htmlUrl
                } else {
                    FALLBACK_RELEASE_PAGE
                }

                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        latestVersionCode = codeFromNotes ?: (currentVersionCode + 1),
                        latestVersionName = latestVer,
                        apkUrl = resolvedDownloadUrl,
                        releasePageUrl = safeReleasePage,
                        releaseNotes = bodyNotes
                    )
                )
            } catch (e: Exception) {
                UpdateCheckResult.Failed("Could not parse GitHub release: ${e.localizedMessage ?: "invalid JSON"}")
            }
        }

        internal fun compareSemVer(a: String, b: String): Int {
            val partsA = a.removePrefix("v").removePrefix("V").split(".").map {
                it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0
            }
            val partsB = b.removePrefix("v").removePrefix("V").split(".").map {
                it.takeWhile { ch -> ch.isDigit() }.toIntOrNull() ?: 0
            }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }
    }
}
