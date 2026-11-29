package com.example.data

import com.example.BuildConfig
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
    val latestVersionName: String? = null,
    val apkUrl: String? = null,
    val releasePageUrl: String? = null,
    val releaseNotes: String? = null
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
 * Lightweight remote update checker reading `remote-config.json` from GitHub.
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
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var lastError = "Could not reach update server."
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
                    return@withContext parseAndEvaluate(body, currentVersionCode)
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "Network error while checking updates."
            }
        }
        UpdateCheckResult.Failed(lastError)
    }

    companion object {
        const val GITHUB_OWNER = "debnathrahul18182112-lab"
        const val GITHUB_REPO = "C-compiler-"
        private const val ALLOWED_DOWNLOAD_PREFIX = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/"

        val REMOTE_CONFIG_URLS = listOf(
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/remote-config.json",
            "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/master/remote-config.json"
        )

        private val moshi: Moshi = Moshi.Builder().build()
        private val configAdapter = moshi.adapter(RemoteUpdateConfigDto::class.java)

        fun parseAndEvaluate(
            rawJson: String,
            currentVersionCode: Int
        ): UpdateCheckResult {
            return try {
                val dto = configAdapter.fromJson(rawJson)
                    ?: return UpdateCheckResult.Failed("Empty update metadata.")
                val latestCode = dto.latestVersionCode ?: -1
                val latestName = dto.latestVersionName?.trim().orEmpty()
                val rawApkUrl = dto.apkUrl?.trim().orEmpty()
                val fallbackReleasePage = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
                val rawReleasePage = dto.releasePageUrl?.trim().orEmpty().ifBlank { fallbackReleasePage }
                val notes = dto.releaseNotes?.trim().orEmpty()

                if (latestCode <= 0 || latestName.isBlank()) {
                    return UpdateCheckResult.Failed("Invalid update metadata.")
                }

                if (latestCode <= currentVersionCode) {
                    return UpdateCheckResult.UpToDate
                }

                val defaultDirectApk =
                    "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest/download/C-Studio-v${latestName.removePrefix("v").removePrefix("-")}.apk"
                val chosenUrl = rawApkUrl.ifBlank { defaultDirectApk }
                if (!chosenUrl.startsWith(ALLOWED_DOWNLOAD_PREFIX)) {
                    return UpdateCheckResult.Failed("Untrusted download URL in update configuration.")
                }

                val safeReleasePage = if (rawReleasePage.startsWith(ALLOWED_DOWNLOAD_PREFIX)) {
                    rawReleasePage
                } else {
                    fallbackReleasePage
                }

                UpdateCheckResult.UpdateAvailable(
                    AppUpdateInfo(
                        latestVersionCode = latestCode,
                        latestVersionName = latestName,
                        apkUrl = chosenUrl,
                        releasePageUrl = safeReleasePage,
                        releaseNotes = notes
                    )
                )
            } catch (e: Exception) {
                UpdateCheckResult.Failed("Could not parse update info: ${e.localizedMessage ?: "malformed JSON"}")
            }
        }
    }
}
